package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogEntry
import com.example.data.model.DriveVideo
import com.example.data.model.SeriesGroup
import com.example.data.model.SeriesGrouping
import com.example.data.model.WatchProgress
import com.example.ui.LibraryFeedState
import com.example.ui.VideoFilter
import com.example.ui.components.QualityBadge
import com.example.ui.components.VideoThumbnail
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder

@Composable
fun SearchScreen(
    libraryState: LibraryFeedState,
    searchQuery: String,
    selectedFilter: VideoFilter,
    progressMap: Map<String, WatchProgress>,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (VideoFilter) -> Unit,
    onOpenDetails: (DriveVideo) -> Unit,
    modifier: Modifier = Modifier,
    catalogEntries: List<CatalogEntry>? = null,
    onOpenSeries: (SeriesGroup) -> Unit = {}
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val resolvedEntries = remember(catalogEntries, libraryState) {
        catalogEntries ?: SeriesGrouping.groupCatalog((libraryState as? LibraryFeedState.Ready)?.videos.orEmpty())
    }
    val baseEntries = remember(resolvedEntries, searchQuery) {
        if (searchQuery.isBlank()) resolvedEntries
        else resolvedEntries.filter { entry ->
            when (entry) {
                is CatalogEntry.Movie -> {
                    val v = entry.video
                    v.title.contains(searchQuery, ignoreCase = true) ||
                        v.rawName.contains(searchQuery, ignoreCase = true) ||
                        (v.folderName?.contains(searchQuery, ignoreCase = true) == true)
                }
                is CatalogEntry.Series -> {
                    entry.group.title.contains(searchQuery, ignoreCase = true) ||
                        entry.group.episodes.any { ep ->
                            ep.episodeTitle.contains(searchQuery, ignoreCase = true) ||
                                ep.video.title.contains(searchQuery, ignoreCase = true) ||
                                ep.video.rawName.contains(searchQuery, ignoreCase = true) ||
                                (ep.video.folderName?.contains(searchQuery, ignoreCase = true) == true)
                        }
                }
            }
        }
    }

    val filteredEntries = remember(baseEntries, selectedFilter) {
        fun matchesVideoFilter(video: DriveVideo): Boolean = when (selectedFilter) {
            VideoFilter.ALL -> true
            VideoFilter.HD_4K -> video.width >= 1260 || video.height >= 700
            VideoFilter.FEATURES -> video.durationMs >= 10 * 60 * 1000L
            VideoFilter.CLIPS -> video.durationMs in 1L until (10 * 60 * 1000L)
            VideoFilter.MP4 -> video.formatBadge == "MP4"
            VideoFilter.MKV -> video.formatBadge == "MKV"
        }
        baseEntries.filter { entry ->
            when (entry) {
                is CatalogEntry.Movie -> matchesVideoFilter(entry.video)
                is CatalogEntry.Series -> entry.group.episodes.any { matchesVideoFilter(it.video) }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SEARCH CINEMA",
                style = MaterialTheme.typography.headlineLarge,
                color = CrispWhite
            )
            Text(
                text = "${filteredEntries.size} titles",
                style = MaterialTheme.typography.labelMedium,
                color = SoftSilver
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onQueryChange,
            placeholder = {
                Text("Search titles, filenames, or formats...", color = MutedAsh)
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = SoftSilver
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = SoftSilver
                        )
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface,
                focusedBorderColor = CineRed,
                unfocusedBorderColor = SubtleBorder,
                focusedTextColor = CrispWhite,
                unfocusedTextColor = CrispWhite,
                cursorColor = CineRed
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(VideoFilter.entries) { filter ->
                val selected = filter == selectedFilter
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CineRed,
                        selectedLabelColor = CrispWhite,
                        containerColor = CardSurface,
                        labelColor = SoftSilver
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = SubtleBorder,
                        selectedBorderColor = CineRed
                    ),
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredEntries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isBlank()) "No videos match this filter." else "No videos matched \"$searchQuery\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftSilver
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 164.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("search_results_grid")
            ) {
                items(
                    items = filteredEntries,
                    key = { "grid_${it.stableId}" },
                    contentType = { if (it is CatalogEntry.Series) "series_grid_card" else "video_grid_card" }
                ) { entry ->
                    when (entry) {
                        is CatalogEntry.Series -> {
                            SeriesGridPosterCard(
                                series = entry.group,
                                onClick = { onOpenSeries(entry.group) }
                            )
                        }
                        is CatalogEntry.Movie -> {
                            VideoGridPosterCard(
                                video = entry.video,
                                progress = progressMap[entry.video.id],
                                onClick = { onOpenDetails(entry.video) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SeriesGridPosterCard(
    series: SeriesGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cover = series.coverVideo
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ElevatedSlate)
            .border(1.dp, SubtleBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("grid_series_card_${series.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(CardSurfaceHigh)
        ) {
            VideoThumbnail(
                thumbnailUrl = cover.thumbnailLink,
                contentDescription = series.title,
                videoId = cover.id,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.7f))
                        )
                    )
            )
            Surface(
                color = CineRed,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = "SERIES",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrispWhite,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ObsidianBlack.copy(alpha = 0.8f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${series.episodeCount} Eps",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrispWhite
                )
            }
        }
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = series.title,
                style = MaterialTheme.typography.titleSmall,
                color = CrispWhite,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (series.seasonCount > 1) {
                    "${series.seasonCount} Seasons • ${series.episodeCount} Episodes"
                } else {
                    "${series.episodeCount} Episodes"
                },
                style = MaterialTheme.typography.labelSmall,
                color = SoftSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VideoGridPosterCard(
    video: DriveVideo,
    progress: WatchProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ElevatedSlate)
            .border(1.dp, SubtleBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("grid_video_card_${video.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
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
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                QualityBadge(label = video.qualityBadge)
            }
            if (video.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ObsidianBlack.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = video.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrispWhite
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
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = CrispWhite,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = video.formatBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftSilver
                )
                if (video.formattedSize.isNotBlank()) {
                    Text(
                        text = "• ${video.formattedSize}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedAsh
                    )
                }
            }
        }
    }
}
