package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.DriveFolder
import com.example.data.model.DriveVideo
import com.example.data.model.WatchProgress
import com.example.data.model.formatDuration
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldBadge
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.WarmAmber

@Composable
fun VideoThumbnail(
    thumbnailUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    highRes: Boolean = false,
    videoId: String? = null
) {
    var useDriveFallbackUrl by remember(thumbnailUrl, videoId) {
        mutableStateOf(false)
    }
    val effectiveUrl = when {
        !useDriveFallbackUrl && !thumbnailUrl.isNullOrBlank() -> thumbnailUrl
        !videoId.isNullOrBlank() -> "https://drive.google.com/thumbnail?id=$videoId&sz=${if (highRes) "w720" else "w480"}"
        else -> null
    }
    if (effectiveUrl.isNullOrBlank()) {
        Box(
            modifier = modifier.background(CardSurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_cinema_hero),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alpha = 0.45f,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = SoftSilver.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp)
            )
        }
    } else {
        val context = LocalContext.current
        val request = androidx.compose.runtime.remember(context, effectiveUrl, highRes) {
            ImageRequest.Builder(context)
                .data(effectiveUrl)
                .size(if (highRes) 720 else 420, if (highRes) 405 else 236)
                .crossfade(150)
                .build()
        }
        val fallback = painterResource(id = R.drawable.img_cinema_hero)
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            error = fallback,
            onError = {
                if (!useDriveFallbackUrl && !videoId.isNullOrBlank() && !thumbnailUrl.isNullOrBlank()) {
                    useDriveFallbackUrl = true
                }
            },
            modifier = modifier.background(CardSurfaceHigh)
        )
    }
}

@Composable
fun FeaturedHeroCard(
    video: DriveVideo,
    progress: WatchProgress?,
    inWatchlist: Boolean,
    onPlayClick: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDetailsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(430.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, SubtleBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onDetailsClick)
            .testTag("hero_banner_card")
    ) {
        VideoThumbnail(
            thumbnailUrl = video.thumbnailLink,
            contentDescription = video.title,
            highRes = true,
            videoId = video.id,
            modifier = Modifier.fillMaxSize()
        )

        // Cinematic gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBlack.copy(alpha = 0.15f),
                            ObsidianBlack.copy(alpha = 0.35f),
                            ObsidianBlack.copy(alpha = 0.88f),
                            ObsidianBlack
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = CineRed,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "DRIVE FEATURED",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrispWhite,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                QualityBadge(label = video.qualityBadge)
                QualityBadge(label = video.formatBadge)
                if (video.durationMs > 0L) {
                    Text(
                        text = video.formattedDuration,
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftSilver
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = video.title,
                style = MaterialTheme.typography.displayMedium,
                color = CrispWhite,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (progress != null && !progress.completed && progress.positionMs > 2000L) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { progress.progressFraction },
                        color = CineRed,
                        trackColor = CardSurfaceHigh,
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                    Text(
                        text = "Resume ${formatDuration(progress.positionMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftSilver
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlayClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrispWhite,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_play_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (progress != null && !progress.completed && progress.positionMs > 2000L) {
                            stringResource(R.string.action_resume)
                        } else {
                            stringResource(R.string.action_play)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onToggleWatchlist,
                    border = BorderStroke(1.dp, SubtleBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CardSurface.copy(alpha = 0.85f),
                        contentColor = CrispWhite
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_watchlist_button")
                ) {
                    Icon(
                        imageVector = if (inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = if (inWatchlist) "Remove from My List" else "Add to My List",
                        tint = if (inWatchlist) EmeraldBadge else CrispWhite,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_my_list),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Surface(
                    color = CardSurface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    IconButton(
                        onClick = onDetailsClick,
                        modifier = Modifier.testTag("hero_details_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.action_info),
                            tint = CrispWhite
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CinemaVideoRailCard(
    video: DriveVideo,
    progress: WatchProgress? = null,
    onClick: () -> Unit,
    onPlayDirect: (() -> Unit)? = null,
    onDismissProgress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(210.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ElevatedSlate)
            .border(1.dp, SubtleBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("video_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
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
                            colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.65f))
                        )
                    )
            )

            // Quality pill top-left
            Box(modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                QualityBadge(label = video.qualityBadge)
            }

            // Optional dismiss button for Continue Watching
            if (onDismissProgress != null) {
                IconButton(
                    onClick = onDismissProgress,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("dismiss_progress_${video.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(ObsidianBlack.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove from Continue Watching",
                            tint = CrispWhite,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Play badge center or bottom-right
            if (onPlayDirect != null) {
                IconButton(
                    onClick = onPlayDirect,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .testTag("quick_play_${video.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ObsidianBlack.copy(alpha = 0.72f))
                            .border(1.5.dp, CrispWhite.copy(alpha = 0.9f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play ${video.title}",
                            tint = CrispWhite,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Duration pill bottom-right
            if (video.durationMs > 0L) {
                Surface(
                    color = ObsidianBlack.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = video.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrispWhite,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Crimson progress bar at bottom edge of thumbnail
            if (progress != null && progress.positionMs > 0L && progress.durationMs > 0L) {
                LinearProgressIndicator(
                    progress = { progress.progressFraction },
                    color = CineRed,
                    trackColor = CardSurfaceHigh.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.5.dp)
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = CrispWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            val metaText = buildString {
                append(video.formatBadge)
                if (video.formattedSize.isNotBlank()) {
                    append(" • ")
                    append(video.formattedSize)
                }
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                color = SoftSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QualityBadge(label: String) {
    val highlight = label == "4K" || label == "1080p"
    Surface(
        color = if (highlight) WarmAmber.copy(alpha = 0.18f) else ObsidianBlack.copy(alpha = 0.75f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(
            1.dp,
            if (highlight) WarmAmber.copy(alpha = 0.65f) else SubtleBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) WarmAmber else CrispWhite,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun DriveFolderCard(
    folder: DriveFolder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("folder_card_${folder.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CineRed.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = CineRed,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Google Drive Folder",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedAsh
                )
            }
        }
    }
}

@Composable
fun DriveConsentPromptCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CineRed.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    tint = CineRed,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = CrispWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SoftSilver
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CineRed,
                    contentColor = CrispWhite
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("grant_drive_access_button")
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDetailBottomSheet(
    video: DriveVideo,
    progress: WatchProgress?,
    inWatchlist: Boolean,
    onDismiss: () -> Unit,
    onPlay: (startPositionMs: Long) -> Unit,
    onToggleWatchlist: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resumeMs = if (progress != null && !progress.completed && progress.positionMs > 2000L) {
        progress.positionMs
    } else {
        0L
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ElevatedSlate,
        contentColor = CrispWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(CardSurfaceHigh)
            ) {
                VideoThumbnail(
                    thumbnailUrl = video.thumbnailLink,
                    contentDescription = video.title,
                    highRes = true,
                    videoId = video.id,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ElevatedSlate)
                            )
                        )
                )
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QualityBadge(label = video.qualityBadge)
                    QualityBadge(label = video.formatBadge)
                    if (video.width > 0 && video.height > 0) {
                        Text(
                            text = "${video.width}×${video.height}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftSilver
                        )
                    }
                    if (video.formattedSize.isNotBlank()) {
                        Text(
                            text = "• ${video.formattedSize}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftSilver
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = video.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = CrispWhite
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "File: ${video.rawName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedAsh,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (resumeMs > 0L && progress != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { progress.progressFraction },
                        color = CineRed,
                        trackColor = CardSurfaceHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Paused at ${formatDuration(resumeMs)} of ${formatDuration(video.durationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftSilver
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = { onPlay(resumeMs) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrispWhite,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("detail_play_button")
                ) {
                    Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (resumeMs > 0L) "Resume Streaming" else "Stream Video",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (resumeMs > 0L) {
                        OutlinedButton(
                            onClick = { onPlay(0L) },
                            border = BorderStroke(1.dp, SubtleBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_restart_button")
                        ) {
                            Text("Play from Start", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    OutlinedButton(
                        onClick = onToggleWatchlist,
                        border = BorderStroke(1.dp, SubtleBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_watchlist_button")
                    ) {
                        Icon(
                            imageVector = if (inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (inWatchlist) EmeraldBadge else CrispWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (inWatchlist) "In My List" else "Add to My List",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
