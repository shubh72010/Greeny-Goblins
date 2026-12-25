package moe.rukamori.archivetune.ui.tv.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.tv.components.TvDialog
import moe.rukamori.archivetune.ui.tv.components.TvListRow
import moe.rukamori.archivetune.ui.tv.components.tvInitialFocus
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.startRadio
import moe.rukamori.archivetune.ui.tv.theme.TvGlass

@Composable
fun TvSongMenu(
    track: TvTrack,
    playerConnection: PlayerConnection?,
    database: MusicDatabase,
    onNavigateToDetail: ((browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var showAddToPlaylist by remember { mutableStateOf(false) }
    val dbSong by remember(track.id, database) {
        database.song(track.id)
    }.collectAsState(initial = track.song)
    val isLiked = dbSong?.song?.liked == true
    val scope = rememberCoroutineScope()

    if (showAddToPlaylist) {
        TvAddToPlaylistDialog(
            track = track,
            database = database,
            onDismiss = {
                showAddToPlaylist = false
                onDismiss()
            },
        )
        return
    }

    TvDialog(
        title = track.title,
        message = track.artist,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TvListRow(
                title = "Play Next",
                leadingIcon = Icons.Rounded.PlaylistPlay,
                modifier = Modifier.tvInitialFocus(),
                onClick = {
                    playerConnection?.playNext(track.toMediaItem())
                    onDismiss()
                },
            )
            TvListRow(
                title = "Add to Queue",
                leadingIcon = Icons.Rounded.QueueMusic,
                onClick = {
                    playerConnection?.addToQueue(track.toMediaItem())
                    onDismiss()
                },
            )
            TvListRow(
                title = "Start Radio",
                leadingIcon = Icons.Rounded.Radio,
                onClick = {
                    playerConnection?.startRadio(track)
                    onDismiss()
                },
            )
            TvListRow(
                title = if (isLiked) "Remove from Liked Songs" else "Add to Liked Songs",
                leadingIcon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                destructive = isLiked,
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        val existing = database.getSongById(track.id)
                        if (existing != null) {
                            database.query { update(existing.song.toggleLike()) }
                        } else {
                            database.query { upsert(track.toMediaMetadata().toSongEntity().toggleLike()) }
                        }
                    }
                    onDismiss()
                },
            )
            TvListRow(
                title = "Add to Playlist...",
                leadingIcon = Icons.Rounded.PlaylistAdd,
                onClick = { showAddToPlaylist = true },
            )
            track.albumId?.let { albumId ->
                TvListRow(
                    title = "Go to Album",
                    subtitle = track.albumTitle,
                    leadingIcon = Icons.Rounded.Album,
                    onClick = {
                        onDismiss()
                        onNavigateToDetail?.invoke(
                            albumId,
                            track.albumTitle ?: "Album",
                            track.artist,
                            track.artworkUrl,
                            TvBrowseType.ALBUM,
                        )
                    },
                )
            }
            track.artistId?.let { artistId ->
                TvListRow(
                    title = "Go to Artist",
                    subtitle = track.artist,
                    leadingIcon = Icons.Rounded.Person,
                    onClick = {
                        onDismiss()
                        onNavigateToDetail?.invoke(
                            artistId,
                            track.artist,
                            "",
                            track.artworkUrl,
                            TvBrowseType.ARTIST,
                        )
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
