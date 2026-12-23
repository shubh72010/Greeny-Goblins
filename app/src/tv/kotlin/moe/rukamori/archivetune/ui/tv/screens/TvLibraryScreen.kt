package moe.rukamori.archivetune.ui.tv.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalDatabase
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.constants.SongFilter
import moe.rukamori.archivetune.data.TvUsbMusic
import moe.rukamori.archivetune.data.UsbDrive
import moe.rukamori.archivetune.ui.tv.components.TvButton
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvEmptyState
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvSegmented
import moe.rukamori.archivetune.ui.tv.components.TvShelfTitle
import moe.rukamori.archivetune.ui.tv.components.TvSongRow
import moe.rukamori.archivetune.ui.tv.data.TvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.playTracks
import moe.rukamori.archivetune.ui.tv.data.toTvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.viewmodels.LibraryAlbumsViewModel
import moe.rukamori.archivetune.viewmodels.LibraryArtistsViewModel
import moe.rukamori.archivetune.viewmodels.LibraryPlaylistsViewModel
import moe.rukamori.archivetune.viewmodels.LibrarySongsViewModel
import moe.rukamori.archivetune.viewmodels.LocalSongsViewModel

private enum class TvLibrarySection(val label: String) {
    SONGS("Songs"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    LOCAL("Local & USB"),
}

@Composable
fun TvLibraryScreen(
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    songsVm: LibrarySongsViewModel = hiltViewModel(),
    playlistsVm: LibraryPlaylistsViewModel = hiltViewModel(),
    albumsVm: LibraryAlbumsViewModel = hiltViewModel(),
    artistsVm: LibraryArtistsViewModel = hiltViewModel(),
    localSongsVm: LocalSongsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current

    val songs by songsVm.allSongs.collectAsState()
    val playlists by playlistsVm.allPlaylists.collectAsState()
    val albums by albumsVm.allAlbums.collectAsState()
    val artists by artistsVm.allArtists.collectAsState()
    val localSongs by localSongsVm.songs.collectAsState()
    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var usbDrives by remember { mutableStateOf<List<UsbDrive>>(emptyList()) }
    var menuTrack by remember { mutableStateOf<TvTrack?>(null) }
    val scope = rememberCoroutineScope()

    val readPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            localSongsVm.scanDevice()
            scope.launch { usbDrives = TvUsbMusic.scanUsbDrives(context) }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == TvLibrarySection.LOCAL.ordinal) {
            if (ContextCompat.checkSelfPermission(context, readPerm) == PackageManager.PERMISSION_GRANTED) {
                usbDrives = TvUsbMusic.scanUsbDrives(context)
            }
        }
    }

    menuTrack?.let { target ->
        TvSongMenu(
            track = target,
            playerConnection = playerConnection,
            database = database,
            onNavigateToDetail = onNavigateToDetail,
            onDismiss = { menuTrack = null },
        )
    }

    val section = TvLibrarySection.entries[selectedTab]
    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    val songTracks = remember(songs) { songs.map { it.toTvTrack() } }
    val localTracks = remember(localSongs) { localSongs.map { it.toTvTrack() } }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "library-tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvSegmented(
                    options = TvLibrarySection.entries.map { it.label },
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
                TvButton(
                    text = if (section == TvLibrarySection.LOCAL) "Scan Device & USB" else "Sync",
                    icon = if (section == TvLibrarySection.LOCAL) Icons.Rounded.Usb else Icons.Rounded.Refresh,
                    onClick = {
                        when (section) {
                            TvLibrarySection.SONGS -> songsVm.refresh(SongFilter.LIKED)
                            TvLibrarySection.PLAYLISTS -> playlistsVm.sync()
                            TvLibrarySection.ALBUMS -> albumsVm.sync()
                            TvLibrarySection.ARTISTS -> artistsVm.sync()
                            TvLibrarySection.LOCAL -> {
                                if (ContextCompat.checkSelfPermission(context, readPerm) == PackageManager.PERMISSION_GRANTED) {
                                    localSongsVm.scanDevice()
                                    scope.launch { usbDrives = TvUsbMusic.scanUsbDrives(context) }
                                } else {
                                    permLauncher.launch(readPerm)
                                }
                            }
                        }
                    },
                )
            }
        }

        when (section) {
            TvLibrarySection.SONGS -> {
                if (songTracks.isEmpty()) {
                    item(key = "empty-songs") {
                        TvEmptyState(title = "No songs in library", message = "Like or save tracks to see them here.")
                    }
                } else {
                    itemsIndexed(songTracks, key = { idx, t -> "song:$idx:${t.id}" }) { index, track ->
                        TvSongRow(
                            song = track,
                            number = index + 1,
                            showArtwork = true,
                            isCurrent = currentMedia?.id == track.id,
                            isPlaying = isPlaying && currentMedia?.id == track.id,
                            modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                            onClick = {
                                playerConnection?.playTracks(songTracks, index, "Library Songs")
                                onNavigateToNowPlaying()
                            },
                            onLongClick = { menuTrack = track },
                        )
                    }
                }
            }

            TvLibrarySection.PLAYLISTS -> {
                val cards = playlists.map { it.toTvBrowseCard() }
                if (cards.isEmpty()) {
                    item(key = "empty-playlists") {
                        TvEmptyState(title = "No playlists yet", message = "Create playlists or sync your YouTube Music library.")
                    }
                } else {
                    gridBrowseCards(cards, columns = 5) { card ->
                        onNavigateToDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type)
                    }
                }
            }

            TvLibrarySection.ALBUMS -> {
                val cards = albums.map { it.toTvBrowseCard() }
                if (cards.isEmpty()) {
                    item(key = "empty-albums") {
                        TvEmptyState(title = "No albums saved", message = "Save albums to see them in your TV library.")
                    }
                } else {
                    gridBrowseCards(cards, columns = 5) { card ->
                        onNavigateToDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type)
                    }
                }
            }

            TvLibrarySection.ARTISTS -> {
                val cards = artists.map { it.toTvBrowseCard() }
                if (cards.isEmpty()) {
                    item(key = "empty-artists") {
                        TvEmptyState(title = "No subscribed artists", message = "Subscribe to artists to access them quickly on TV.")
                    }
                } else {
                    gridBrowseCards(cards, columns = 5, circle = true) { card ->
                        onNavigateToDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type)
                    }
                }
            }

            TvLibrarySection.LOCAL -> {
                val hasPerm = ContextCompat.checkSelfPermission(context, readPerm) == PackageManager.PERMISSION_GRANTED
                if (!hasPerm && localTracks.isEmpty() && usbDrives.isEmpty()) {
                    item(key = "perm-local") {
                        TvEmptyState(
                            title = "Storage permission required",
                            message = "Grant audio permission so JusPlayer can play local files and USB drives.",
                            action = {
                                TvButton(
                                    text = "Grant Permission",
                                    isPrimary = true,
                                    onClick = { permLauncher.launch(readPerm) },
                                )
                            },
                        )
                    }
                } else if (localTracks.isEmpty() && usbDrives.isEmpty()) {
                    item(key = "empty-local") {
                        TvEmptyState(
                            title = "No local audio found",
                            message = "Connect a USB drive or select folders in Android Settings -> Content.",
                        )
                    }
                } else {
                    if (localTracks.isNotEmpty()) {
                        item(key = "local-header") {
                            TvShelfTitle(title = "Device Audio", subtitle = "${localTracks.size} tracks")
                        }
                        itemsIndexed(localTracks, key = { idx, t -> "local:$idx:${t.id}" }) { index, track ->
                            TvSongRow(
                                song = track,
                                showArtwork = true,
                                isCurrent = currentMedia?.id == track.id,
                                isPlaying = isPlaying && currentMedia?.id == track.id,
                                modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                                onClick = {
                                    playerConnection?.playTracks(localTracks, index, "Device Audio")
                                    onNavigateToNowPlaying()
                                },
                                onLongClick = { menuTrack = track },
                            )
                        }
                    }
                    usbDrives.forEach { drive ->
                        item(key = "usb-${drive.path}") {
                            TvShelfTitle(title = drive.name, subtitle = "${drive.songs.size} tracks")
                        }
                        itemsIndexed(drive.songs, key = { idx, t -> "usb:${drive.path}:$idx:${t.id}" }) { index, track ->
                            TvSongRow(
                                song = track,
                                showArtwork = false,
                                number = index + 1,
                                isCurrent = currentMedia?.id == track.id,
                                isPlaying = isPlaying && currentMedia?.id == track.id,
                                modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                                onClick = {
                                    playerConnection?.playTracks(drive.songs, index, drive.name)
                                    onNavigateToNowPlaying()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.gridBrowseCards(
    cards: List<TvBrowseCard>,
    columns: Int,
    circle: Boolean = false,
    onClick: (TvBrowseCard) -> Unit,
) {
    val rows = cards.chunked(columns)
    items(rows, key = { row -> row.joinToString(",") { it.id } }) { rowCards ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TvDimensions.SafeMarginHorizontal),
            horizontalArrangement = Arrangement.spacedBy(TvDimensions.CardSpacing),
        ) {
            for (c in 0 until columns) {
                val card = rowCards.getOrNull(c)
                if (card != null) {
                    TvLockup(
                        title = card.title,
                        subtitle = card.subtitle,
                        artworkUrl = card.artworkUrl,
                        circle = circle || card.type == TvBrowseType.ARTIST,
                        onClick = { onClick(card) },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
