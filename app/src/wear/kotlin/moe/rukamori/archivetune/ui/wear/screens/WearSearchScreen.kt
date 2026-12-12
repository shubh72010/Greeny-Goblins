// Voice is the watch's keyboard: say it, the stolen ViewModel searches.
package moe.rukamori.archivetune.ui.wear.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.model.SearchFilter
import moe.rukamori.archivetune.data.model.SearchResult
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.components.BrowseCell
import moe.rukamori.archivetune.ui.wear.components.SongCell
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.Cell
import moe.rukamori.archivetune.ui.wear.theme.Hairline
import moe.rukamori.archivetune.ui.wear.theme.WearType
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

@Composable
fun WearSearchScreen(
    viewModel: MainViewModel,
    onPlaySong: (List<Song>, Int) -> Unit,
    onOpenDetail: (String, String, String, String?, BrowseType) -> Unit,
    onSongMenu: (Song) -> Unit = {},
) {
    val context = LocalContext.current
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    var voiceUnavailable by remember { mutableStateOf(false) }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) {
            viewModel.searchFor(text)
        }
    }

    fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Search JusPlayer")
        if (intent.resolveActivity(context.packageManager) == null) {
            voiceUnavailable = true
        } else {
            voiceLauncher.launch(intent)
        }
    }

    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header("Search") }
            item(key = "voice") {
                Cell(onClick = ::launchVoiceSearch) {
                    Text(
                        text = "Voice search",
                        style = WearType.row,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = "›", style = WearType.row, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                }
            }
            if (voiceUnavailable) {
                item(key = "voice-unavailable") { Hint("Voice search is not available on this watch.") }
            }
            if (query.isNotBlank()) {
                item(key = "filters") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp),
                    ) {
                        for (f in SearchFilter.entries) {
                            val selected = f == filter
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else Cell)
                                    .border(1.dp, Hairline, CircleShape)
                                    .clickable { viewModel.onFilterChange(f) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = f.label,
                                    style = WearType.caption,
                                    color = if (selected) Color.Black else Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            if (query.isBlank()) {
                if (history.isNotEmpty()) {
                    item(key = "history-header") { Header("Recent") }
                    items(history, key = { "history-${it.id}" }) { entry ->
                        BrowseCell(title = entry.title, subtitle = null, thumbnailUrl = null) {
                            viewModel.searchFor(entry.title)
                        }
                    }
                }
            } else {
                item(key = "query") { Hint("Results for “$query”") }
                when (val resultState = results) {
                    null -> item(key = "results-none") { Hint(stringResource(R.string.loading)) }
                    is UiState.Loading -> item(key = "results-loading") { Hint(stringResource(R.string.loading)) }
                    is UiState.Error -> item(key = "results-error") { Hint(resultState.message) }
                    is UiState.Success -> {
                        val tracks = resultState.data.mapNotNull {
                            when (it) {
                                is SearchResult.TopTrack -> it.song
                                is SearchResult.Track -> it.song
                                is SearchResult.Browse -> null
                            }
                        }
                        itemsIndexed(resultState.data, key = { index, result ->
                            "result-$index-${when (result) {
                                is SearchResult.TopTrack -> result.song.videoId
                                is SearchResult.Track -> result.song.videoId
                                is SearchResult.Browse -> result.item.browseId
                            }}"
                        }) { _, result ->
                            when (result) {
                                is SearchResult.TopTrack -> SongCell(result.song, onMenu = { onSongMenu(result.song) }) {
                                    onPlaySong(tracks, tracks.indexOf(result.song).coerceAtLeast(0))
                                }
                                is SearchResult.Track -> SongCell(result.song, onMenu = { onSongMenu(result.song) }) {
                                    onPlaySong(tracks, tracks.indexOf(result.song).coerceAtLeast(0))
                                }
                                is SearchResult.Browse -> BrowseCell(
                                    title = result.item.title,
                                    subtitle = result.item.subtitle,
                                    thumbnailUrl = result.item.thumbnailUrl,
                                    onClick = {
                                        onOpenDetail(
                                            result.item.browseId,
                                            result.item.title,
                                            result.item.subtitle.orEmpty(),
                                            result.item.thumbnailUrl,
                                            result.item.type,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
