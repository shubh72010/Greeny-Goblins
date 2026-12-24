/*
 * JusPlayer (2026)
 * © Følius — https://github.com/shubh72010
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import java.util.Calendar
import kotlin.math.sin
import kotlin.random.Random

// ponytail: Christmas decoration — snow only, Dec 24–26; no setting, no cleanup needed after.
private fun isChristmasPeriod(): Boolean {
    val now = Calendar.getInstance()
    return now.get(Calendar.MONTH) == Calendar.DECEMBER && now.get(Calendar.DAY_OF_MONTH) in 24..26
}

private data class SnowFlake(
    val x: Float,
    val yOffset: Float,
    val speed: Float,
    val radius: Float,
    val alpha: Float,
    val phase: Float,
)

@Composable
fun ChristmasSnowOverlay(
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (!enabled || !isChristmasPeriod()) return

    val flakes =
        remember {
            val random = Random(1225)
            List(70) {
                SnowFlake(
                    x = random.nextFloat(),
                    yOffset = random.nextFloat(),
                    speed = 0.05f + random.nextFloat() * 0.09f,
                    radius = 1.5f + random.nextFloat() * 3f,
                    alpha = 0.35f + random.nextFloat() * 0.55f,
                    phase = random.nextFloat() * (2f * Math.PI.toFloat()),
                )
            }
        }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameMillis { frame ->
                if (start < 0) start = frame
                phase = ((frame - start) % 12_000L) / 12_000f
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        flakes.forEach { flake ->
            val progress = (flake.yOffset + phase * flake.speed * 12f) % 1.15f - 0.075f
            val y = progress * size.height
            val x = flake.x * size.width + sin(phase * 20f + flake.phase) * 12f
            drawCircle(
                color = Color.White.copy(alpha = flake.alpha),
                radius = flake.radius,
                center = Offset(x.coerceIn(0f, size.width), y.coerceIn(0f, size.height)),
            )
        }
    }
}
