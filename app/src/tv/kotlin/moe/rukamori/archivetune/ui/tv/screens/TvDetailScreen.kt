package moe.rukamori.archivetune.ui.tv.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalDatabase
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.playback.queues.YouTubeAlbumRadio
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.ui.tv.components.ProvideTvComfortScrolling
import moe.rukamori.archivetune.ui.tv.components.TvActivityIndicator
import moe.rukamori.archivetune.ui.tv.components.TvArtwork
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvEmptyState
import moe.rukamori.archivetune.ui.tv.components.TvErrorState
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvShelf
import moe.rukamori.archivetune.ui.tv.components.TvSongRow
import moe.rukamori.archivetune.ui.tv.data.TvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.playTracks
import moe.rukamori.archivetune.ui.tv.data.shuffleTracks
import moe.rukamori.archivetune.ui.tv.data.toTvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.ui.tv.theme.TvType

@Composable
fun TvDetailScreen(
    browseId: String,
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    browseType: TvBrowseType,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (browseType == TvBrowseType.ARTIST) {
        TvArtistPage(
            browseId = browseId,
            title = title,
            thumbnailUrl = thumbnailUrl,
            onNavigateToDetail = onNavigateToDetail,
            onNavigateToNowPlaying = onNavigateToNowPlaying,
            modifier = modifier,
        )
        return
    }

    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()

    var displayTitle by remember(browseId) { mutableStateOf(title) }
    var displaySubtitle by remember(browseId) { mutableStateOf(subtitle) }
    var displayThumb by remember(browseId) { mutableStateOf(thumbnailUrl) }
    var tracks by remember(browseId) { mutableStateOf<List<TvTrack>>(emptyList()) }
    var relatedCards by remember(browseId) { mutableStateOf<List<TvBrowseCard>>(emptyList()) }
    var browseSections by remember(browseId) { mutableStateOf<List<Pair<String, List<YTItem>>>>(emptyList()) }
    var isLoading by remember(browseId) { mutableStateOf(true) }
    var errorMessage by remember(browseId) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var menuTrack by remember { mutableStateOf<TvTrack?>(null) }

    LaunchedEffect(browseId, browseType, reloadNonce) {
        isLoading = true
        errorMessage = null
        tracks = emptyList()
        relatedCards = emptyList()
        browseSections = emptyList()

        when (browseType) {
            TvBrowseType.ALBUM -> {
                val localAlbum = runCatching { database.albumWithSongs(browseId).first() }.getOrNull()
                if (localAlbum != null && localAlbum.songs.isNotEmpty()) {
                    displayTitle = localAlbum.album.title
                    displaySubtitle = localAlbum.artists.joinToString(", ") { it.name }
                    displayThumb = localAlbum.album.thumbnailUrl ?: displayThumb
                    tracks = localAlbum.songs.map { it.toTvTrack() }
                    isLoading = false
                }
                YouTube.album(browseId)
                    .onSuccess { page ->
                        displayTitle = page.album.title
                        displaySubtitle = page.album.artists?.joinToString(", ") { it.name }.orEmpty().ifBlank { displaySubtitle }
                        displayThumb = page.album.thumbnail
                        tracks = page.songs.map { it.toTvTrack() }
                        relatedCards = page.otherVersions.mapNotNull { it.toTvBrowseCard() }
                    }
                    .onFailure {
                        if (tracks.isEmpty()) errorMessage = it.message ?: "Failed to load album"
                    }
                isLoading = false
            }

            TvBrowseType.PLAYLIST -> {
                val localPlaylist = runCatching { database.playlist(browseId).first() }.getOrNull()
                val localSongs = runCatching { database.playlistSongs(browseId).first() }.getOrNull().orEmpty()
                if (localPlaylist != null && localSongs.isNotEmpty()) {
                    displayTitle = localPlaylist.playlist.name
                    displayThumb = localPlaylist.thumbnails.firstOrNull() ?: displayThumb
                    tracks = localSongs.map { it.song.toTvTrack() }
                    isLoading = false
                }
                val remoteId = localPlaylist?.playlist?.browseId ?: browseId
                YouTube.playlist(remoteId)
                    .onSuccess { page ->
                        displayTitle = page.playlist.title
                        displaySubtitle = page.playlist.author?.name ?: page.playlist.songCountText ?: displaySubtitle
                        displayThumb = page.playlist.thumbnail ?: displayThumb
                        if (page.songs.isNotEmpty()) {
                            tracks = page.songs.map { it.toTvTrack() }
                        }
                    }
                    .onFailure {
                        if (tracks.isEmpty()) errorMessage = it.message ?: "Failed to load playlist"
                    }
                isLoading = false
            }

            TvBrowseType.BROWSE -> {
                YouTube.browse(browseId, null)
                    .onSuccess { res ->
                        displayTitle = res.title ?: displayTitle
                        displayThumb = res.thumbnail ?: displayThumb
                        browseSections = res.items.map { (it.title ?: displayTitle) to it.items }
                    }
                    .onFailure { errorMessage = it.message ?: "Failed to load page" }
                isLoading = false
            }

            TvBrowseType.ARTIST -> Unit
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

    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    if (isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TvActivityIndicator()
        }
        return
    }

    if (errorMessage != null) {
        Box(modifier = modifier.fillMaxSize()) {
            TvErrorState(
                message = errorMessage ?: "Something went wrong",
                onRetry = { reloadNonce++ },
            )
        }
        return
    }

    if (browseType == TvBrowseType.BROWSE) {
        if (browseSections.isEmpty()) {
            Box(modifier = modifier.fillMaxSize()) {
                TvEmptyState(title = displayTitle, message = "Nothing available in this section yet.")
            }
            return
        }
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
            verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing),
        ) {
            browseSections.forEachIndexed { idx, (secTitle, secItems) ->
                val secTracks = secItems.filterIsInstance<SongItem>().map { it.toTvTrack() }
                if (secItems.isNotEmpty()) {
                    item(key = "browse-$idx-$secTitle") {
                        TvShelf(
                            title = secTitle,
                            items = secItems,
                            key = { "${it::class.simpleName}:${it.id}" },
                        ) { yt ->
                            when (yt) {
                                is SongItem -> {
                                    val t = yt.toTvTrack()
                                    val pos = secTracks.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
                                    TvLockup(
                                        title = t.title,
                                        subtitle = t.artist,
                                        artworkUrl = t.artworkUrl,
                                        onClick = {
                                            playerConnection?.playTracks(secTracks, pos, secTitle)
                                            onNavigateToNowPlaying()
                                        },
                                        onLongClick = { menuTrack = t },
                                    )
                                }
                                else -> yt.toTvBrowseCard()?.let { card ->
                                    TvLockup(
                                        title = card.title,
                                        subtitle = card.subtitle,
                                        artworkUrl = card.artworkUrl,
                                        circle = card.type == TvBrowseType.ARTIST,
                                        onClick = {
                                            onNavigateToDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    ProvideTvComfortScrolling(top = TvDimensions.ContentTop, bottom = 36.dp) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "detail-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvArtwork(
                        url = displayThumb,
                        px = 544,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .size(192.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(TvGlass.Placeholder),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = TvType.LargeTitle,
                            color = TvGlass.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (displaySubtitle.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = displaySubtitle,
                                style = TvType.Body,
                                color = TvGlass.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${tracks.size} tracks",
                            style = TvType.Caption,
                            color = TvGlass.TextTertiary,
                        )
                        Spacer(Modifier.height(18.dp))
                        TvActionRow(
                            canPlay = tracks.isNotEmpty() || browseType != TvBrowseType.BROWSE,
                            onPlay = {
                                if (tracks.isNotEmpty()) {
                                    playerConnection?.playTracks(tracks, 0, displayTitle)
                                } else if (browseType == TvBrowseType.ALBUM) {
                                    playerConnection?.playQueue(YouTubeAlbumRadio(browseId))
                                } else {
                                    playerConnection?.playQueue(YouTubeQueue.playlist(WatchEndpoint(playlistId = browseId)))
                                }
                                onNavigateToNowPlaying()
                            },
                            onShuffle = {
                                if (tracks.isNotEmpty()) {
                                    playerConnection?.shuffleTracks(tracks, displayTitle)
                                    onNavigateToNowPlaying()
                                }
                            },
                            onFocused = {
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                        )
                    }
                }
            }

            if (tracks.isEmpty()) {
                item(key = "detail-empty") {
                    TvEmptyState(title = "No tracks", message = "Nothing playable was returned for this item.")
                }
            } else {
                itemsIndexed(tracks, key = { idx, t -> "det:$idx:${t.id}" }) { index, track ->
                    TvSongRow(
                        song = track,
                        number = index + 1,
                        showArtwork = browseType == TvBrowseType.PLAYLIST,
                        isCurrent = currentMedia?.id == track.id,
                        isPlaying = isPlaying && currentMedia?.id == track.id,
                        modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                        onClick = {
                            playerConnection?.playTracks(tracks, index, displayTitle)
                            onNavigateToNowPlaying()
                        },
                        onLongClick = { menuTrack = track },
                    )
                }
            }

            if (relatedCards.isNotEmpty()) {
                item(key = "detail-related") {
                    Spacer(Modifier.height(12.dp))
                    TvShelf(
                        title = "Other Versions",
                        items = relatedCards,
                        key = { it.id },
                    ) { card ->
                        TvLockup(
                            title = card.title,
                            subtitle = card.subtitle,
                            artworkUrl = card.artworkUrl,
                            onClick = {
                                onNavigateToDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type)
                            },
                        )
                    }
                }
            }
        }
    }
}
