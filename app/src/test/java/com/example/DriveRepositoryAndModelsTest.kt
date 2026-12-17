package com.example

import com.example.data.auth.DriveTokenStore
import com.example.data.drive.DriveApiService
import com.example.data.drive.DriveAuthExpiredException
import com.example.data.drive.DriveRepository
import com.example.data.model.DriveFileDto
import com.example.data.model.DriveFileListResponse
import com.example.data.model.VideoMediaMetadataDto
import com.example.data.model.cleanVideoTitle
import com.example.data.model.formatDuration
import com.example.data.model.formatFileSize
import com.example.data.model.formatTimestamp
import com.example.data.model.toDriveVideo
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response as RetrofitResponse

class DriveRepositoryAndModelsTest {

    @Before
    fun setUp() {
        DriveTokenStore.updateToken("test_drive_token")
    }

    @After
    fun tearDown() {
        DriveTokenStore.clear()
    }

    @Test
    fun `DriveVideo derives 1080p MKV badges streamUrl and clean title`() {
        val dto = DriveFileDto(
            id = "mkv_id_99",
            name = "Inception.Ten.Year_Edition.1080p.mkv",
            mimeType = "video/x-matroska",
            size = (2L * 1024L * 1024L * 1024L).toString(),
            thumbnailLink = "https://lh3.googleusercontent.com/thumb=s220",
            modifiedTime = "2026-10-01T12:00:00Z",
            parents = listOf(DriveRepository.TARGET_FOLDER_ID),
            videoMediaMetadata = VideoMediaMetadataDto(
                width = 1920,
                height = 1080,
                durationMillis = "8880000"
            )
        )

        val video = dto.toDriveVideo()
        assertEquals("Inception Ten Year Edition.1080p", video.title)
        assertEquals("1080p", video.qualityBadge)
        assertEquals("MKV", video.formatBadge)
        assertEquals("https://lh3.googleusercontent.com/thumb=s720", video.thumbnailLink)
        assertEquals(
            "https://www.googleapis.com/drive/v3/files/mkv_id_99?alt=media&supportsAllDrives=true&acknowledgeAbuse=true",
            video.streamUrl
        )
        assertEquals("2h 28m", formatDuration(video.durationMs))
        assertEquals("2:28:00", formatTimestamp(video.durationMs))
        assertEquals("2.0 GB", formatFileSize(video.sizeBytes))
        assertEquals("Dune Part 2", cleanVideoTitle("Dune_Part_2.mp4"))
    }

    @Test
    fun `fetchTargetFolderVideos scans target folder and subfolders cleanly`() = runTest {
        val queries = mutableListOf<String>()
        val fakeApi = object : DriveApiService {
            override suspend fun listFiles(
                query: String,
                fields: String,
                orderBy: String?,
                pageSize: Int,
                pageToken: String?,
                supportsAllDrives: Boolean,
                includeItemsFromAllDrives: Boolean
            ): DriveFileListResponse {
                queries += query
                return when {
                    query.contains("'${DriveRepository.TARGET_FOLDER_ID}' in parents") -> DriveFileListResponse(
                        files = listOf(
                            DriveFileDto(
                                id = "sub_sci_fi",
                                name = "Sci-Fi",
                                mimeType = DriveRepository.FOLDER_MIME_TYPE
                            ),
                            DriveFileDto(
                                id = "vid_root",
                                name = "Root_Movie.mkv",
                                mimeType = "video/x-matroska",
                                modifiedTime = "2026-12-01T10:00:00Z"
                            )
                        )
                    )
                    query.contains("'sub_sci_fi' in parents") -> DriveFileListResponse(
                        files = listOf(
                            DriveFileDto(
                                id = "vid_sub",
                                name = "Interstellar_1080p.mkv",
                                mimeType = "video/x-matroska",
                                modifiedTime = "2026-12-10T10:00:00Z"
                            )
                        )
                    )
                    else -> DriveFileListResponse()
                }
            }

            override suspend fun getFile(
                fileId: String,
                fields: String,
                supportsAllDrives: Boolean
            ): DriveFileDto = DriveFileDto(id = fileId)
        }

        val repo = DriveRepository(fakeApi)
        val result = repo.fetchTargetFolderVideos()
        assertTrue(result.isSuccess)
        val videos = result.getOrThrow()
        assertEquals(2, videos.size)
        // Sorted by modifiedTime descending
        assertEquals("vid_sub", videos[0].id)
        assertEquals("Sci-Fi", videos[0].folderName)
        assertEquals("vid_root", videos[1].id)
        assertNull(videos[1].folderName)
        assertEquals(2, queries.size)
    }

    @Test
    fun `fetchTargetFolderVideos maps HTTP 401 to DriveAuthExpiredException and clears token`() = runTest {
        val fakeApi = object : DriveApiService {
            override suspend fun listFiles(
                query: String,
                fields: String,
                orderBy: String?,
                pageSize: Int,
                pageToken: String?,
                supportsAllDrives: Boolean,
                includeItemsFromAllDrives: Boolean
            ): DriveFileListResponse {
                throw HttpException(
                    RetrofitResponse.error<DriveFileListResponse>(
                        401,
                        "Unauthorized".toResponseBody("text/plain".toMediaType())
                    )
                )
            }

            override suspend fun getFile(
                fileId: String,
                fields: String,
                supportsAllDrives: Boolean
            ): DriveFileDto = DriveFileDto(id = fileId)
        }

        val repo = DriveRepository(fakeApi)
        val result = repo.fetchTargetFolderVideos()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is DriveAuthExpiredException)
        assertNull(DriveTokenStore.accessToken.value)
    }

    @Test
    fun `createBearerOkHttpClient attaches auth header only on Google API hosts`() {
        val headersCaptured = mutableMapOf<String, String?>()
        val captureInterceptor = Interceptor { chain ->
            val req = chain.request()
            headersCaptured[req.url.host] = req.header("Authorization")
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("ok".toResponseBody("text/plain".toMediaType()))
                .build()
        }

        val baseClient = DriveRepository.createBearerOkHttpClient()
        val testClient = baseClient.newBuilder()
            .addNetworkInterceptor(captureInterceptor)
            .build()

        assertTrue(baseClient.networkInterceptors.isNotEmpty())
        assertTrue(baseClient.followRedirects)
        assertEquals("test_drive_token", DriveTokenStore.accessToken.value)
        val authInterceptor = baseClient.networkInterceptors.first()
        val googleReq = Request.Builder().url("https://www.googleapis.com/drive/v3/files").build()
        val thirdPartyReq = Request.Builder().url("https://example.com/public").build()

        fun runChain(request: Request): Request {
            lateinit var forwarded: Request
            authInterceptor.intercept(object : Interceptor.Chain {
                override fun request(): Request = request
                override fun proceed(request: Request): Response {
                    forwarded = request
                    return Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("".toResponseBody(null))
                        .build()
                }
                override fun connection() = null
                override fun call() = testClient.newCall(request)
                override fun connectTimeoutMillis() = 1000
                override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
                override fun readTimeoutMillis() = 1000
                override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
                override fun writeTimeoutMillis() = 1000
                override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            })
            return forwarded
        }

        assertEquals("Bearer test_drive_token", runChain(googleReq).header("Authorization"))
        assertNull(runChain(thirdPartyReq).header("Authorization"))
    }
}
