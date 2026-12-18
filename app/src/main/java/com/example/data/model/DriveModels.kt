package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.squareup.moshi.JsonClass
import java.util.Locale

@JsonClass(generateAdapter = true)
data class DriveFileListResponse(
    val nextPageToken: String? = null,
    val files: List<DriveFileDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DrivePermissionDto(
    val id: String = "",
    val type: String = "",
    val role: String = ""
)

@JsonClass(generateAdapter = true)
data class CreatePermissionRequest(
    val role: String = "reader",
    val type: String = "anyone"
)

@JsonClass(generateAdapter = true)
data class DriveFileDto(
    val id: String = "",
    val name: String = "",
    val mimeType: String = "",
    val size: String? = null,
    val thumbnailLink: String? = null,
    val modifiedTime: String? = null,
    val createdTime: String? = null,
    val parents: List<String>? = null,
    val videoMediaMetadata: VideoMediaMetadataDto? = null,
    val shared: Boolean? = null,
    val permissions: List<DrivePermissionDto>? = null
)

@JsonClass(generateAdapter = true)
data class VideoMediaMetadataDto(
    val width: Int? = null,
    val height: Int? = null,
    val durationMillis: String? = null
)

data class DriveFolder(
    val id: String,
    val name: String,
    val modifiedTime: String?
)

data class DriveVideo(
    val id: String,
    val rawName: String,
    val title: String,
    val mimeType: String,
    val sizeBytes: Long,
    val thumbnailLink: String?,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val modifiedTime: String?,
    val parents: List<String>,
    val folderName: String? = null,
    val publicStreamable: Boolean = false
) {
    val streamUrl: String
        get() = "https://www.googleapis.com/drive/v3/files/$id?alt=media&supportsAllDrives=true&acknowledgeAbuse=true"

    val qualityBadge: String
        get() = when {
            width >= 3800 || height >= 2100 -> "4K"
            width >= 1900 || height >= 1060 -> "1080p"
            width >= 1260 || height >= 700 -> "720p"
            width > 0 -> "SD"
            else -> "HD"
        }

    val formatBadge: String
        get() = when {
            mimeType.contains("mp4", ignoreCase = true) -> "MP4"
            mimeType.contains("matroska", ignoreCase = true) || rawName.endsWith(".mkv", true) -> "MKV"
            mimeType.contains("quicktime", ignoreCase = true) || rawName.endsWith(".mov", true) -> "MOV"
            mimeType.contains("webm", ignoreCase = true) -> "WEBM"
            else -> mimeType.substringAfterLast('/').uppercase(Locale.US).take(6)
        }

    val formattedDuration: String
        get() = formatDuration(durationMs)

    val formattedSize: String
        get() = formatFileSize(sizeBytes)
}

data class DriveFolderContents(
    val folderId: String,
    val folders: List<DriveFolder>,
    val videos: List<DriveVideo>
)

data class ServerFolderDraft(
    val folderId: String,
    val name: String,
    val parentId: String,
    val modifiedTime: String?
)

data class DriveCatalogScanResult(
    val rootFolderId: String,
    val rootFolderName: String,
    val scanAllDrive: Boolean,
    val folders: List<ServerFolderDraft>,
    val videos: List<DriveVideo>
)

@Keep
@IgnoreExtraProperties
data class ServerConfig(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val serverName: String = "CineDrive Server",
    val rootFolderId: String = "root",
    val rootFolderName: String = "All My Drive",
    val scanAllDrive: Boolean = true,
    val videoCount: Long = 0L,
    val streamableCount: Long = 0L,
    val visibility: String = "server_stock",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServerVideo(
    @DocumentId val id: String = "",
    val driveFileId: String = "",
    val rawName: String = "",
    val title: String = "",
    val mimeType: String = "",
    val thumbnailLink: String? = null,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val width: Long = 0L,
    val height: Long = 0L,
    val modifiedTime: String? = null,
    val parentFolderId: String? = null,
    val folderName: String? = null,
    val publicStreamable: Boolean = false,
    val visibility: String = "server_stock",
    val ownerUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDriveVideo(): DriveVideo {
        val fileId = driveFileId.ifBlank { id }
        return DriveVideo(
            id = fileId,
            rawName = rawName.ifBlank { title },
            title = title,
            mimeType = mimeType.ifBlank { "video/mp4" },
            sizeBytes = sizeBytes,
            thumbnailLink = thumbnailLink,
            durationMs = durationMs,
            width = width.toInt(),
            height = height.toInt(),
            modifiedTime = modifiedTime,
            parents = listOfNotNull(parentFolderId),
            folderName = folderName,
            publicStreamable = publicStreamable
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ServerFolder(
    @DocumentId val id: String = "",
    val folderId: String = "",
    val name: String = "",
    val parentId: String = "root",
    val modifiedTime: String? = null,
    val visibility: String = "server_stock",
    val ownerUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDriveFolder(): DriveFolder = DriveFolder(
        id = folderId.ifBlank { id },
        name = name,
        modifiedTime = modifiedTime
    )
}

@Keep
@IgnoreExtraProperties
data class CineProfile(
    @DocumentId val id: String = "",
    val name: String = "",
    val avatarIndex: Long = 0L,
    val kidsMode: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchProgress(
    @DocumentId val id: String = "",
    val driveFileId: String = "",
    val title: String = "",
    val mimeType: String = "",
    val thumbnailLink: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val driveFileId: String = "",
    val title: String = "",
    val mimeType: String = "",
    val thumbnailLink: String? = null,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun DriveFileDto.toDriveVideo(): DriveVideo {
    val cleanTitle = cleanVideoTitle(name)
    val isAnyoneShared = permissions?.any { it.type.equals("anyone", ignoreCase = true) } == true
    return DriveVideo(
        id = id,
        rawName = name,
        title = cleanTitle.ifBlank { name }.take(280),
        mimeType = mimeType.ifBlank { "video/mp4" },
        sizeBytes = size?.toLongOrNull() ?: 0L,
        thumbnailLink = thumbnailLink?.replace("=s220", "=s720"),
        durationMs = videoMediaMetadata?.durationMillis?.toLongOrNull() ?: 0L,
        width = videoMediaMetadata?.width ?: 0,
        height = videoMediaMetadata?.height ?: 0,
        modifiedTime = modifiedTime,
        parents = parents ?: emptyList(),
        publicStreamable = isAnyoneShared
    )
}

fun cleanVideoTitle(fileName: String): String {
    val withoutExt = fileName.replace(
        Regex("\\.(mp4|mkv|mov|webm|avi|m4v|3gp)$", RegexOption.IGNORE_CASE),
        ""
    )
    return withoutExt
        .replace('_', ' ')
        .replace(Regex("\\.(?=[^\\d])"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "--:--"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%dh %02dm", hours, minutes)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatTimestamp(ms: Long): String {
    if (ms < 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.0f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}
