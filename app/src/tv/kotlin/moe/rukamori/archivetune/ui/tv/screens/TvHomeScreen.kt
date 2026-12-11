package moe.rukamori.archivetune.ui.tv.screens
import moe.rukamori.archivetune.data.model.*
import moe.rukamori.archivetune.data.*
import moe.rukamori.archivetune.data.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.rukamori.archivetune.playback.TvPlayerBridge
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.model.HomeShelf
import moe.rukamori.archivetune.data.model.ShelfItem
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.tv.components.TvActivityIndicator
import moe.rukamori.archivetune.ui.tv.components.TvCard
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvEmptyState
import moe.rukamori.archivetune.ui.tv.components.TvErrorState
import moe.rukamori.archivetune.ui.tv.components.ProvideTvFeedScrolling
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvShelf
import moe.rukamori.archivetune.ui.tv.components.TvShelfPlaceholder
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.components.TvArtwork
import moe.rukamori.archivetune.ui.tv.components.TvRow
import moe.rukamori.archivetune.ui.tv.components.tvClick
import moe.rukamori.archivetune.ui.tv.components.tvLift
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.ui.tv.theme.TvType
import kotlinx.coroutines.launch

@Composable
fun TvHomeScreen(
    viewModel: MainViewModel,
    mediaController: TvPlayerBridge?,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val homeState by viewModel.home.collectAsState()
    val quickPicks by viewModel.quickPicks.collectAsState()
    val loadingMore by viewModel.homeLoadingMore.collectAsState()
    val scope = rememberCoroutineScope()
    var menuSong by remember { mutableStateOf<Song?>(null) }

    when (val state = homeState) {
        is UiState.Loading -> TvShelvesLoading(modifier)
        is UiState.Error -> TvErrorState(
            message = state.message,
            onRetry = { viewModel.refresh(MainViewModel.Feed.HOME) },
            modifier = modifier,
        )
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                TvEmptyState(
                    title = "Nothing Here Yet",
                    message = "Sign in from Settings, or check your connection, to see your recommendations.",
                    modifier = modifier,
                )
            } else {
                TvShelfFeed(
                    shelves = state.data,
                    loadingMore = loadingMore,
                    onNearEnd = { viewModel.loadMoreHome() },
                    onPlaySong = { song ->
                        scope.launch { mediaController?.playSongs(listOf(song), 0) }
                        onNavigateToNowPlaying()
                    },
                    onSongMenu = { menuSong = it },
                    onNavigateToDetail = onNavigateToDetail,
                    picksFirst = false,
                    header = {
                        TvHomeHeader(
                            shelves = state.data,
                            quickPicks = quickPicks,
                            onPlayQueue = { songs, index ->
                                scope.launch { mediaController?.playSongs(songs, index) }
                                onNavigateToNowPlaying()
                            },
                            onOpenItem = { item ->
                                openShelfItem(
                                    item,
                                    { song ->
                                        scope.launch { mediaController?.playSongs(listOf(song), 0) }
                                        onNavigateToNowPlaying()
                                    },
                                    onNavigateToDetail,
                                )
                            },
                            onSongMenu = { menuSong = it },
                        )
                    },
                    modifier = modifier,
                )
            }
        }
    }

    menuSong?.let { song ->
        TvSongMenu(
            song = song,
            viewModel = viewModel,
            mediaController = mediaController,
            onNavigateToDetail = onNavigateToDetail,
            onDismiss = { menuSong = null },
        )
    }
}

/** Placeholder shelves while a feed loads. */
@Composable
internal fun TvShelvesLoading(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = TvDimensions.ContentTop + 6.dp),
        verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing),
    ) {
        TvShelfPlaceholder(width = 160.dp, count = 5)
        TvShelfPlaceholder()
    }
}

/**
 * A vertical run of shelves under the tab bar — Home, an Explore category, an
 * artist's releases. With [picksFirst] the first shelf gets the large Top Picks
 * cards; every other shelf is lockups.
 */
@Composable
internal fun TvShelfFeed(
    shelves: List<HomeShelf>,
    onPlaySong: (Song) -> Unit,
    onSongMenu: (Song) -> Unit,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
    modifier: Modifier = Modifier,
    picksFirst: Boolean = false,
    loadingMore: Boolean = false,
    onNearEnd: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    if (onNearEnd != null) {
        val nearEnd by remember(listState) {
            derivedStateOf {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= listState.layoutInfo.totalItemsCount - 3
            }
        }
        LaunchedEffect(nearEnd, shelves.size) { if (nearEnd) onNearEnd() }
    }

    // The first shelf's cards rest just under its title: ContentTop, the title's
    // line, then the row's own top padding. Every focused shelf stops there.
    ProvideTvFeedScrolling(anchor = TvDimensions.ContentTop + 19.dp + 11.dp) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
        verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing - 11.dp),
    ) {
        if (header != null) {
            item(key = "header", contentType = "header") { header() }
        }
        itemsIndexed(
            items = shelves,
            key = { index, shelf -> "${shelf.title}#$index" },
            contentType = { index, shelf ->
                when {
                    picksFirst && index == 0 -> "picks"
                    shelf.isArtistShelf() -> "artists"
                    else -> "lockups"
                }
            },
        ) { index, shelf ->
            val onItem: (ShelfItem) -> Unit = { item ->
                openShelfItem(item, onPlaySong, onNavigateToDetail)
            }
            val onItemMenu: (ShelfItem) -> (() -> Unit)? = { item ->
                item.toSong()?.let { song -> { onSongMenu(song) } }
            }
            when {
                picksFirst && index == 0 -> TvShelf(
                    title = shelf.title,
                    subtitle = shelf.subtitle.takeIf { it.isNotBlank() },
                    items = shelf.items,
                    key = { it.itemKey() },
                ) { item ->
                    TvCard(
                        title = item.title,
                        subtitle = item.subtitle,
                        artworkUrl = item.thumbnailUrl,
                        cardWidth = 163.dp,
                        onClick = { onItem(item) },
                        onLongClick = onItemMenu(item),
                    )
                }
                shelf.isArtistShelf() -> TvShelf(
                    title = shelf.title,
                    subtitle = shelf.subtitle.takeIf { it.isNotBlank() },
                    items = shelf.items,
                    key = { it.itemKey() },
                ) { item ->
                    TvLockup(
                        title = item.title,
                        subtitle = null,
                        artworkUrl = item.thumbnailUrl,
                        circle = true,
                        width = 120.dp,
                        onClick = { onItem(item) },
                    )
                }
                else -> TvShelf(
                    title = shelf.title,
                    subtitle = shelf.subtitle.takeIf { it.isNotBlank() },
                    items = shelf.items,
                    key = { it.itemKey() },
                ) { item ->
                    TvLockup(
                        title = item.title,
                        subtitle = item.subtitle,
                        artworkUrl = item.thumbnailUrl,
                        width = 131.dp,
                        onClick = { onItem(item) },
                        onLongClick = onItemMenu(item),
                    )
                }
            }
        }
        if (loadingMore) {
            item(key = "more", contentType = "more") {
                Box(modifier = Modifier.fillMaxWidth().padding(19.dp), contentAlignment = Alignment.Center) {
                    TvActivityIndicator()
                }
            }
        }
    }
    }
}

private fun ShelfItem.itemKey(): String = videoId ?: browseId ?: title

private fun HomeShelf.isArtistShelf(): Boolean =
    items.isNotEmpty() && items.count { it.browseId?.startsWith("UC") == true } * 2 > items.size

internal fun ShelfItem.toSong(): Song? = videoId?.let {
    Song(videoId = it, title = title, artist = subtitle, thumbnailUrl = thumbnailUrl)
}

internal fun browseTypeOf(browseId: String): BrowseType = when {
    browseId.startsWith("UC") || browseId.startsWith("FEmusic_artist") -> BrowseType.ARTIST
    browseId.startsWith("MPRE") || browseId.startsWith("FEmusic_album") -> BrowseType.ALBUM
    browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") || browseId == "LM" -> BrowseType.PLAYLIST
    else -> BrowseType.OTHER
}

internal fun openShelfItem(
    item: ShelfItem,
    onPlaySong: (Song) -> Unit,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
) {
    val song = item.toSong()
    val browseId = item.browseId
    when {
        song != null -> onPlaySong(song)
        browseId != null -> onNavigateToDetail(browseId, item.title, item.subtitle, item.thumbnailUrl, browseTypeOf(browseId))
    }
}

/**
 * Home header in the reference TV layout: a full-width hero banner for the
 * featured song, then the Quick picks pill row. Shelves follow below.
 */
@Composable
private fun TvHomeHeader(
    shelves: List<HomeShelf>,
    quickPicks: List<Song>,
    onPlayQueue: (List<Song>, Int) -> Unit,
    onOpenItem: (ShelfItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val heroItem = remember(shelves, quickPicks) {
        quickPicks.firstOrNull()?.let { song ->
            ShelfItem(
                title = song.title,
                subtitle = "Song • ${song.artist}",
                thumbnailUrl = song.thumbnailUrl,
                videoId = song.videoId,
                song = song,
            )
        } ?: shelves.firstNotNullOfOrNull { shelf ->
            shelf.items.firstOrNull { it.song != null || it.videoId != null }
        } ?: shelves.firstNotNullOfOrNull { shelf -> shelf.items.firstOrNull() }
    }
    val heroSong = heroItem?.song ?: heroItem?.toSong()

    Column(modifier = Modifier.fillMaxWidth()) {
        if (heroItem != null) {
            val interaction = remember { MutableInteractionSource() }
            val shape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .padding(horizontal = TvDimensions.SafeMarginHorizontal)
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(shape)
                    .tvLift(interaction, shape, focusedScale = 1.015f, elevation = 10.dp)
                    .tvClick(
                        interaction,
                        onLongClick = heroSong?.let { song -> { onSongMenu(song) } },
                    ) { onOpenItem(heroItem) },
            ) {
                TvArtwork(
                    url = heroItem.thumbnailUrl,
                    px = 1080,
                    shape = RectangleShape,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(170.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 26.dp, end = 110.dp, bottom = 22.dp),
                ) {
                    Text(
                        text = heroItem.title,
                        style = TvType.LargeTitle.copy(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.W800),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (heroSong != null) "Song • ${heroSong.artist}" else heroItem.subtitle,
                        style = TvType.Callout,
                        color = TvGlass.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 22.dp, bottom = 22.dp)
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF5B7BA5).copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }

        if (quickPicks.isNotEmpty()) {
            if (heroItem != null) Spacer(modifier = Modifier.height(26.dp))
            val playAllInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Quick picks", style = TvType.Title, color = TvGlass.TextPrimary)
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Play all",
                    style = TvType.Callout.copy(fontWeight = FontWeight.W600),
                    color = TvGlass.TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .tvClick(playAllInteraction) { onPlayQueue(quickPicks, 0) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            TvQuickPicksRow(
                songs = quickPicks,
                onPlay = onPlayQueue,
                onSongMenu = onSongMenu,
            )
        }
    }
}

@Composable
private fun TvQuickPicksRow(
    songs: List<Song>,
    onPlay: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val overrides by LikeState.overrides.collectAsState()
    TvRow(
        items = songs,
        key = { it.videoId },
        leading = TvDimensions.SafeMarginHorizontal,
        trailing = TvDimensions.SafeMarginHorizontal,
        spacing = 14.dp,
        top = 2.dp,
        bottom = 2.dp,
    ) { index, song ->
        val interaction = remember { MutableInteractionSource() }
        val liked = overrides[song.videoId] == LikeStatus.LIKE
        Row(
            modifier = Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(TvGlass.Fill)
                .tvLift(interaction, RoundedCornerShape(999.dp), focusedScale = 1.03f, elevation = 8.dp)
                .tvClick(interaction, onLongClick = { onSongMenu(song) }) { onPlay(songs, index) }
                .padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvArtwork(
                url = song.thumbnailUrl,
                px = 160,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(52.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = song.title,
                    style = TvType.Body.copy(fontWeight = FontWeight.W600),
                    color = TvGlass.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Song • ${song.artist}",
                    style = TvType.Caption,
                    color = TvGlass.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) "Liked" else "Like",
                tint = if (liked) Color(0xFFFA2D48) else TvGlass.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More",
                tint = TvGlass.TextSecondary,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .size(20.dp),
            )
        }
    }
}
