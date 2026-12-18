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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DriveVideo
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
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val baseVideos = remember(libraryState, searchQuery) {
        val all = (libraryState as? LibraryFeedState.Ready)?.videos.orEmpty()
        if (searchQuery.isBlank()) all
        else all.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.rawName.contains(searchQuery, ignoreCase = true) ||
                (it.folderName?.contains(searchQuery, ignoreCase = true) == true)
        }
    }

    val filteredVideos = remember(baseVideos, selectedFilter) {
        when (selectedFilter) {
            VideoFilter.ALL -> baseVideos
            VideoFilter.HD_4K -> baseVideos.filter { it.width >= 1260 || it.height >= 700 }
            VideoFilter.FEATURES -> baseVideos.filter { it.durationMs >= 10 * 60 * 1000L }
            VideoFilter.CLIPS -> baseVideos.filter { it.durationMs in 1L until (10 * 60 * 1000L) }
            VideoFilter.MP4 -> baseVideos.filter { it.formatBadge == "MP4" }
            VideoFilter.MKV -> baseVideos.filter { it.formatBadge == "MKV" }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        Text(
            text = "SEARCH DRIVE",
            style = MaterialTheme.typography.headlineLarge,
            color = CrispWhite,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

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

        if (filteredVideos.isEmpty()) {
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
                items(filteredVideos, key = { "grid_${it.id}" }, contentType = { "video_grid_card" }) { video ->
                    VideoGridPosterCard(
                        video = video,
                        progress = progressMap[video.id],
                        onClick = { onOpenDetails(video) }
                    )
                }
            }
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
