/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

val JusPlayerGold = Color(0xFFFDE61E)
val WatchSurface = Color(0xFF141416)
val WatchSurfaceElevated = Color(0xFF1F2024)

private val JusPlayerWatchColors =
    ColorScheme(
        primary = JusPlayerGold,
        onPrimary = Color(0xFF111100),
        primaryContainer = Color(0xFF3A3506),
        onPrimaryContainer = Color(0xFFFFF59D),
        secondary = Color(0xFF8CD3FF),
        onSecondary = Color(0xFF002033),
        secondaryContainer = Color(0xFF1A2A35),
        onSecondaryContainer = Color(0xFFCDE9FF),
        tertiary = Color(0xFFFF7A96),
        onTertiary = Color(0xFF2D000D),
        background = Color.Black,
        onBackground = Color.White,
        surfaceContainerLow = Color(0xFF0D0D0F),
        surfaceContainer = WatchSurface,
        surfaceContainerHigh = WatchSurfaceElevated,
        onSurface = Color.White,
        onSurfaceVariant = Color(0xFFB3B5BD),
        outline = Color(0xFF42444D),
        outlineVariant = Color(0xFF2A2B31),
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF2B0000),
    )

@Composable
fun JusPlayerWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JusPlayerWatchColors,
        content = content,
    )
}
