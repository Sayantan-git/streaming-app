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
        val sourceName = rawName.ifBlank { title }
        val prettyTitle = cleanVideoTitle(sourceName).ifBlank { title }.ifBlank { sourceName }
        return DriveVideo(
            id = fileId,
            rawName = sourceName,
            title = prettyTitle.take(280),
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

private val VIDEO_EXT_REGEX = Regex("\\.(mp4|mkv|mov|webm|avi|m4v|3gp|ts|flv|wmv|mpg|mpeg)$", RegexOption.IGNORE_CASE)
private val URL_PREFIX_REGEX = Regex("^((www\\.[a-z0-9.-]+\\.[a-z]{2,})|(@[a-z0-9_]+))\\s*[-|_•:]?\\s*", RegexOption.IGNORE_CASE)
private val BRACKET_TAG_REGEX = Regex("\\[[^\\]]*]")
private val PAREN_YEAR_REGEX = Regex("\\(((?:19[3-9]\\d)|(?:20[0-2]\\d))\\)")
private val PAREN_NON_YEAR_TECH_REGEX = Regex(
    "\\((?:[^)]*(?:1080p|720p|2160p|480p|360p|4k|8k|uhd|hdr|bluray|bdrip|brrip|web-dl|webrip|hdrip|x264|x265|h\\.?264|h\\.?265|hevc|10bit|aac|ddp|atmos|dual|esub|yts|yify|rarbg|psa|neo[\\s._\\-]*noir)[^)]*)\\)",
    RegexOption.IGNORE_CASE
)
private val COMPOUND_TAG_REGEX = Regex(
    "(?i)(?<=^|[\\s._\\-(\\[|])(?:neo[\\s._\\-]*noir|x26[45]|h\\.?26[45]|hevc|10bit|8bit|web[-.\\s]?dl|web[-.\\s]?rip|blu[-.\\s]?ray|dts[-.\\s]?hd|ddp?\\d(?:\\.\\d)?|hdr10\\+?)(?=$|[\\s._\\-)\\]|])"
)
private val TRAILING_GROUP_REGEX = Regex("\\s+-[a-z0-9]{2,12}$", RegexOption.IGNORE_CASE)
private val EPISODE_CODE_REGEX = Regex("^S\\d{1,2}E\\d{1,3}(?:-?E?\\d{1,3})?$", RegexOption.IGNORE_CASE)
private val ROMAN_NUMERAL_REGEX = Regex("^(II|III|IV|VI|VII|VIII|IX|XI|XII)$", RegexOption.IGNORE_CASE)

private val NOISE_TOKENS = setOf(
    "2160p", "1440p", "1080p", "720p", "540p", "480p", "360p", "240p",
    "4k", "8k", "uhd", "fhd", "qhd",
    "hdr", "hdr10", "hdr10plus", "dovi", "dolby", "vision", "atmos", "truehd",
    "bluray", "bdrip", "brrip", "webrip", "webdl", "hdrip", "dvdrip", "hdtv", "camrip", "hdcam", "telesync",
    "x264", "x265", "h264", "h265", "hevc", "avc", "av1", "vp9", "xvid", "divx",
    "10bit", "8bit", "6ch", "2ch", "aac", "ac3", "eac3", "dts", "ddp5", "ddp2", "dd5", "dd2", "flac", "mp3",
    "dual", "audio", "multi", "esub", "esubs", "msub", "msubs", "subs", "hc", "hardsub",
    "repack", "proper", "yify", "yts", "rarbg", "psa", "galaxyrg", "pahe", "evo", "ntb", "sparks", "flux",
    "fgt", "cmrg", "qxr", "tigole", "neonoir", "amzn", "dsnp", "atvp", "hmax", "nf", "mx", "web"
)

private val SMALL_CONNECTOR_WORDS = setOf(
    "a", "an", "and", "at", "by", "for", "in", "of", "on", "or", "the", "to", "vs", "with"
)

fun stripReleaseNoiseTags(text: String): String {
    if (text.isBlank()) return ""
    return text
        .replace(BRACKET_TAG_REGEX, " ")
        .replace(PAREN_NON_YEAR_TECH_REGEX, " ")
        .replace(COMPOUND_TAG_REGEX, " ")
        .replace(Regex("\\(\\s*\\)|\\[\\s*]"), " ")
        .replace(Regex("[\\s._]+"), " ")
        .replace(Regex("(^[-:|]+\\s*|\\s*[-:|]+$)"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

fun cleanVideoTitle(fileName: String): String {
    if (fileName.isBlank()) return ""

    var working = fileName.trim()
        .replace(VIDEO_EXT_REGEX, "")
        .replace(URL_PREFIX_REGEX, "")

    // Extract clean release year from (2024) before stripping technical tags
    val parenYearMatch = PAREN_YEAR_REGEX.find(working)
    var extractedYear = parenYearMatch?.groupValues?.getOrNull(1)
    if (parenYearMatch != null) {
        working = working.removeRange(parenYearMatch.range)
    }

    working = working
        .replace(BRACKET_TAG_REGEX, " ")
        .replace(PAREN_NON_YEAR_TECH_REGEX, " ")
        .replace(COMPOUND_TAG_REGEX, " ")
        .replace(Regex("\\(\\s*\\)|\\[\\s*]"), " ")
        .replace('_', ' ')
        .replace('.', ' ')
        .replace(TRAILING_GROUP_REGEX, "")
        .replace(Regex("\\s+-\\s+"), " - ")
        .replace(Regex("\\s+"), " ")
        .trim()

    val rawTokens = working.split(' ').filter { it.isNotBlank() }
    val filteredTokens = rawTokens.filter { token ->
        val normalized = token.trim('-', '(', ')', ',', ':')
        normalized.isNotBlank() && !NOISE_TOKENS.contains(normalized.lowercase(Locale.US))
    }.toMutableList()

    // Check if trailing token is a standalone release year (1930..2029) with title words before it
    if (extractedYear == null && filteredTokens.size >= 2) {
        val lastClean = filteredTokens.last().trim('(', ')')
        val yearInt = lastClean.toIntOrNull()
        if (lastClean.length == 4 && yearInt != null && yearInt in 1930..2029) {
            extractedYear = lastClean
            filteredTokens.removeAt(filteredTokens.lastIndex)
        }
    }

    // Strip dangling punctuation / trailing hyphens left after tag removal
    while (filteredTokens.isNotEmpty() && filteredTokens.last().all { it == '-' || it == ':' || it == '|' }) {
        filteredTokens.removeAt(filteredTokens.lastIndex)
    }
    while (filteredTokens.isNotEmpty() && filteredTokens.first().all { it == '-' || it == ':' || it == '|' }) {
        filteredTokens.removeAt(0)
    }

    val finalTokens = if (filteredTokens.isNotEmpty()) {
        filteredTokens
    } else {
        rawTokens.ifEmpty { listOf(fileName.replace(VIDEO_EXT_REGEX, "")) }
    }

    val formattedTitle = finalTokens.mapIndexed { index, token ->
        formatTitleToken(
            token = token,
            isFirst = index == 0,
            isLast = index == finalTokens.lastIndex
        )
    }.joinToString(" ").replace(Regex("\\s+"), " ").trim()

    return if (extractedYear != null && !formattedTitle.contains(extractedYear)) {
        "$formattedTitle ($extractedYear)"
    } else {
        formattedTitle
    }
}

private fun formatTitleToken(token: String, isFirst: Boolean, isLast: Boolean): String {
    if (token.isBlank()) return ""
    if (EPISODE_CODE_REGEX.matches(token)) return token.uppercase(Locale.US)
    if (ROMAN_NUMERAL_REGEX.matches(token)) return token.uppercase(Locale.US)

    val lower = token.lowercase(Locale.US)
    if (!isFirst && !isLast && SMALL_CONNECTOR_WORDS.contains(lower)) {
        return lower
    }

    val hasMixedCase = token.any { it.isLowerCase() } && token.any { it.isUpperCase() }
    val isAllCapsWord = token.length >= 2 && token.all { !it.isLetter() || it.isUpperCase() }
    val isAllLowerWord = token.all { !it.isLetter() || it.isLowerCase() }

    return when {
        hasMixedCase -> token
        isAllCapsWord || isAllLowerWord -> {
            token.split('-').joinToString("-") { part ->
                part.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }.let { capitalized ->
                    if (part.length > 1 && part.all { !it.isLetter() || it.isUpperCase() }) {
                        part[0].uppercaseChar() + part.substring(1).lowercase(Locale.US)
                    } else {
                        capitalized
                    }
                }
            }
        }
        else -> token
    }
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
