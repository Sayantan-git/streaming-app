package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DriveFolder
import com.example.data.model.DriveVideo
import com.example.data.model.WatchProgress
import com.example.ui.DriveConnectionState
import com.example.ui.FolderBreadcrumb
import com.example.ui.FolderBrowserState
import com.example.ui.components.DriveConsentPromptCard
import com.example.ui.components.DriveFolderCard
import com.example.ui.components.QualityBadge
import com.example.ui.components.VideoThumbnail
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder

@Composable
fun FoldersScreen(
    connectionState: DriveConnectionState,
    isUsingSharedServer: Boolean,
    folderStack: List<FolderBreadcrumb>,
    folderBrowserState: FolderBrowserState,
    progressMap: Map<String, WatchProgress>,
    onGrantDriveAccess: () -> Unit,
    onOpenFolder: (DriveFolder) -> Unit,
    onBreadcrumbClick: (Int) -> Unit,
    onNavigateUp: () -> Boolean,
    onPlayVideo: (DriveVideo, Long) -> Unit,
    onOpenDetails: (DriveVideo) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = folderStack.size > 1) {
        onNavigateUp()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (folderStack.size > 1) {
                IconButton(
                    onClick = { onNavigateUp() },
                    modifier = Modifier.testTag("folder_up_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Parent folder",
                        tint = CrispWhite
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = "DRIVE FOLDERS",
                style = MaterialTheme.typography.headlineLarge,
                color = CrispWhite
            )
        }

        // Breadcrumb bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(folderStack) { index, crumb ->
                val isCurrent = index == folderStack.lastIndex
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (isCurrent) CineRed.copy(alpha = 0.2f) else CardSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isCurrent) { onBreadcrumbClick(index) }
                    ) {
                        Text(
                            text = crumb.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isCurrent) CrispWhite else SoftSilver,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    if (!isCurrent) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MutedAsh,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isUsingSharedServer && (connectionState is DriveConnectionState.NeedsConsent || connectionState is DriveConnectionState.Error)) {
            PlaybackAccessBanner(
                isError = connectionState is DriveConnectionState.Error,
                onAction = onGrantDriveAccess
            )
        }

        if (!isUsingSharedServer && connectionState !is DriveConnectionState.Connected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                DriveConsentPromptCard(
                    title = "Connect Google Drive",
                    subtitle = "Grant read-only Drive permission to browse your folders.",
                    buttonLabel = "Grant Drive Access",
                    onAction = onGrantDriveAccess
                )
            }
            return
        }

        when (folderBrowserState) {
            is FolderBrowserState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = CineRed)
                }
            }

            is FolderBrowserState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = folderBrowserState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftSilver
                    )
                }
            }

            is FolderBrowserState.Ready -> {
                val folders = folderBrowserState.contents.folders
                val videos = folderBrowserState.contents.videos
                if (folders.isEmpty() && videos.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No videos or subfolders in this folder.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftSilver
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("folder_contents_list")
                    ) {
                        if (folders.isNotEmpty()) {
                            item(key = "folders_header", contentType = "header") {
                                Text(
                                    text = "Folders (${folders.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SoftSilver
                                )
                            }
                            items(folders, key = { "fld_${it.id}" }, contentType = { "folder_card" }) { folder ->
                                DriveFolderCard(
                                    folder = folder,
                                    onClick = { onOpenFolder(folder) }
                                )
                            }
                        }

                        if (videos.isNotEmpty()) {
                            item(key = "videos_header", contentType = "header") {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Videos (${videos.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SoftSilver
                                )
                            }
                            items(videos, key = { "fvid_${it.id}" }, contentType = { "video_row" }) { video ->
                                FolderVideoListRow(
                                    video = video,
                                    progress = progressMap[video.id],
                                    onClick = { onOpenDetails(video) },
                                    onPlayClick = {
                                        val pos = progressMap[video.id]?.takeIf { !it.completed }?.positionMs ?: 0L
                                        onPlayVideo(video, pos)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FolderVideoListRow(
    video: DriveVideo,
    progress: WatchProgress?,
    onClick: () -> Unit,
    onPlayClick: () -> Unit
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("folder_video_row_${video.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(78.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSurfaceHigh)
            ) {
                VideoThumbnail(
                    thumbnailUrl = video.thumbnailLink,
                    contentDescription = video.title,
                    videoId = video.id,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.6f))
                            )
                        )
                )
                if (video.durationMs > 0L) {
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = video.formattedDuration,
                            style = MaterialTheme.typography.labelSmall,
                            color = CrispWhite,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (progress != null && progress.positionMs > 0L && progress.durationMs > 0L) {
                    LinearProgressIndicator(
                        progress = { progress.progressFraction },
                        color = CineRed,
                        trackColor = CardSurfaceHigh,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = CrispWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QualityBadge(label = video.qualityBadge)
                    Text(
                        text = video.formatBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftSilver
                    )
                    if (video.formattedSize.isNotBlank()) {
                        Text(
                            text = "• ${video.formattedSize}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedAsh
                        )
                    }
                }
            }

            IconButton(
                onClick = onPlayClick,
                modifier = Modifier.testTag("folder_play_${video.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(CineRed.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${video.title}",
                        tint = CineRed,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
