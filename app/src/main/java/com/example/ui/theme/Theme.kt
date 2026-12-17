package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.view.WindowCompat

private val CineDriveColorScheme = darkColorScheme(
    primary = CineRed,
    onPrimary = CrispWhite,
    primaryContainer = CineRedContainer,
    onPrimaryContainer = CineRedGlow,
    secondary = WarmAmber,
    onSecondary = ObsidianBlack,
    secondaryContainer = CardSurfaceHigh,
    onSecondaryContainer = CrispWhite,
    tertiary = EmeraldBadge,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = CrispWhite,
    surface = ElevatedSlate,
    onSurface = CrispWhite,
    surfaceVariant = CardSurface,
    onSurfaceVariant = SoftSilver,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ElevatedSlate,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = CardSurfaceHigh,
    outline = SubtleBorder,
    outlineVariant = SubtleBorder,
    error = CineRedGlow,
    onError = ObsidianBlack
)

val CineDriveShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CineDriveTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = CineDriveColorScheme,
        typography = CineDriveTypography,
        shapes = CineDriveShapes,
        content = content
    )
}
