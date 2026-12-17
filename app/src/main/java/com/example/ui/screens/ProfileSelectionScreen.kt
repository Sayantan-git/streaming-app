package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CineProfile
import com.example.ui.ProfilesUiState
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.WarmAmber

data class ProfileAvatarStyle(
    val startColor: Color,
    val endColor: Color,
    val label: String
)

val PROFILE_AVATAR_STYLES = listOf(
    ProfileAvatarStyle(Color(0xFFE50914), Color(0xFF7A060C), "Crimson"),
    ProfileAvatarStyle(Color(0xFF0077B6), Color(0xFF023E8A), "Ocean"),
    ProfileAvatarStyle(Color(0xFF2B9348), Color(0xFF007F5F), "Emerald"),
    ProfileAvatarStyle(Color(0xFFF4A261), Color(0xFFE76F51), "Sunset"),
    ProfileAvatarStyle(Color(0xFF7209B7), Color(0xFF3A0CA3), "Violet"),
    ProfileAvatarStyle(Color(0xFF00B4D8), Color(0xFF0077B6), "Cyan"),
    ProfileAvatarStyle(Color(0xFFD90429), Color(0xFF8D99AE), "Ruby"),
    ProfileAvatarStyle(Color(0xFF52B788), Color(0xFF1B4332), "Forest")
)

@Composable
fun ProfileAvatarBadge(
    name: String,
    avatarIndex: Long,
    kidsMode: Boolean,
    sizeDp: Int = 40,
    modifier: Modifier = Modifier
) {
    val style = PROFILE_AVATAR_STYLES[avatarIndex.toInt().coerceIn(0, PROFILE_AVATAR_STYLES.lastIndex)]
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.24f).dp))
            .background(Brush.linearGradient(listOf(style.startColor, style.endColor))),
        contentAlignment = Alignment.Center
    ) {
        if (kidsMode) {
            Icon(
                imageVector = Icons.Rounded.ChildCare,
                contentDescription = "$name Kids Profile",
                tint = CrispWhite,
                modifier = Modifier.size((sizeDp * 0.54f).dp)
            )
        } else {
            Text(
                text = initial,
                style = if (sizeDp >= 80) MaterialTheme.typography.displayMedium else MaterialTheme.typography.titleMedium,
                color = CrispWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ProfileSelectionScreen(
    profilesState: ProfilesUiState,
    userEmail: String?,
    onSelectProfile: (CineProfile) -> Unit,
    onCreateProfile: (name: String, avatarIndex: Int, kidsMode: Boolean) -> Unit,
    onUpdateProfile: (profileId: String, name: String, avatarIndex: Int, kidsMode: Boolean) -> Unit,
    onDeleteProfile: (profileId: String) -> Unit,
    onSignOut: () -> Unit
) {
    var isManageMode by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<CineProfile?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ElevatedSlate, ObsidianBlack, ObsidianBlack)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("profile_selection_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "CINEDRIVE",
                    style = MaterialTheme.typography.headlineLarge,
                    color = CrispWhite
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { isManageMode = !isManageMode },
                    modifier = Modifier.testTag("manage_profiles_button")
                ) {
                    Icon(
                        imageVector = if (isManageMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (isManageMode) CineRed else CrispWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isManageMode) "Done" else "Manage",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isManageMode) CineRed else CrispWhite
                    )
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("profile_screen_sign_out")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = "Sign Out",
                        tint = SoftSilver
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = if (isManageMode) "Manage Profiles" else "Who's Watching?",
            style = MaterialTheme.typography.displayMedium,
            color = CrispWhite,
            textAlign = TextAlign.Center
        )
        if (!userEmail.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = userEmail,
                style = MaterialTheme.typography.bodySmall,
                color = MutedAsh,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        when (profilesState) {
            is ProfilesUiState.Loading -> {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = CineRed)
                }
            }

            is ProfilesUiState.Error -> {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = profilesState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftSilver,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is ProfilesUiState.Ready -> {
                val profiles = profilesState.profiles
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 132.dp),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 560.dp)
                        .testTag("profiles_grid")
                ) {
                    items(profiles, key = { it.id }) { profile ->
                        ProfileTileCard(
                            profile = profile,
                            isManageMode = isManageMode,
                            onClick = {
                                if (isManageMode) {
                                    editingProfile = profile
                                } else {
                                    onSelectProfile(profile)
                                }
                            }
                        )
                    }

                    if (profiles.size < 8) {
                        item(key = "add_profile") {
                            AddProfileTileCard(onClick = { showCreateDialog = true })
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateEditProfileDialog(
            existingProfile = null,
            canDelete = false,
            onDismiss = { showCreateDialog = false },
            onSave = { name, avatarIdx, kidsMode ->
                showCreateDialog = false
                onCreateProfile(name, avatarIdx, kidsMode)
            },
            onDelete = {}
        )
    }

    val toEdit = editingProfile
    if (toEdit != null) {
        val count = (profilesState as? ProfilesUiState.Ready)?.profiles?.size ?: 1
        CreateEditProfileDialog(
            existingProfile = toEdit,
            canDelete = count > 1,
            onDismiss = { editingProfile = null },
            onSave = { name, avatarIdx, kidsMode ->
                editingProfile = null
                onUpdateProfile(toEdit.id, name, avatarIdx, kidsMode)
            },
            onDelete = {
                editingProfile = null
                onDeleteProfile(toEdit.id)
            }
        )
    }
}

@Composable
private fun ProfileTileCard(
    profile: CineProfile,
    isManageMode: Boolean,
    onClick: () -> Unit
) {
    val style = PROFILE_AVATAR_STYLES[profile.avatarIndex.toInt().coerceIn(0, PROFILE_AVATAR_STYLES.lastIndex)]
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("profile_tile_${profile.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(style.startColor, style.endColor)))
                .border(
                    width = 2.dp,
                    color = if (isManageMode) CrispWhite.copy(alpha = 0.7f) else SubtleBorder,
                    shape = RoundedCornerShape(18.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (profile.kidsMode) {
                Icon(
                    imageVector = Icons.Rounded.ChildCare,
                    contentDescription = null,
                    tint = CrispWhite,
                    modifier = Modifier.size(54.dp)
                )
            } else {
                val initial = profile.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
                Text(
                    text = initial,
                    style = MaterialTheme.typography.displayLarge,
                    color = CrispWhite
                )
            }

            if (profile.kidsMode) {
                Surface(
                    color = WarmAmber,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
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

            if (isManageMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBlack.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CardSurface.copy(alpha = 0.9f))
                            .border(1.5.dp, CrispWhite, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit ${profile.name}",
                            tint = CrispWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = profile.name,
            style = MaterialTheme.typography.titleMedium,
            color = CrispWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AddProfileTileCard(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("add_profile_tile"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(CardSurface)
                .border(1.5.dp, SubtleBorder, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add Profile",
                tint = SoftSilver,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Add Profile",
            style = MaterialTheme.typography.titleMedium,
            color = SoftSilver,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CreateEditProfileDialog(
    existingProfile: CineProfile?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, avatarIndex: Int, kidsMode: Boolean) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(existingProfile?.name.orEmpty()) }
    var avatarIndex by remember { mutableIntStateOf(existingProfile?.avatarIndex?.toInt() ?: 0) }
    var kidsMode by remember { mutableStateOf(existingProfile?.kidsMode ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSlate,
        titleContentColor = CrispWhite,
        textContentColor = CrispWhite,
        title = {
            Text(
                text = if (existingProfile == null) "Create Profile" else "Edit Profile",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Profile Name", color = SoftSilver) },
                    placeholder = { Text("e.g., Alex, Family, Kids", color = MutedAsh) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Face, contentDescription = null, tint = SoftSilver)
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                        focusedBorderColor = CineRed,
                        unfocusedBorderColor = SubtleBorder,
                        focusedTextColor = CrispWhite,
                        unfocusedTextColor = CrispWhite,
                        cursorColor = CineRed
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Text(
                    text = "Avatar Theme",
                    style = MaterialTheme.typography.labelLarge,
                    color = SoftSilver
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(PROFILE_AVATAR_STYLES) { idx, style ->
                        val selected = idx == avatarIndex
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(listOf(style.startColor, style.endColor)))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) CrispWhite else SubtleBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { avatarIndex = idx }
                                .testTag("avatar_color_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected ${style.label}",
                                    tint = CrispWhite
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kids Profile",
                            style = MaterialTheme.typography.bodyLarge,
                            color = CrispWhite
                        )
                        Text(
                            text = "Display a Kids badge on this profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedAsh
                        )
                    }
                    Switch(
                        checked = kidsMode,
                        onCheckedChange = { kidsMode = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CrispWhite,
                            checkedTrackColor = CineRed
                        ),
                        modifier = Modifier.testTag("kids_mode_switch")
                    )
                }

                if (canDelete) {
                    OutlinedButton(
                        onClick = onDelete,
                        border = BorderStroke(1.dp, CineRed.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CineRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_profile_button")
                    ) {
                        Icon(imageVector = Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Profile")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), avatarIndex, kidsMode) },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = CineRed, contentColor = CrispWhite),
                modifier = Modifier.testTag("save_profile_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SoftSilver)
            }
        }
    )
}
