package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CatalogEntry
import com.example.data.model.CineProfile
import com.example.data.model.DriveVideo
import com.example.data.model.SeriesGroup
import com.example.data.model.SeriesGrouping
import com.example.data.model.WatchProgress
import com.example.ui.ContinueWatchingEntry
import com.example.ui.DriveConnectionState
import com.example.ui.LibraryFeedState
import com.example.ui.components.CinemaVideoRailCard
import com.example.ui.components.DriveConsentPromptCard
import com.example.ui.components.FeaturedHeroCard
import com.example.ui.components.SeriesRailCard
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldBadge
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder

@Composable
fun HomeScreen(
    activeProfile: CineProfile?,
    connectionState: DriveConnectionState,
    libraryState: LibraryFeedState,
    continueWatching: List<ContinueWatchingEntry>,
    myListVideos: List<DriveVideo>,
    watchlistIds: Set<String>,
    progressMap: Map<String, WatchProgress>,
    isUsingSharedServer: Boolean,
    isServerAdmin: Boolean,
    isServerSyncing: Boolean,
    onSwitchProfile: () -> Unit,
    onGrantDriveAccess: () -> Unit,
    onRetryConnect: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onPlayVideo: (DriveVideo, Long) -> Unit,
    onOpenDetails: (DriveVideo) -> Unit,
    onToggleWatchlist: (DriveVideo) -> Unit,
    onDismissContinueWatching: (String) -> Unit,
    modifier: Modifier = Modifier,
    catalogEntries: List<CatalogEntry>? = null,
    onOpenSeries: (SeriesGroup) -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CineRed.copy(alpha = 0.14f),
                            ElevatedSlate.copy(alpha = 0.25f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.width * 1.15f
                    )
                )
            }
    ) {
        HomeTopHeader(
            activeProfile = activeProfile,
            isUsingSharedServer = isUsingSharedServer,
            showRefresh = connectionState is DriveConnectionState.Connected || isUsingSharedServer,
            onSwitchProfile = onSwitchProfile,
            onRefresh = onRefreshLibrary
        )

        if (isServerSyncing) {
            LinearProgressIndicator(
                color = CineRed,
                trackColor = ElevatedSlate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }

        val readyVideos = (libraryState as? LibraryFeedState.Ready)?.videos.orEmpty()
        val resolvedCatalogEntries = remember(catalogEntries, readyVideos) {
            catalogEntries ?: SeriesGrouping.groupCatalog(readyVideos)
        }
        if (readyVideos.isNotEmpty()) {
            if (connectionState is DriveConnectionState.NeedsConsent || connectionState is DriveConnectionState.Error) {
                PlaybackAccessBanner(
                    isError = connectionState is DriveConnectionState.Error,
                    onAction = if (connectionState is DriveConnectionState.NeedsConsent) {
                        onGrantDriveAccess
                    } else {
                        onRetryConnect
                    }
                )
            }
            NetflixHomeCatalog(
                videos = readyVideos,
                catalogEntries = resolvedCatalogEntries,
                continueWatching = continueWatching,
                myListVideos = myListVideos,
                watchlistIds = watchlistIds,
                progressMap = progressMap,
                onPlayVideo = onPlayVideo,
                onOpenDetails = onOpenDetails,
                onOpenSeries = onOpenSeries,
                onToggleWatchlist = onToggleWatchlist,
                onDismissContinueWatching = onDismissContinueWatching
            )
            return
        }

        when {
            libraryState is LibraryFeedState.Loading || connectionState is DriveConnectionState.Checking -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = CineRed)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (isServerAdmin) "Scanning your Google Drive stock..." else "Loading CineDrive Server...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftSilver
                        )
                    }
                }
            }

            connectionState is DriveConnectionState.NeedsConsent -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DriveConsentPromptCard(
                        title = stringResource(R.string.connect_drive_title),
                        subtitle = stringResource(R.string.connect_drive_subtitle),
                        buttonLabel = stringResource(R.string.grant_drive_access),
                        onAction = onGrantDriveAccess,
                        modifier = Modifier.widthIn(max = 480.dp)
                    )
                }
            }

            connectionState is DriveConnectionState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DriveConsentPromptCard(
                        title = "Google Drive Connection Needed",
                        subtitle = connectionState.message,
                        buttonLabel = "Reconnect Google Drive",
                        onAction = onRetryConnect,
                        modifier = Modifier.widthIn(max = 480.dp)
                    )
                }
            }

            libraryState is LibraryFeedState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DriveConsentPromptCard(
                        title = "Unable to Load Videos",
                        subtitle = libraryState.message,
                        buttonLabel = "Retry",
                        onAction = onRefreshLibrary,
                        modifier = Modifier.widthIn(max = 480.dp)
                    )
                }
            }

            else -> {
                EmptyDriveLibraryView(
                    isServerAdmin = isServerAdmin,
                    onRefresh = onRefreshLibrary
                )
            }
        }
    }
}

@Composable
fun PlaybackAccessBanner(
    isError: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CineRed.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("playback_access_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = CineRed,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isError) {
                    "Reconnect Drive access to stream videos."
                } else {
                    "Grant 1-tap playback access to stream server videos."
                },
                style = MaterialTheme.typography.bodySmall,
                color = SoftSilver,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = CineRed, contentColor = CrispWhite),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("banner_allow_playback_button")
            ) {
                Text("Allow", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    activeProfile: CineProfile?,
    isUsingSharedServer: Boolean,
    showRefresh: Boolean,
    onSwitchProfile: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CineRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = CrispWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "CINEDRIVE",
                style = MaterialTheme.typography.headlineLarge,
                color = CrispWhite
            )
            if (isUsingSharedServer) {
                Surface(
                    color = EmeraldBadge.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, EmeraldBadge.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "Server Connected",
                            tint = EmeraldBadge,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "SERVER",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBadge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (activeProfile != null) {
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onSwitchProfile)
                        .testTag("home_switch_profile_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProfileAvatarBadge(
                            name = activeProfile.name,
                            avatarIndex = activeProfile.avatarIndex,
                            kidsMode = activeProfile.kidsMode,
                            sizeDp = 28
                        )
                        Text(
                            text = activeProfile.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = CrispWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 100.dp)
                        )
                    }
                }
            }

            if (showRefresh) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_library_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Drive library",
                        tint = CrispWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun NetflixHomeCatalog(
    videos: List<DriveVideo>,
    catalogEntries: List<CatalogEntry>,
    continueWatching: List<ContinueWatchingEntry>,
    myListVideos: List<DriveVideo>,
    watchlistIds: Set<String>,
    progressMap: Map<String, WatchProgress>,
    onPlayVideo: (DriveVideo, Long) -> Unit,
    onOpenDetails: (DriveVideo) -> Unit,
    onOpenSeries: (SeriesGroup) -> Unit,
    onToggleWatchlist: (DriveVideo) -> Unit,
    onDismissContinueWatching: (String) -> Unit
) {
    val seriesByVideoId = remember(catalogEntries) {
        buildMap {
            catalogEntries.filterIsInstance<CatalogEntry.Series>().forEach { entry ->
                entry.group.episodes.forEach { ep -> put(ep.video.id, entry.group) }
            }
        }
    }
    val featured = remember(videos, continueWatching) {
        continueWatching.firstOrNull()?.video
            ?: videos.firstOrNull { !it.thumbnailLink.isNullOrBlank() && (it.width >= 1260 || it.height >= 700) }
            ?: videos.first()
    }
    val featuredSeries = remember(featured, seriesByVideoId) {
        seriesByVideoId[featured.id]
    }
    val seriesEntries = remember(catalogEntries) {
        catalogEntries.filterIsInstance<CatalogEntry.Series>()
    }
    val hdAnd4kEntries = remember(catalogEntries) {
        catalogEntries.filter { entry ->
            when (entry) {
                is CatalogEntry.Movie -> entry.video.width >= 1260 || entry.video.height >= 700
                is CatalogEntry.Series -> entry.group.episodes.any { it.video.width >= 1260 || it.video.height >= 700 }
            }
        }
    }
    val longFormEntries = remember(catalogEntries) {
        catalogEntries.filter { entry ->
            when (entry) {
                is CatalogEntry.Movie -> entry.video.durationMs >= 10 * 60 * 1000L
                is CatalogEntry.Series -> entry.group.episodes.any { it.video.durationMs >= 10 * 60 * 1000L }
            }
        }
    }
    val shortClipEntries = remember(catalogEntries) {
        catalogEntries.filter { entry ->
            entry is CatalogEntry.Movie && entry.video.durationMs in 1L until (10 * 60 * 1000L)
        }
    }
    val seriesTitleKeys = remember(seriesEntries) {
        seriesEntries.map { it.title.trim().lowercase() }.toSet()
    }
    val folderRails = remember(catalogEntries, seriesTitleKeys) {
        catalogEntries
            .mapNotNull { entry ->
                val folderName = when (entry) {
                    is CatalogEntry.Movie -> entry.video.folderName
                    is CatalogEntry.Series -> entry.group.folderName
                }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                folderName to entry
            }
            .groupBy({ it.first }, { it.second })
            .entries
            .filter { (folderTitle, entriesInFolder) ->
                !(entriesInFolder.size == 1 &&
                    entriesInFolder.first() is CatalogEntry.Series &&
                    seriesTitleKeys.contains(folderTitle.trim().lowercase()))
            }
            .sortedBy { it.key.lowercase() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_catalog_list"),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "hero", contentType = "hero") {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                val featProgress = progressMap[featured.id]
                val resumeMs = if (featProgress != null && !featProgress.completed && featProgress.positionMs > 2000L) {
                    featProgress.positionMs
                } else {
                    0L
                }
                FeaturedHeroCard(
                    video = featured,
                    progress = featProgress,
                    inWatchlist = watchlistIds.contains(featured.id),
                    onPlayClick = { onPlayVideo(featured, resumeMs) },
                    onToggleWatchlist = { onToggleWatchlist(featured) },
                    onDetailsClick = {
                        if (featuredSeries != null) {
                            onOpenSeries(featuredSeries)
                        } else {
                            onOpenDetails(featured)
                        }
                    },
                    seriesGroup = featuredSeries,
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        }

        if (continueWatching.isNotEmpty()) {
            item(key = "continue_watching", contentType = "rail") {
                VideoRailSection(title = "Continue Watching") {
                    items(continueWatching, key = { "cw_${it.video.id}" }, contentType = { "video_card" }) { entry ->
                        CinemaVideoRailCard(
                            video = entry.video,
                            progress = entry.progress,
                            onClick = { onPlayVideo(entry.video, entry.progress.positionMs) },
                            onPlayDirect = { onPlayVideo(entry.video, entry.progress.positionMs) },
                            onDismissProgress = { onDismissContinueWatching(entry.video.id) }
                        )
                    }
                }
            }
        }

        if (seriesEntries.isNotEmpty()) {
            item(key = "series_rail", contentType = "rail") {
                VideoRailSection(title = "Series & Shows") {
                    items(seriesEntries, key = { "serrail_${it.stableId}" }, contentType = { "series_card" }) { entry ->
                        SeriesRailCard(
                            series = entry.group,
                            progressMap = progressMap,
                            onClick = { onOpenSeries(entry.group) }
                        )
                    }
                }
            }
        }

        if (myListVideos.isNotEmpty()) {
            item(key = "my_list_rail", contentType = "rail") {
                VideoRailSection(title = "My List") {
                    items(myListVideos, key = { "ml_${it.id}" }, contentType = { "video_card" }) { video ->
                        CinemaVideoRailCard(
                            video = video,
                            progress = progressMap[video.id],
                            onClick = { onOpenDetails(video) },
                            onPlayDirect = {
                                val pos = progressMap[video.id]?.takeIf { !it.completed }?.positionMs ?: 0L
                                onPlayVideo(video, pos)
                            }
                        )
                    }
                }
            }
        }

        item(key = "recently_added", contentType = "rail") {
            VideoRailSection(title = "In Stock on Server") {
                items(
                    items = catalogEntries.take(20),
                    key = { "recent_${it.stableId}" },
                    contentType = { if (it is CatalogEntry.Series) "series_card" else "video_card" }
                ) { entry ->
                    CatalogEntryCard(
                        entry = entry,
                        railPrefix = "recent",
                        progressMap = progressMap,
                        onPlayVideo = onPlayVideo,
                        onOpenDetails = onOpenDetails,
                        onOpenSeries = onOpenSeries
                    )
                }
            }
        }

        if (hdAnd4kEntries.isNotEmpty()) {
            item(key = "hd_4k_rail", contentType = "rail") {
                VideoRailSection(title = "4K & HD Cinema") {
                    items(
                        items = hdAnd4kEntries,
                        key = { "hd_${it.stableId}" },
                        contentType = { if (it is CatalogEntry.Series) "series_card" else "video_card" }
                    ) { entry ->
                        CatalogEntryCard(
                            entry = entry,
                            railPrefix = "hd",
                            progressMap = progressMap,
                            onPlayVideo = onPlayVideo,
                            onOpenDetails = onOpenDetails,
                            onOpenSeries = onOpenSeries
                        )
                    }
                }
            }
        }

        if (longFormEntries.isNotEmpty()) {
            item(key = "long_form_rail", contentType = "rail") {
                VideoRailSection(title = "Feature Length") {
                    items(
                        items = longFormEntries,
                        key = { "long_${it.stableId}" },
                        contentType = { if (it is CatalogEntry.Series) "series_card" else "video_card" }
                    ) { entry ->
                        CatalogEntryCard(
                            entry = entry,
                            railPrefix = "long",
                            progressMap = progressMap,
                            onPlayVideo = onPlayVideo,
                            onOpenDetails = onOpenDetails,
                            onOpenSeries = onOpenSeries
                        )
                    }
                }
            }
        }

        if (shortClipEntries.isNotEmpty()) {
            item(key = "short_clips_rail", contentType = "rail") {
                VideoRailSection(title = "Clips & Quick Watch") {
                    items(
                        items = shortClipEntries,
                        key = { "clip_${it.stableId}" },
                        contentType = { "video_card" }
                    ) { entry ->
                        CatalogEntryCard(
                            entry = entry,
                            railPrefix = "clip",
                            progressMap = progressMap,
                            onPlayVideo = onPlayVideo,
                            onOpenDetails = onOpenDetails,
                            onOpenSeries = onOpenSeries
                        )
                    }
                }
            }
        }

        folderRails.forEach { (folderTitle, entriesInFolder) ->
            item(key = "folder_rail_$folderTitle", contentType = "rail") {
                VideoRailSection(title = folderTitle) {
                    items(
                        items = entriesInFolder,
                        key = { "fld_${folderTitle}_${it.stableId}" },
                        contentType = { if (it is CatalogEntry.Series) "series_card" else "video_card" }
                    ) { entry ->
                        CatalogEntryCard(
                            entry = entry,
                            railPrefix = "fld_${folderTitle.lowercase().replace(' ', '_')}",
                            progressMap = progressMap,
                            onPlayVideo = onPlayVideo,
                            onOpenDetails = onOpenDetails,
                            onOpenSeries = onOpenSeries
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogEntryCard(
    entry: CatalogEntry,
    railPrefix: String,
    progressMap: Map<String, WatchProgress>,
    onPlayVideo: (DriveVideo, Long) -> Unit,
    onOpenDetails: (DriveVideo) -> Unit,
    onOpenSeries: (SeriesGroup) -> Unit
) {
    when (entry) {
        is CatalogEntry.Series -> {
            SeriesRailCard(
                series = entry.group,
                progressMap = progressMap,
                onClick = { onOpenSeries(entry.group) },
                cardTestTag = "series_card_${railPrefix}_${entry.group.id}"
            )
        }
        is CatalogEntry.Movie -> {
            val video = entry.video
            CinemaVideoRailCard(
                video = video,
                progress = progressMap[video.id],
                onClick = { onOpenDetails(video) },
                onPlayDirect = {
                    val pos = progressMap[video.id]?.takeIf { !it.completed }?.positionMs ?: 0L
                    onPlayVideo(video, pos)
                }
            )
        }
    }
}

@Composable
private fun VideoRailSection(
    title: String,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CineRed)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = CrispWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
private fun EmptyDriveLibraryView(
    isServerAdmin: Boolean,
    onRefresh: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_drive),
                contentDescription = "No videos in Google Drive",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = if (isServerAdmin) stringResource(R.string.empty_drive_title) else "Server Catalog Empty",
                style = MaterialTheme.typography.headlineMedium,
                color = CrispWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isServerAdmin) {
                    "Upload MP4, MKV, MOV, or WebM videos to your Google Drive and tap Scan Drive to stock the server."
                } else {
                    "Sign in once with the server owner's Google account (sayantanb2000@gmail.com) to publish your Drive videos to the shared server."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = SoftSilver,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColors(containerColor = CineRed, contentColor = CrispWhite),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_refresh_button")
            ) {
                Text(if (isServerAdmin) "Scan Drive Again" else "Refresh Server", fontWeight = FontWeight.Bold)
            }
        }
    }
}
