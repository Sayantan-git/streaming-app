package com.example.data.drive

import com.example.data.auth.DriveTokenStore
import com.example.data.model.CreatePermissionRequest
import com.example.data.model.DriveCatalogScanResult
import com.example.data.model.DriveFileDto
import com.example.data.model.DriveFolder
import com.example.data.model.DriveFolderContents
import com.example.data.model.DriveVideo
import com.example.data.model.ServerFolderDraft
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
     * Scans either all non-trashed videos across the entire Google Drive or a specific root folder
     * and returns normalized ServerFolderDraft + DriveVideo items ready for the shared server catalog.
     */
    suspend fun fetchAllDriveCatalog(
        scanAllDrive: Boolean = false,
        rootFolderId: String = TARGET_FOLDER_ID,
        rootFolderName: String = TARGET_FOLDER_NAME
    ): Result<DriveCatalogScanResult> = safeDriveCall {
        if (scanAllDrive) {
            val driveRootId = runCatching { api.getFile("root").id }.getOrNull()
            val folderDtos = mutableMapOf<String, DriveFileDto>()
            var folderPageToken: String? = null
            var folderPages = 0
            do {
                val resp = api.listFiles(
                    query = "mimeType = '$FOLDER_MIME_TYPE' and trashed = false",
                    orderBy = "name",
                    pageSize = 100,
                    pageToken = folderPageToken
                )
                resp.files.forEach { dto ->
                    if (dto.id.isNotBlank()) {
                        folderDtos[dto.id] = dto
                    }
                }
                folderPageToken = resp.nextPageToken
                folderPages++
            } while (!folderPageToken.isNullOrBlank() && folderPages < MAX_SCAN_PAGES)

            val allVideos = mutableListOf<DriveVideo>()
            val seenVideoIds = HashSet<String>()
            var videoPageToken: String? = null
            var videoPages = 0
            do {
                val resp = api.listFiles(
                    query = "mimeType contains 'video/' and trashed = false",
                    orderBy = "modifiedTime desc",
                    pageSize = 100,
                    pageToken = videoPageToken
                )
                resp.files.forEach { dto ->
                    if (dto.id.isNotBlank() && dto.mimeType.startsWith("video/") && seenVideoIds.add(dto.id)) {
                        val rawParentId = dto.parents?.firstOrNull()
                        val parentFolder = rawParentId?.let { folderDtos[it] }
                        val normalizedParent = if (parentFolder != null) parentFolder.id else SERVER_ALL_DRIVE_ROOT_ID
                        allVideos.add(
                            dto.toDriveVideo().copy(
                                parents = listOf(normalizedParent),
                                folderName = parentFolder?.name
                            )
                        )
                    }
                }
                videoPageToken = resp.nextPageToken
                videoPages++
            } while (!videoPageToken.isNullOrBlank() && videoPages < MAX_SCAN_PAGES)

            val normalizedFolders = folderDtos.values
                .map { dto ->
                    val rawParent = dto.parents?.firstOrNull()
                    val parentId = when {
                        rawParent.isNullOrBlank() -> SERVER_ALL_DRIVE_ROOT_ID
                        rawParent == driveRootId -> SERVER_ALL_DRIVE_ROOT_ID
                        folderDtos.containsKey(rawParent) -> rawParent
                        else -> SERVER_ALL_DRIVE_ROOT_ID
                    }
                    ServerFolderDraft(
                        folderId = dto.id,
                        name = dto.name.ifBlank { "Untitled Folder" },
                        parentId = parentId,
                        modifiedTime = dto.modifiedTime
                    )
                }
                .sortedBy { it.name.lowercase() }

            DriveCatalogScanResult(
                rootFolderId = SERVER_ALL_DRIVE_ROOT_ID,
                rootFolderName = SERVER_ALL_DRIVE_ROOT_NAME,
                scanAllDrive = true,
                folders = normalizedFolders,
                videos = allVideos.sortedByDescending { it.modifiedTime.orEmpty() }
            )
        } else {
            val targetId = rootFolderId.ifBlank { TARGET_FOLDER_ID }
            val resolvedFolderName = runCatching {
                api.getFile(targetId).name.takeIf { it.isNotBlank() }
            }.getOrNull()
            val targetName = resolvedFolderName ?: rootFolderName.ifBlank { TARGET_FOLDER_NAME }
            val allVideos = mutableListOf<DriveVideo>()
            val allFolders = mutableListOf<ServerFolderDraft>()
            val seenVideoIds = HashSet<String>()
            val visitedFolderIds = HashSet<String>()
            val queue = ArrayDeque<Pair<String, String?>>()
            queue.add(targetId to null)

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
                            val normalizedParent = if (currentFolderId == targetId) {
                                SERVER_ALL_DRIVE_ROOT_ID
                            } else {
                                currentFolderId
                            }
                            allFolders.add(
                                ServerFolderDraft(
                                    folderId = dto.id,
                                    name = dto.name.ifBlank { "Untitled Folder" },
                                    parentId = normalizedParent,
                                    modifiedTime = dto.modifiedTime
                                )
                            )
                            if (!visitedFolderIds.contains(dto.id)) {
                                queue.add(dto.id to dto.name)
                            }
                        } else if (dto.mimeType.startsWith("video/") && seenVideoIds.add(dto.id)) {
                            val normalizedParent = if (currentFolderId == targetId) {
                                SERVER_ALL_DRIVE_ROOT_ID
                            } else {
                                currentFolderId
                            }
                            allVideos.add(
                                dto.toDriveVideo().copy(
                                    parents = listOf(normalizedParent),
                                    folderName = folderLabel
                                )
                            )
                        }
                    }
                    pageToken = response.nextPageToken
                } while (!pageToken.isNullOrBlank())
            }

            DriveCatalogScanResult(
                rootFolderId = targetId,
                rootFolderName = targetName,
                scanAllDrive = false,
                folders = allFolders.distinctBy { it.folderId }.sortedBy { it.name.lowercase() },
                videos = allVideos.sortedByDescending { it.modifiedTime.orEmpty() }
            )
        }
    }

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

    /**
     * Grants "Anyone with the link -> Viewer" permission on the supplied Drive file/folder IDs.
     * Requires the `https://www.googleapis.com/auth/drive` scope on the active token.
     */
    suspend fun makeFilesAnyoneReadable(fileIds: List<String>): Result<Int> = safeDriveCall {
        var updatedCount = 0
        for (fileId in fileIds.distinct()) {
            if (fileId.isBlank() || fileId == SERVER_ALL_DRIVE_ROOT_ID) continue
            try {
                api.createPermission(fileId, CreatePermissionRequest(role = "reader", type = "anyone"))
                updatedCount++
            } catch (e: HttpException) {
                if (e.code() == 401 || e.code() == 403) {
                    throw e
                }
            }
        }
        updatedCount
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
        const val SERVER_ALL_DRIVE_ROOT_ID = "root"
        const val SERVER_ALL_DRIVE_ROOT_NAME = "All My Drive"
        private const val MAX_SUBFOLDERS_SCAN = 100
        private const val MAX_SCAN_PAGES = 10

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
