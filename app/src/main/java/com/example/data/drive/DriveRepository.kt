package com.example.data.drive

import com.example.data.auth.DriveTokenStore
import com.example.data.model.DriveFolder
import com.example.data.model.DriveFolderContents
import com.example.data.model.DriveVideo
import com.example.data.model.toDriveVideo
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class DriveAuthExpiredException(message: String = "Drive access token expired") : Exception(message)

class DriveRepository(
    private val api: DriveApiService
) {
    /**
     * Fetches all videos exclusively within TARGET_FOLDER_ID and its subfolders (BFS up to 30 folders).
     */
    suspend fun fetchTargetFolderVideos(): Result<List<DriveVideo>> =
        safeDriveCall {
            val allVideos = mutableListOf<DriveVideo>()
            val seenVideoIds = HashSet<String>()
            val visitedFolderIds = HashSet<String>()
            val queue = ArrayDeque<Pair<String, String?>>()
            queue.add(TARGET_FOLDER_ID to null)

            var scannedFolders = 0
            while (queue.isNotEmpty() && scannedFolders < MAX_SUBFOLDERS_SCAN) {
                val (currentFolderId, folderLabel) = queue.removeFirst()
                if (!visitedFolderIds.add(currentFolderId)) continue
                scannedFolders++

                var pageToken: String? = null
                do {
                    val sanitizedId = currentFolderId.replace("'", "\\'")
                    val response = api.listFiles(
                        query = "'$sanitizedId' in parents and (mimeType = '$FOLDER_MIME_TYPE' or mimeType contains 'video/') and trashed = false",
                        orderBy = "folder,modifiedTime desc",
                        pageSize = 100,
                        pageToken = pageToken
                    )
                    response.files.forEach { dto ->
                        if (dto.id.isBlank()) return@forEach
                        if (dto.mimeType == FOLDER_MIME_TYPE) {
                            if (!visitedFolderIds.contains(dto.id)) {
                                queue.add(dto.id to dto.name)
                            }
                        } else if (dto.mimeType.startsWith("video/") && seenVideoIds.add(dto.id)) {
                            allVideos.add(dto.toDriveVideo().copy(folderName = folderLabel))
                        }
                    }
                    pageToken = response.nextPageToken
                } while (!pageToken.isNullOrBlank())
            }

            allVideos.sortedByDescending { it.modifiedTime.orEmpty() }
        }

    suspend fun fetchFolderContents(folderId: String): Result<DriveFolderContents> =
        safeDriveCall {
            val sanitizedFolderId = folderId.replace("'", "\\'")
            val folders = mutableListOf<DriveFolder>()
            val videos = mutableListOf<DriveVideo>()
            var pageToken: String? = null
            do {
                val response = api.listFiles(
                    query = "'$sanitizedFolderId' in parents and (mimeType = '$FOLDER_MIME_TYPE' or mimeType contains 'video/') and trashed = false",
                    orderBy = "folder,name",
                    pageSize = 100,
                    pageToken = pageToken
                )
                response.files.forEach { dto ->
                    if (dto.id.isBlank()) return@forEach
                    if (dto.mimeType == FOLDER_MIME_TYPE) {
                        folders.add(DriveFolder(id = dto.id, name = dto.name, modifiedTime = dto.modifiedTime))
                    } else if (dto.mimeType.startsWith("video/")) {
                        videos.add(dto.toDriveVideo())
                    }
                }
                pageToken = response.nextPageToken
            } while (!pageToken.isNullOrBlank())

            DriveFolderContents(
                folderId = folderId,
                folders = folders,
                videos = videos
            )
        }

    suspend fun getVideo(fileId: String): Result<DriveVideo> =
        safeDriveCall {
            api.getFile(fileId).toDriveVideo()
        }

    private suspend fun <T> safeDriveCall(block: suspend () -> T): Result<T> {
        return try {
            if (DriveTokenStore.accessToken.value.isNullOrBlank()) {
                return Result.failure(DriveAuthExpiredException("Google Drive authorization is required"))
            }
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 401) {
                DriveTokenStore.clear()
                Result.failure(DriveAuthExpiredException("Google Drive session expired. Reconnecting..."))
            } else {
                Result.failure(Exception("Drive request failed (HTTP ${e.code()}): ${e.message()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        const val TARGET_FOLDER_ID = "1qkPPTKxjcVUZZqOnPF2pAso1jB5gthyi"
        const val TARGET_FOLDER_NAME = "Cinema Library"
        private const val MAX_SUBFOLDERS_SCAN = 30

        fun createBearerOkHttpClient(): OkHttpClient {
            val authInterceptor = Interceptor { chain ->
                val original = chain.request()
                val token = DriveTokenStore.accessToken.value
                val builder = original.newBuilder()
                val host = original.url.host
                val shouldAttachAuth = !token.isNullOrBlank() &&
                    (host.endsWith("googleapis.com") || host.endsWith("googleusercontent.com"))
                if (shouldAttachAuth) {
                    builder.header("Authorization", "Bearer $token")
                }
                chain.proceed(builder.build())
            }
            val dispatcher = Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 12
            }
            return OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .addNetworkInterceptor(authInterceptor)
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        fun createDefault(okHttpClient: OkHttpClient = createBearerOkHttpClient()): DriveRepository {
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            val retrofit = Retrofit.Builder()
                .baseUrl(DriveApiService.BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
            return DriveRepository(retrofit.create(DriveApiService::class.java))
        }
    }
}
