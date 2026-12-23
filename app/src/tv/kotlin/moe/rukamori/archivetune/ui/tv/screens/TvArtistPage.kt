package moe.rukamori.archivetune.ui.tv.screens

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalDatabase
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.pages.ArtistPage
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.ui.tv.components.ProvideTvComfortScrolling
import moe.rukamori.archivetune.ui.tv.components.TvActivityIndicator
import moe.rukamori.archivetune.ui.tv.components.TvArtwork
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvErrorState
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvShelf
import moe.rukamori.archivetune.ui.tv.components.TvShelfTitle
import moe.rukamori.archivetune.ui.tv.components.TvSongRow
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.playTracks
import moe.rukamori.archivetune.ui.tv.data.toTvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.ui.tv.theme.TvType
import java.time.LocalDateTime

@Composable
fun TvArtistPage(
    browseId: String,
    title: String,
    thumbnailUrl: String?,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()

    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val dbArtist by remember(browseId, database) {
        database.artist(browseId)
    }.collectAsState(initial = null)

    var artistPage by remember(browseId) { mutableStateOf<ArtistPage?>(null) }
    var isLoading by remember(browseId) { mutableStateOf(true) }
    var errorMessage by remember(browseId) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var menuTrack by remember { mutableStateOf<TvTrack?>(null) }

    LaunchedEffect(browseId, reloadNonce) {
        isLoading = true
        errorMessage = null
        YouTube.artist(browseId)
            .onSuccess { page -> artistPage = page }
            .onFailure { errorMessage = it.message ?: "Failed to load artist" }
        isLoading = false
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

    if (isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TvActivityIndicator()
        }
        return
    }

    if (errorMessage != null && artistPage == null) {
        Box(modifier = modifier.fillMaxSize()) {
            TvErrorState(message = errorMessage ?: "Failed to load artist", onRetry = { reloadNonce++ })
        }
        return
    }

    val page = artistPage ?: return
    val isSubscribed = dbArtist?.artist?.bookmarkedAt != null
    val allTopSongs = remember(page) {
        page.sections.flatMap { it.items }.filterIsInstance<SongItem>().map { it.toTvTrack() }
    }
    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    ProvideTvComfortScrolling(top = TvDimensions.ContentTop, bottom = 36.dp) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "artist-hero") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvArtwork(
                        url = page.artist.thumbnail ?: thumbnailUrl,
                        px = 544,
                        shape = CircleShape,
                        modifier = Modifier.size(164.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = page.artist.title.ifBlank { title },
                            style = TvType.LargeTitle,
                            color = TvGlass.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subline = listOfNotNull(
                            page.artist.monthlyListenerCountText,
                            page.artist.subscriberCountText,
                        ).joinToString(" • ")
                        if (subline.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = subline,
                                style = TvType.Callout,
                                color = TvGlass.TextSecondary,
                            )
                        }
                        if (!page.description.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = page.description.orEmpty(),
                                style = TvType.Caption,
                                color = TvGlass.TextTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        val playEndpoint = page.artist.playEndpoint ?: page.artist.radioEndpoint
                        val shuffleEndpoint = page.artist.shuffleEndpoint
                        TvActionRow(
                            canPlay = playEndpoint != null || allTopSongs.isNotEmpty(),
                            onPlay = {
                                if (playEndpoint != null) {
                                    playerConnection?.playQueue(YouTubeQueue(playEndpoint))
                                } else if (allTopSongs.isNotEmpty()) {
                                    playerConnection?.playTracks(allTopSongs, 0, page.artist.title)
                                }
                                onNavigateToNowPlaying()
                            },
                            onShuffle = {
                                if (shuffleEndpoint != null) {
                                    playerConnection?.playQueue(YouTubeQueue(shuffleEndpoint))
                                } else if (allTopSongs.isNotEmpty()) {
                                    playerConnection?.playTracks(allTopSongs.shuffled(), 0, page.artist.title)
                                }
                                onNavigateToNowPlaying()
                            },
                            subscribed = isSubscribed,
                            onToggleSubscription = {
                                scope.launch(Dispatchers.IO) {
                                    val channelId = page.artist.channelId
                                    val existing = dbArtist?.artist
                                    if (existing != null) {
                                        database.query { update(existing.toggleLike()) }
                                    } else {
                                        database.query {
                                            upsert(
                                                ArtistEntity(
                                                    id = browseId,
                                                    name = page.artist.title,
                                                    thumbnailUrl = page.artist.thumbnail,
                                                    channelId = channelId,
                                                    bookmarkedAt = LocalDateTime.now(),
                                                ),
                                            )
                                        }
                                        if (!channelId.isNullOrBlank()) {
                                            runCatching { YouTube.subscribeChannel(channelId, true) }
                                        }
                                    }
                                }
                            },
                            onFocused = { scope.launch { listState.animateScrollToItem(0) } },
                        )
                    }
                }
            }

            page.sections.forEachIndexed { sIdx, section ->
                val songs = section.items.filterIsInstance<SongItem>().map { it.toTvTrack() }
                val others = section.items.filter { it !is SongItem }
                if (songs.isNotEmpty() && others.isEmpty()) {
                    item(key = "artist-sec-title-$sIdx") {
                        TvShelfTitle(title = section.title)
                    }
                    itemsIndexed(songs.take(8), key = { idx, t -> "asong:$sIdx:$idx:${t.id}" }) { idx, track ->
                        TvSongRow(
                            song = track,
                            showArtwork = true,
                            isCurrent = currentMedia?.id == track.id,
                            isPlaying = isPlaying && currentMedia?.id == track.id,
                            modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                            onClick = {
                                playerConnection?.playTracks(songs, idx, page.artist.title)
                                onNavigateToNowPlaying()
                            },
                            onLongClick = { menuTrack = track },
                        )
                    }
                } else if (section.items.isNotEmpty()) {
                    item(key = "artist-sec-shelf-$sIdx") {
                        TvShelf(
                            title = section.title,
                            items = section.items,
                            key = { "${it::class.simpleName}:${it.id}" },
                        ) { yt ->
                            when (yt) {
                                is SongItem -> {
                                    val t = yt.toTvTrack()
                                    val pos = songs.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
                                    TvLockup(
                                        title = t.title,
                                        subtitle = t.artist,
                                        artworkUrl = t.artworkUrl,
                                        onClick = {
                                            playerConnection?.playTracks(songs, pos, page.artist.title)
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
    }
}
