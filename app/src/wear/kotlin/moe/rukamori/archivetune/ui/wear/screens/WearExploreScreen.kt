package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.components.BrowseCell
import moe.rukamori.archivetune.ui.wear.components.SongCell
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.WearType
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

@Composable
fun WearExploreScreen(
    viewModel: MainViewModel,
    onPlaySong: (List<Song>, Int) -> Unit,
    onOpenDetail: (String, String, String, String?, BrowseType) -> Unit,
    onSongMenu: (Song) -> Unit = {},
) {
    LaunchedEffect(Unit) { viewModel.loadExplore() }
    val explore by viewModel.explore.collectAsStateWithLifecycle()
    val selected by viewModel.selectedMoodGenre.collectAsStateWithLifecycle()
    val shelves by viewModel.moodGenreShelves.collectAsStateWithLifecycle()

    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            val mood = selected
            if (mood == null) {
                item(key = "header") { Header("Explore") }
                when (val exploreState = explore) {
                    is UiState.Loading -> item(key = "explore-loading") { Hint(stringResource(R.string.loading)) }
                    is UiState.Error -> item(key = "explore-error") { Hint(exploreState.message) }
                    is UiState.Success -> {
                        exploreState.data.forEachIndexed { sectionIndex, section ->
                            item(key = "explore-header-$sectionIndex") { Header(section.title) }
                            items(section.items, key = { moodItem -> "mood-${moodItem.browseId}-${moodItem.title}" }) { moodItem ->
                                Cell(onClick = { viewModel.openMoodGenre(moodItem) }) {
                                    Text(
                                        text = moodItem.title,
                                        style = WearType.row,
                                        color = Color.White,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(text = "›", style = WearType.row, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "header") { Header(mood.title) }
                item(key = "back") {
                    Cell(onClick = { viewModel.closeMoodGenre() }) {
                        Text("‹ All moods", style = WearType.row, color = Color.White, maxLines = 1)
                    }
                }
                when (val shelvesState = shelves) {
                    is UiState.Loading -> item(key = "shelves-loading") { Hint(stringResource(R.string.loading)) }
                    is UiState.Error -> item(key = "shelves-error") { Hint(shelvesState.message) }
                    is UiState.Success -> {
                        shelvesState.data.forEachIndexed { shelfIndex, shelf ->
                            if (shelf.title.isNotBlank()) {
                                item(key = "shelf-header-$shelfIndex") { Header(shelf.title) }
                            }
                            val shelfSongs = shelf.items.mapNotNull { it.song }
                            items(shelf.items, key = { item -> "mood-shelf-$shelfIndex-${item.videoId ?: item.browseId ?: item.title}" }) { item ->
                                val song = item.song
                                if (song != null) {
                                    SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(shelfSongs, shelfSongs.indexOf(song).coerceAtLeast(0)) }
                                } else {
                                    BrowseCell(
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                        onClick = {
                                            onOpenDetail(
                                                item.browseId.orEmpty(),
                                                item.title,
                                                item.subtitle.orEmpty(),
                                                item.thumbnailUrl,
                                                item.type,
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
}
