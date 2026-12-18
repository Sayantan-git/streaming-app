package com.example.data.drive

import com.example.data.model.CreatePermissionRequest
import com.example.data.model.DriveFileDto
import com.example.data.model.DriveFileListResponse
import com.example.data.model.DrivePermissionDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface DriveApiService {
    @GET("files")
    suspend fun listFiles(
        @Query("q") query: String,
        @Query("fields") fields: String = FILE_LIST_FIELDS,
        @Query("orderBy") orderBy: String? = "modifiedTime desc",
        @Query("pageSize") pageSize: Int = 50,
        @Query("pageToken") pageToken: String? = null,
        @Query("supportsAllDrives") supportsAllDrives: Boolean = true,
        @Query("includeItemsFromAllDrives") includeItemsFromAllDrives: Boolean = true
    ): DriveFileListResponse

    @GET("files/{fileId}")
    suspend fun getFile(
        @Path("fileId") fileId: String,
        @Query("fields") fields: String = SINGLE_FILE_FIELDS,
        @Query("supportsAllDrives") supportsAllDrives: Boolean = true
    ): DriveFileDto

    @POST("files/{fileId}/permissions")
    suspend fun createPermission(
        @Path("fileId") fileId: String,
        @Body body: CreatePermissionRequest = CreatePermissionRequest(),
        @Query("supportsAllDrives") supportsAllDrives: Boolean = true
    ): DrivePermissionDto

    companion object {
        const val BASE_URL = "https://www.googleapis.com/drive/v3/"
        const val SINGLE_FILE_FIELDS =
            "id,name,mimeType,size,thumbnailLink,modifiedTime,createdTime,parents,videoMediaMetadata,shared,permissions(id,type,role)"
        const val FILE_LIST_FIELDS =
            "nextPageToken,files($SINGLE_FILE_FIELDS)"
    }
}
