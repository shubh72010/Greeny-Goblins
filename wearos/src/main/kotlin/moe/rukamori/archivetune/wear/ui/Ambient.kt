/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.wear.data.NowPlayingState
import moe.rukamori.archivetune.wear.data.WearMode
import java.text.DateFormat
import java.util.Date

@Composable
fun AmbientOverlay(
    state: NowPlayingState,
    mode: WearMode,
) {
    var clockText by remember { mutableStateOf(formatTimeNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatTimeNow()
            delay(30_000L)
        }
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = clockText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Light,
            color = Color(0xFFBDBDBD),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = state.title.ifBlank { "JusPlayer" },
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (state.artist.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = state.artist,
                fontSize = 12.sp,
                color = Color(0xFF9E9E9E),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text =
                buildString {
                    append(if (mode == WearMode.STANDALONE) "Watch" else "Phone")
                    append(" • ")
                    append(if (state.isPlaying) "Playing" else "Paused")
                },
            fontSize = 11.sp,
            color = Color(0xFF757575),
        )
    }
}

private fun formatTimeNow(): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
