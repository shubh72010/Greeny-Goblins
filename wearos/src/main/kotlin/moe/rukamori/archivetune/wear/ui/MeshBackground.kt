/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MeshBackground(
    artwork: Bitmap?,
    artworkKey: String,
    modifier: Modifier = Modifier,
) {
    var topColor by remember { mutableStateOf(Color(0xFF2A2404)) }
    var bottomColor by remember { mutableStateOf(Color(0xFF0A0A0D)) }

    LaunchedEffect(artworkKey, artwork) {
        if (artwork == null) {
            topColor = Color(0xFF262105)
            bottomColor = Color(0xFF08080A)
            return@LaunchedEffect
        }
        val (primary, secondary) =
            withContext(Dispatchers.Default) {
                val palette = Palette.from(artwork).generate()
                val p =
                    palette.getVibrantColor(
                        palette.getMutedColor(0xFF2E2A0B.toInt()),
                    )
                val s =
                    palette.getDarkMutedColor(
                        palette.getDarkVibrantColor(0xFF101014.toInt()),
                    )
                Color(p) to Color(s)
            }
        topColor = primary.copy(alpha = 0.42f)
        bottomColor = secondary.copy(alpha = 0.28f)
    }

    val animatedTop by animateColorAsState(topColor, tween(550), label = "meshTop")
    val animatedBottom by animateColorAsState(bottomColor, tween(550), label = "meshBottom")

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black)
                .background(
                    Brush.radialGradient(
                        colors = listOf(animatedTop, Color.Transparent),
                        center = Offset(220f, 90f),
                        radius = 340f,
                    ),
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(animatedBottom, Color.Transparent),
                        center = Offset(120f, 360f),
                        radius = 320f,
                    ),
                ),
    )
}
