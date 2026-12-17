package com.example.data.drive

import com.example.data.model.DriveFileDto
import com.example.data.model.DriveFileListResponse
import retrofit2.http.GET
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

    companion object {
        const val BASE_URL = "https://www.googleapis.com/drive/v3/"
        const val SINGLE_FILE_FIELDS =
            "id,name,mimeType,size,thumbnailLink,modifiedTime,createdTime,parents,videoMediaMetadata"
        const val FILE_LIST_FIELDS =
            "nextPageToken,files($SINGLE_FILE_FIELDS)"
    }
}
