// The phone player's lyrics, watch-sized: synced lines track the playhead.
package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.Secondary
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush
import moe.rukamori.archivetune.ui.wear.theme.WearType

@Composable
fun WearLyricsScreen(
    viewModel: MainViewModel,
    song: Song?,
    positionMs: Long,
    durationMs: Long,
) {
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val checked by viewModel.lyricsChecked.collectAsStateWithLifecycle()

    LaunchedEffect(song?.videoId) {
        song?.let { viewModel.loadLyrics(it.videoId, it.title, it.artist, durationMs, it.albumName) }
    }

    val lines = lyrics.orEmpty()
    val synced = lines.any { it.timeMs > 0L }
    val currentIndex = remember(lines, positionMs) {
        if (!synced) -1 else lines.indexOfLast { it.timeMs <= positionMs }
    }
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    LaunchedEffect(currentIndex) {
        // +1 for the header item.
        if (currentIndex >= 0) state.animateScrollToItem(currentIndex + 1)
    }

    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header(song?.title ?: "Lyrics") }
            when {
                song == null -> item(key = "none") { Hint("Nothing is playing.") }
                lines.isEmpty() -> item(key = "empty") {
                    Hint(if (checked) "No lyrics found for this song." else "Finding lyrics…")
                }
                else -> itemsIndexed(lines, key = { index, line -> "lyric-$index-${line.timeMs}" }) { index, line ->
                    val active = index == currentIndex
                    Text(
                        text = line.text,
                        style = if (active) WearType.header else WearType.subtitle,
                        color = if (active) Color.White else Secondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
