package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CineProfile
import com.example.data.model.DriveVideo
import com.example.data.model.ServerConfig
import com.example.data.model.WatchProgress
import com.example.data.prefs.PlayerPreferences
import com.example.ui.DriveConnectionState
import com.example.ui.theme.CardSurface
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
fun MyListScreen(
    activeProfile: CineProfile?,
    userEmail: String?,
    userDisplayName: String?,
    connectionState: DriveConnectionState,
    isServerAdmin: Boolean,
    serverConfig: ServerConfig?,
    isServerSyncing: Boolean,
    isMakingStreamable: Boolean,
    scanAllDrive: Boolean,
    myListVideos: List<DriveVideo>,
    progressMap: Map<String, WatchProgress>,
    playerPrefs: PlayerPreferences,
    onSwitchProfile: () -> Unit,
    onSelectScanScope: (Boolean) -> Unit,
    onSyncServerNow: () -> Unit,
    onMakeAllStreamable: () -> Unit,
    onGrantDriveAccess: () -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetAutoPlayNext: (Boolean) -> Unit,
    onOpenDetails: (DriveVideo) -> Unit,
    onPlayVideo: (DriveVideo, Long) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("my_list_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") {
            Text(
                text = "MY LIST & PROFILE",
                style = MaterialTheme.typography.headlineLarge,
                color = CrispWhite
            )
        }

        if (activeProfile != null) {
            item(key = "active_profile_card") {
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CineRed.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileAvatarBadge(
                            name = activeProfile.name,
                            avatarIndex = activeProfile.avatarIndex,
                            kidsMode = activeProfile.kidsMode,
                            sizeDp = 50
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = activeProfile.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CrispWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (activeProfile.kidsMode) {
                                    Surface(
                                        color = WarmAmber,
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "KIDS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ObsidianBlack,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Active viewer watchlist & progress",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftSilver
                            )
                        }
                        OutlinedButton(
                            onClick = onSwitchProfile,
                            border = BorderStroke(1.dp, SubtleBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("switch_profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Switch")
                        }
                    }
                }
            }
        }

        item(key = "account_card") {
            Surface(
                color = ElevatedSlate,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SubtleBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(CineRed.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = CineRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                            style = MaterialTheme.typography.titleMedium,
                            color = CrispWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val statusText = when (connectionState) {
                            is DriveConnectionState.Connected -> "Drive Playback Authorized"
                            is DriveConnectionState.Checking -> "Checking Drive..."
                            else -> "Drive Playback Consent Needed"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (connectionState is DriveConnectionState.Connected) EmeraldBadge else SoftSilver
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, SubtleBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrispWhite),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }

        item(key = "drive_server_card") {
            DriveServerCard(
                isServerAdmin = isServerAdmin,
                serverConfig = serverConfig,
                connectionState = connectionState,
                isServerSyncing = isServerSyncing,
                isMakingStreamable = isMakingStreamable,
                scanAllDrive = scanAllDrive,
                onSelectScanScope = onSelectScanScope,
                onSyncServerNow = onSyncServerNow,
                onMakeAllStreamable = onMakeAllStreamable,
                onGrantDriveAccess = onGrantDriveAccess
            )
        }

        item(key = "playback_settings") {
            Surface(
                color = ElevatedSlate,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SubtleBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Streaming Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispWhite
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Default Playback Speed",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftSilver
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(speeds) { speed ->
                            val selected = playerPrefs.defaultPlaybackSpeed == speed
                            FilterChip(
                                selected = selected,
                                onClick = { onSetDefaultSpeed(speed) },
                                label = { Text("${speed}x") },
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
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Play Next Video",
                                style = MaterialTheme.typography.bodyLarge,
                                color = CrispWhite
                            )
                            Text(
                                text = "Automatically stream the next item in your folder",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedAsh
                            )
                        }
                        Switch(
                            checked = playerPrefs.autoPlayNext,
                            onCheckedChange = onSetAutoPlayNext,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CrispWhite,
                                checkedTrackColor = CineRed
                            ),
                            modifier = Modifier.testTag("autoplay_switch")
                        )
                    }
                }
            }
        }

        item(key = "saved_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = CineRed
                )
                Text(
                    text = "Saved in My List (${myListVideos.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = CrispWhite
                )
            }
        }

        if (myListVideos.isEmpty()) {
            item(key = "empty_mylist") {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Videos you save with \"+ My List\" appear here across all your devices.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftSilver,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(myListVideos, key = { "mylist_${it.id}" }) { video ->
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

@Composable
private fun DriveServerCard(
    isServerAdmin: Boolean,
    serverConfig: ServerConfig?,
    connectionState: DriveConnectionState,
    isServerSyncing: Boolean,
    isMakingStreamable: Boolean,
    scanAllDrive: Boolean,
    onSelectScanScope: (Boolean) -> Unit,
    onSyncServerNow: () -> Unit,
    onMakeAllStreamable: () -> Unit,
    onGrantDriveAccess: () -> Unit
) {
    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("drive_server_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = EmeraldBadge
                )
                Text(
                    text = if (isServerAdmin) "CineDrive Media Server (Host)" else "CineDrive Media Server",
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val totalVideos = serverConfig?.videoCount ?: 0L
            val streamableVideos = serverConfig?.streamableCount ?: 0L
            if (isServerAdmin) {
                Text(
                    text = if (serverConfig != null) {
                        "$totalVideos videos in stock • $streamableVideos ready for other phones (${serverConfig.rootFolderName})"
                    } else {
                        "Sync your Google Drive to stock the shared CineDrive server for all phones."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftSilver
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Server Source",
                    style = MaterialTheme.typography.labelMedium,
                    color = SoftSilver
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scanAllDrive,
                        onClick = { onSelectScanScope(true) },
                        label = { Text("All My Drive") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CineRed,
                            selectedLabelColor = CrispWhite,
                            containerColor = CardSurface,
                            labelColor = SoftSilver
                        )
                    )
                    FilterChip(
                        selected = !scanAllDrive,
                        onClick = { onSelectScanScope(false) },
                        label = { Text("Cinema Folder") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CineRed,
                            selectedLabelColor = CrispWhite,
                            containerColor = CardSurface,
                            labelColor = SoftSilver
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onSyncServerNow,
                    enabled = !isServerSyncing && !isMakingStreamable,
                    colors = ButtonDefaults.buttonColors(containerColor = CineRed, contentColor = CrispWhite),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sync_server_button")
                ) {
                    if (isServerSyncing) {
                        CircularProgressIndicator(
                            color = CrispWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Syncing Drive Stock...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(imageVector = Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sync Server Stock Now", fontWeight = FontWeight.Bold)
                    }
                }

                if (totalVideos > streamableVideos) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onMakeAllStreamable,
                        enabled = !isMakingStreamable && !isServerSyncing,
                        border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmAmber),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("make_streamable_button")
                    ) {
                        if (isMakingStreamable) {
                            CircularProgressIndicator(
                                color = WarmAmber,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Updating Share Access...")
                        } else {
                            Icon(imageVector = Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Make All Streamable (${totalVideos - streamableVideos} Private)")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Other emails can browse every video, and granting 'Anyone with the link' lets them play right away.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedAsh
                    )
                }
            } else {
                Text(
                    text = if (serverConfig != null) {
                        "Connected to ${serverConfig.serverName} • $totalVideos videos in stock"
                    } else {
                        "Waiting for server owner to sync stock from their Google Drive."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftSilver
                )
                if (connectionState !is DriveConnectionState.Connected) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onGrantDriveAccess,
                        colors = ButtonDefaults.buttonColors(containerColor = CineRed, contentColor = CrispWhite),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("viewer_allow_drive_button")
                    ) {
                        Text("Allow Drive Playback Access", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
