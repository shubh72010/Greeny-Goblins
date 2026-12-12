package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.model.DetailPage
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.ui.wear.components.SongCell
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.player.ToggleCell
import moe.rukamori.archivetune.ui.wear.theme.WearType
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush
import androidx.wear.compose.material3.Text

@Composable
fun WearDetailScreen(
    page: DetailPage,
    onPlaySong: (List<Song>, Int) -> Unit,
    onPlayShuffled: (List<Song>) -> Unit,
    onToggleSubscription: (String) -> Unit,
    onOpenDetail: (String, String, String, String?, BrowseType) -> Unit,
    onSongMenu: (Song) -> Unit = {},
) {
    val songs = (page.songs as? UiState.Success)?.data.orEmpty()
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header(page.title) }
            if (page.subtitle.isNotBlank()) {
                item(key = "subtitle") { Hint(page.subtitle) }
            }
            if (!page.description.isNullOrBlank()) {
                item(key = "description") { Hint(page.description) }
            }
            if (songs.isNotEmpty()) {
                item(key = "play") {
                    Cell(onClick = { onPlaySong(songs, 0) }) {
                        Text("Play", style = WearType.row, color = Color.White, modifier = Modifier.weight(1f))
                    }
                }
                item(key = "shuffle-play") {
                    Cell(onClick = { onPlayShuffled(songs) }) {
                        Text("Shuffle", style = WearType.row, color = Color.White, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (page.type == BrowseType.ARTIST || page.type == BrowseType.PLAYLIST) {
                val subscribed = page.subscription.subscribed == true
                item(key = "subscribe") {
                    ToggleCell(
                        icon = if (subscribed) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                        label = if (subscribed) "Subscribed" else "Subscribe",
                        value = null,
                        active = subscribed,
                        onClick = { onToggleSubscription(page.browseId) },
                    )
                }
            }
            when (val songsState = page.songs) {
                is UiState.Loading -> item(key = "songs-loading") { Hint(stringResource(R.string.loading)) }
                is UiState.Error -> item(key = "songs-error") { Hint(songsState.message) }
                is UiState.Success -> {
                    itemsIndexed(songsState.data, key = { index, song -> "detail-$index-${song.videoId}" }) { index, song ->
                        SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(songsState.data, index) }
                    }
                }
            }
            // Related shelves (other versions, artist sections) as plain rows.
            page.sections.forEachIndexed { sectionIndex, shelf ->
                if (shelf.title.isNotBlank()) {
                    item(key = "section-header-$sectionIndex") { Header(shelf.title) }
                }
                val shelfSongs = shelf.items.mapNotNull { it.song }
                itemsIndexed(shelf.items, key = { index, item -> "section-$sectionIndex-$index-${item.videoId ?: item.browseId ?: item.title}" }) { _, item ->
                    val song = item.song
                    if (song != null) {
                        SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(shelfSongs, shelfSongs.indexOf(song).coerceAtLeast(0)) }
                    } else {
                        moe.rukamori.archivetune.ui.wear.components.BrowseCell(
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
