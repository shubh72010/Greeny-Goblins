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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.rukamori.archivetune.LocalDatabase
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.db.entities.Album
import moe.rukamori.archivetune.db.entities.Artist
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.home.HomeAction
import moe.rukamori.archivetune.home.HomeScreenState
import moe.rukamori.archivetune.home.HomeUiState
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.ui.tv.components.ProvideTvFeedScrolling
import moe.rukamori.archivetune.ui.tv.components.TvActivityIndicator
import moe.rukamori.archivetune.ui.tv.components.TvButton
import moe.rukamori.archivetune.ui.tv.components.TvCard
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvEmptyState
import moe.rukamori.archivetune.ui.tv.components.TvErrorState
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvShelf
import moe.rukamori.archivetune.ui.tv.components.TvShelfPlaceholder
import moe.rukamori.archivetune.ui.tv.components.TvTabPill
import moe.rukamori.archivetune.ui.tv.data.TvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.playTracks
import moe.rukamori.archivetune.ui.tv.data.toTvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.viewmodels.HomeViewModel

@Composable
fun TvHomeScreen(
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val screenState by viewModel.screenState.collectAsStateWithLifecycle()
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()

    var menuTrack by remember { mutableStateOf<TvTrack?>(null) }

    menuTrack?.let { target ->
        TvSongMenu(
            track = target,
            playerConnection = playerConnection,
            database = database,
            onNavigateToDetail = onNavigateToDetail,
            onDismiss = { menuTrack = null },
        )
    }

    when (val state = screenState) {
        HomeScreenState.Loading -> HomeSkeleton(modifier)

        is HomeScreenState.Error -> Box(modifier = modifier.fillMaxSize()) {
            TvErrorState(
                message = stringResource(state.messageResId),
                onRetry = { viewModel.onAction(HomeAction.Refresh) },
            )
        }

        HomeScreenState.Empty -> Box(modifier = modifier.fillMaxSize()) {
            TvEmptyState(
                title = "Nothing on Home yet",
                message = "Play music or refresh to populate your personalized TV shelves.",
                action = {
                    TvButton(
                        text = "Refresh",
                        isPrimary = true,
                        icon = Icons.Rounded.Refresh,
                        onClick = { viewModel.onAction(HomeAction.Refresh) },
                    )
                },
            )
        }

        is HomeScreenState.Success -> {
            HomeSuccessContent(
                uiState = state.uiState,
                currentTrackId = currentMedia?.id,
                isPlaying = isPlaying,
                onAction = viewModel::onAction,
                onPlayTracks = { tracks, index, title ->
                    playerConnection?.playTracks(tracks, index, title)
                    onNavigateToNowPlaying()
                },
                onOpenDetail = onNavigateToDetail,
                onOpenTrackMenu = { menuTrack = it },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun HomeSuccessContent(
    uiState: HomeUiState,
    currentTrackId: String?,
    isPlaying: Boolean,
    onAction: (HomeAction) -> Unit,
    onPlayTracks: (List<TvTrack>, Int, String?) -> Unit,
    onOpenDetail: (String, String, String, String?, TvBrowseType) -> Unit,
    onOpenTrackMenu: (TvTrack) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    val continuation = uiState.homePage?.continuation
    val nearEnd by remember(listState) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 2
        }
    }
    LaunchedEffect(nearEnd, continuation) {
        if (nearEnd && continuation != null && !uiState.isLoadingMore) {
            onAction(HomeAction.LoadMore(continuation))
        }
    }

    ProvideTvFeedScrolling(anchor = TvDimensions.ContentTop + 34.dp) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
            verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing),
        ) {
            val chips = uiState.homePage?.chips.orEmpty()
            if (uiState.showCategoryChips && chips.isNotEmpty()) {
                item(key = "home-chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TvDimensions.SafeMarginHorizontal),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(chips, key = { it.title }) { chip ->
                            val selected = uiState.selectedChip?.title == chip.title
                            TvTabPill(
                                label = chip.title,
                                selected = selected,
                                onClick = {
                                    onAction(HomeAction.SelectChip(if (selected) null else chip))
                                },
                            )
                        }
                    }
                }
            }

            if (uiState.showQuickPicks && uiState.quickPicks.isNotEmpty()) {
                val quickTracks = uiState.quickPicks.map { it.toTvTrack() }
                songShelf(
                    key = "quick-picks",
                    title = "Quick Picks",
                    tracks = quickTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onPlay = { index -> onPlayTracks(quickTracks, index, "Quick Picks") },
                    onLongPress = onOpenTrackMenu,
                )
            }

            if (uiState.showSpeedDial && uiState.speedDialItems.isNotEmpty()) {
                localItemShelf(
                    key = "speed-dial",
                    title = "Speed Dial",
                    items = uiState.speedDialItems,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onPlayTrack = { track -> onPlayTracks(listOf(track), 0, "Speed Dial") },
                    onOpenDetail = onOpenDetail,
                    onLongPressTrack = onOpenTrackMenu,
                )
            }

            if (uiState.showKeepListening && uiState.keepListening.isNotEmpty()) {
                localItemShelf(
                    key = "keep-listening",
                    title = "Keep Listening",
                    items = uiState.keepListening,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onPlayTrack = { track -> onPlayTracks(listOf(track), 0, "Keep Listening") },
                    onOpenDetail = onOpenDetail,
                    onLongPressTrack = onOpenTrackMenu,
                )
            }

            if (uiState.showAccountPlaylists && uiState.accountPlaylists.isNotEmpty()) {
                ytItemsShelf(
                    key = "account-playlists",
                    title = if (uiState.accountName.isNotBlank()) "${uiState.accountName}'s Playlists" else "Your Playlists",
                    items = uiState.accountPlaylists,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onPlayTracks = { tracks, idx -> onPlayTracks(tracks, idx, null) },
                    onOpenDetail = onOpenDetail,
                    onLongPressTrack = onOpenTrackMenu,
                )
            }

            if (uiState.showForgottenFavorites && uiState.forgottenFavorites.isNotEmpty()) {
                val forgottenTracks = uiState.forgottenFavorites.map { it.toTvTrack() }
                songShelf(
                    key = "forgotten-favorites",
                    title = "Forgotten Favorites",
                    tracks = forgottenTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onPlay = { index -> onPlayTracks(forgottenTracks, index, "Forgotten Favorites") },
                    onLongPress = onOpenTrackMenu,
                )
            }

            if (uiState.showSimilar) {
                uiState.similarRecommendations.forEachIndexed { idx, rec ->
                    if (rec.items.isNotEmpty()) {
                        ytItemsShelf(
                            key = "similar-$idx-${rec.title.id}",
                            title = "Similar to ${rec.title.title}",
                            items = rec.items,
                            currentTrackId = currentTrackId,
                            isPlaying = isPlaying,
                            onPlayTracks = { tracks, trackIdx -> onPlayTracks(tracks, trackIdx, rec.title.title) },
                            onOpenDetail = onOpenDetail,
                            onLongPressTrack = onOpenTrackMenu,
                        )
                    }
                }
            }

            if (uiState.showRemoteSections) {
                uiState.homePage?.sections.orEmpty().forEachIndexed { idx, section ->
                    if (section.items.isNotEmpty()) {
                        ytItemsShelf(
                            key = "remote-$idx-${section.title}",
                            title = section.title,
                            subtitle = section.label,
                            items = section.items,
                            currentTrackId = currentTrackId,
                            isPlaying = isPlaying,
                            onPlayTracks = { tracks, trackIdx -> onPlayTracks(tracks, trackIdx, section.title) },
                            onOpenDetail = onOpenDetail,
                            onLongPressTrack = onOpenTrackMenu,
                        )
                    }
                }
            }

            if (uiState.isLoadingMore) {
                item(key = "home-loading-more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TvActivityIndicator()
                    }
                }
            }
        }
    }
}

private fun LazyListScope.songShelf(
    key: String,
    title: String,
    tracks: List<TvTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlay: (Int) -> Unit,
    onLongPress: (TvTrack) -> Unit,
) {
    item(key = key) {
        TvShelf(
            title = title,
            items = tracks.mapIndexed { idx, t -> idx to t },
            key = { "${it.first}:${it.second.id}" },
        ) { (index, track) ->
            TvCard(
                title = track.title,
                subtitle = track.artist,
                artworkUrl = track.artworkUrl,
                cardWidth = TvDimensions.CardLarge,
                isPlaying = isPlaying && currentTrackId == track.id,
                onClick = { onPlay(index) },
                onLongClick = { onLongPress(track) },
            )
        }
    }
}

private fun LazyListScope.localItemShelf(
    key: String,
    title: String,
    items: List<moe.rukamori.archivetune.db.entities.LocalItem>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayTrack: (TvTrack) -> Unit,
    onOpenDetail: (String, String, String, String?, TvBrowseType) -> Unit,
    onLongPressTrack: (TvTrack) -> Unit,
) {
    item(key = key) {
        TvShelf(
            title = title,
            items = items,
            key = { "${it::class.simpleName}:${it.id}" },
        ) { item ->
            when (item) {
                is Song -> {
                    val track = item.toTvTrack()
                    TvLockup(
                        title = track.title,
                        subtitle = track.artist,
                        artworkUrl = track.artworkUrl,
                        onClick = { onPlayTrack(track) },
                        onLongClick = { onLongPressTrack(track) },
                    )
                }

                is Album -> {
                    val card = item.toTvBrowseCard()
                    TvLockup(
                        title = card.title,
                        subtitle = card.subtitle,
                        artworkUrl = card.artworkUrl,
                        onClick = { onOpenDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, TvBrowseType.ALBUM) },
                    )
                }

                is Artist -> {
                    val card = item.toTvBrowseCard()
                    TvLockup(
                        title = card.title,
                        subtitle = card.subtitle,
                        artworkUrl = card.artworkUrl,
                        circle = true,
                        onClick = { onOpenDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, TvBrowseType.ARTIST) },
                    )
                }

                is Playlist -> {
                    val card = item.toTvBrowseCard()
                    TvLockup(
                        title = card.title,
                        subtitle = card.subtitle,
                        artworkUrl = card.artworkUrl,
                        onClick = { onOpenDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, TvBrowseType.PLAYLIST) },
                    )
                }
            }
        }
    }
}

private fun LazyListScope.ytItemsShelf(
    key: String,
    title: String,
    items: List<YTItem>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
    onOpenDetail: (String, String, String, String?, TvBrowseType) -> Unit,
    onLongPressTrack: (TvTrack) -> Unit,
    subtitle: String? = null,
) {
    val sectionTracks = items.filterIsInstance<SongItem>().map { it.toTvTrack() }
    item(key = key) {
        TvShelf(
            title = title,
            subtitle = subtitle,
            items = items,
            key = { "${it::class.simpleName}:${it.id}" },
        ) { item ->
            when (item) {
                is SongItem -> {
                    val track = item.toTvTrack()
                    val idx = sectionTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                    TvLockup(
                        title = track.title,
                        subtitle = track.artist,
                        artworkUrl = track.artworkUrl,
                        onClick = { onPlayTracks(sectionTracks, idx) },
                        onLongClick = { onLongPressTrack(track) },
                    )
                }

                is ArtistItem -> {
                    TvLockup(
                        title = item.title,
                        subtitle = item.subscriberCountText ?: "Artist",
                        artworkUrl = item.thumbnail,
                        circle = true,
                        onClick = { onOpenDetail(item.id, item.title, item.subscriberCountText.orEmpty(), item.thumbnail, TvBrowseType.ARTIST) },
                    )
                }

                else -> {
                    val card: TvBrowseCard? = item.toTvBrowseCard()
                    if (card != null) {
                        TvLockup(
                            title = card.title,
                            subtitle = card.subtitle,
                            artworkUrl = card.artworkUrl,
                            onClick = { onOpenDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = TvDimensions.ContentTop),
        verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing),
    ) {
        TvShelfPlaceholder(width = TvDimensions.CardLarge)
        TvShelfPlaceholder(width = TvDimensions.CardSmall)
        TvShelfPlaceholder(width = TvDimensions.CardSmall)
    }
}
