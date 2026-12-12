// The phone song menu (⋮), watch-sized: queue, like, artist, album.
package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.player.NavCell
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

@Composable
fun WearSongActionsScreen(
    song: Song,
    liked: Boolean,
    canLike: Boolean,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenAlbum: () -> Unit,
) {
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header(song.title) }
            item(key = "artist-line") { Hint(song.artist) }
            item(key = "play-next") { NavCell(label = "Play next", onClick = onPlayNext) }
            item(key = "add-queue") { NavCell(label = "Add to queue", onClick = onAddToQueue) }
            if (canLike) {
                item(key = "like") {
                    NavCell(label = if (liked) "Unlike" else "Like", onClick = onToggleLike)
                }
            }
            if (!song.artistId.isNullOrBlank()) {
                item(key = "artist") { NavCell(label = "Go to artist", onClick = onOpenArtist) }
            }
            if (!song.albumId.isNullOrBlank() && !song.albumName.isNullOrBlank()) {
                item(key = "album") { NavCell(label = "Go to album", onClick = onOpenAlbum) }
            }
        }
    }
}
