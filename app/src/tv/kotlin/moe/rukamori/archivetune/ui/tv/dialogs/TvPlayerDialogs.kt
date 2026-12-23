package moe.rukamori.archivetune.ui.tv.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Timer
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
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.tv.components.TvButton
import moe.rukamori.archivetune.ui.tv.components.TvDialog
import moe.rukamori.archivetune.ui.tv.components.TvListRow
import moe.rukamori.archivetune.ui.tv.components.TvTextField
import moe.rukamori.archivetune.ui.tv.components.tvInitialFocus
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.formatDurationMs
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.theme.TvGlass

@Composable
fun TvConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    TvDialog(title = title, message = message, onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TvButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            TvButton(
                text = confirmText,
                isPrimary = !destructive,
                destructive = destructive,
                onClick = onConfirm,
                modifier = Modifier
                    .weight(1f)
                    .tvInitialFocus(),
            )
        }
    }
}

@Composable
fun TvInputDialog(
    title: String,
    initialValue: String = "",
    placeholder: String = "",
    confirmText: String = "Save",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initialValue) }
    TvDialog(title = title, onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TvTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = placeholder,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TvButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                TvButton(
                    text = confirmText,
                    isPrimary = true,
                    enabled = text.isNotBlank(),
                    onClick = { onConfirm(text.trim()) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun TvQueueDialog(
    playerConnection: PlayerConnection?,
    onDismiss: () -> Unit,
) {
    val windows by (playerConnection?.queueWindows ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) })
        .collectAsState()
    val currentWindowIndex by (playerConnection?.currentWindowIndex ?: remember { kotlinx.coroutines.flow.MutableStateFlow(-1) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val queueTitle by (playerConnection?.queueTitle ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) })
        .collectAsState()

    val entries = remember(windows) {
        windows.mapNotNull { window ->
            val metadata = window.mediaItem.metadata ?: return@mapNotNull null
            window.firstPeriodIndex to metadata.toTvTrack()
        }
    }

    TvDialog(
        title = "Playing Next",
        message = queueTitle?.let { "$it • ${entries.size} tracks" } ?: "${entries.size} tracks in queue",
        onDismissRequest = onDismiss,
    ) {
        if (entries.isEmpty()) {
            TvButton(
                text = "Close",
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .tvInitialFocus(),
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(entries, key = { idx, pair -> "${pair.first}:${pair.second.id}:$idx" }) { idx, (mediaIndex, track) ->
                    val isCurrent = idx == currentWindowIndex
                    TvListRow(
                        title = track.title,
                        subtitle = track.artist,
                        leadingIcon = if (isCurrent && isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.QueueMusic,
                        destructive = isCurrent,
                        onClick = {
                            playerConnection?.player?.let { player ->
                                val handled = playerConnection.seekToIndexWithCrossfade(mediaIndex, 0L)
                                if (!handled) {
                                    player.seekToDefaultPosition(mediaIndex)
                                    player.prepare()
                                    player.playWhenReady = true
                                }
                            }
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun TvSleepTimerDialog(
    playerConnection: PlayerConnection?,
    onDismiss: () -> Unit,
) {
    val sleepTimer = playerConnection?.service?.sleepTimer
    val active = sleepTimer?.isActive == true
    val status = when {
        sleepTimer == null -> "Playback service not ready"
        sleepTimer.pauseWhenSongEnd -> "Active — ends after current song"
        sleepTimer.triggerTime > 0L -> {
            val remaining = (sleepTimer.triggerTime - System.currentTimeMillis()).coerceAtLeast(0L)
            "Active — ${formatDurationMs(remaining)} remaining"
        }
        else -> "Automatically pause playback"
    }

    val presets = listOf(10, 15, 30, 45, 60)

    TvDialog(
        title = "Sleep Timer",
        message = status,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEachIndexed { idx, minutes ->
                TvListRow(
                    title = "$minutes minutes",
                    leadingIcon = Icons.Rounded.Timer,
                    modifier = if (idx == 0) Modifier.tvInitialFocus() else Modifier,
                    onClick = {
                        sleepTimer?.start(minutes)
                        onDismiss()
                    },
                )
            }
            TvListRow(
                title = "End of current track",
                leadingIcon = Icons.Rounded.Timer,
                onClick = {
                    sleepTimer?.start(-1)
                    onDismiss()
                },
            )
            if (active) {
                Spacer(Modifier.height(4.dp))
                TvButton(
                    text = "Cancel Sleep Timer",
                    destructive = true,
                    onClick = {
                        sleepTimer?.clear()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun TvAddToPlaylistDialog(
    track: TvTrack,
    database: MusicDatabase,
    onDismiss: () -> Unit,
) {
    val playlists by remember(database) {
        database.playlistsByNameAsc()
    }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showCreate by remember { mutableStateOf(false) }

    if (showCreate) {
        TvInputDialog(
            title = "New Playlist",
            placeholder = "Playlist name",
            confirmText = "Create",
            onConfirm = { name ->
                scope.launch(Dispatchers.IO) {
                    val entity = PlaylistEntity(name = name, isEditable = true, isLocal = true)
                    database.query {
                        upsert(track.toMediaMetadata().toSongEntity())
                        insert(entity)
                    }
                    val created = database.getPlaylistById(entity.id)
                    if (created != null) {
                        database.query { addSongToPlaylist(created, listOf(track.id)) }
                    }
                    withContext(Dispatchers.Main) {
                        showCreate = false
                        onDismiss()
                    }
                }
            },
            onDismiss = { showCreate = false },
        )
        return
    }

    TvDialog(
        title = "Add to Playlist",
        message = track.title,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TvListRow(
                title = "New Playlist...",
                leadingIcon = Icons.Rounded.Add,
                modifier = Modifier.tvInitialFocus(),
                onClick = { showCreate = true },
            )
            if (playlists.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        TvListRow(
                            title = playlist.playlist.name,
                            subtitle = "${playlist.songCount} songs",
                            leadingIcon = Icons.Rounded.QueueMusic,
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    database.query {
                                        upsert(track.toMediaMetadata().toSongEntity())
                                        addSongToPlaylist(playlist, listOf(track.id))
                                    }
                                    withContext(Dispatchers.Main) { onDismiss() }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TvAccountOverviewDialog(
    accountName: String,
    accountEmail: String,
    isSignedIn: Boolean,
    onOpenQrSignIn: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    TvDialog(
        title = if (isSignedIn) accountName.ifBlank { "Signed In" } else "YouTube Music Account",
        message = if (isSignedIn) {
            accountEmail.ifBlank { "Using JusPlayer Android session & sync" }
        } else {
            "Sign in with QR code or manage your account in JusPlayer Android Settings."
        },
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TvListRow(
                title = if (isSignedIn) "Switch Account with QR Code" else "1-Tap QR Code Sign In",
                leadingIcon = Icons.Rounded.AccountCircle,
                modifier = Modifier.tvInitialFocus(),
                onClick = {
                    onDismiss()
                    onOpenQrSignIn()
                },
            )
            TvListRow(
                title = "Open Account Settings",
                leadingIcon = Icons.Rounded.Check,
                onClick = {
                    onDismiss()
                    onOpenAccountSettings()
                },
            )
            TvButton(
                text = "Close",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
