// JusPlayer's library, in BitChord's grouped-cell style (see ListScreens).
package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.data.model.artworkAt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.model.HomeShelf
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.components.BrowseCell
import moe.rukamori.archivetune.ui.wear.components.SongCell
import androidx.wear.compose.material3.Text
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.WearType
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

@Composable
fun WearBrowseScreen(
    viewModel: MainViewModel,
    onPlaySong: (List<Song>, Int) -> Unit,
    onOpenDetail: (String, String, String, String?, BrowseType) -> Unit,
    onOpenSearch: () -> Unit,
    onSongMenu: (Song) -> Unit = {},
) {
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.loadLibrary()
        viewModel.loadHistory()
    }
    val home by viewModel.home.collectAsStateWithLifecycle()
    val quickPicks by viewModel.quickPicks.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    // The phone home's hero: first shelf artwork becomes the big card, and
    // that shelf leaves the list below so it doesn't appear twice.
    val homeData = (home as? UiState.Success)?.data.orEmpty()
    val heroShelfIndex = homeData.indexOfFirst { shelf -> shelf.items.any { !it.thumbnailUrl.isNullOrBlank() } }
    val heroShelf = homeData.getOrNull(heroShelfIndex)
    val heroItem = heroShelf?.items?.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }
    val heroSongs = heroShelf?.items?.mapNotNull { it.song }.orEmpty()

    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header("Library") }
            if (heroItem != null) {
                item(key = "hero") {
                    val openHero = {
                        val heroSong = heroItem.song
                        if (heroSong != null) {
                            onPlaySong(heroSongs, heroSongs.indexOf(heroSong).coerceAtLeast(0))
                        } else {
                            onOpenDetail(
                                heroItem.browseId.orEmpty(),
                                heroItem.title,
                                heroItem.subtitle.orEmpty(),
                                heroItem.thumbnailUrl,
                                heroItem.type,
                            )
                        }
                    }
                    HeroCard(
                        title = heroItem.title,
                        subtitle = heroItem.subtitle ?: heroItem.song?.artist.orEmpty(),
                        thumbnailUrl = heroItem.thumbnailUrl.orEmpty(),
                        onCard = openHero,
                        onPlay = {
                            if (heroSongs.isNotEmpty()) {
                                val heroSong = heroItem.song
                                onPlaySong(heroSongs, heroSong?.let { heroSongs.indexOf(it).coerceAtLeast(0) } ?: 0)
                            } else {
                                openHero()
                            }
                        },
                    )
                }
            }
            item(key = "search") {
                Cell(onClick = onOpenSearch) {
                    Text(
                        text = "Search",
                        style = WearType.row,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "›",
                        style = WearType.row,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                }
            }
            if (!signedIn) {
                item(key = "signed-out") {
                    Hint("Not signed in on this watch — browsing and playback still work.")
                }
            }
            if (quickPicks.isNotEmpty()) {
                item(key = "quick-header") { Header("Quick picks") }
                itemsIndexed(quickPicks, key = { index, song -> "quick-$index-${song.videoId}" }) { index, song ->
                    SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(quickPicks, index) }
                }
            }
            when (val homeState = home) {
                is UiState.Loading -> item(key = "home-loading") { Hint(stringResource(R.string.loading)) }
                is UiState.Error -> item(key = "home-error") { Hint(homeState.message) }
                is UiState.Success -> {
                    shelfItems(
                        homeState.data.filterIndexed { index, _ -> index != heroShelfIndex },
                        onPlaySong,
                        onOpenDetail,
                    )
                }
            }
            when (val libraryState = library) {
                is UiState.Success -> {
                    val payload = libraryState.data
                    if (payload.likedSongs.isNotEmpty()) {
                        item(key = "liked-header") { Header("Liked songs") }
                        itemsIndexed(payload.likedSongs, key = { index, song -> "liked-$index-${song.videoId}" }) { index, song ->
                            SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(payload.likedSongs, index) }
                        }
                    }
                    shelfItems(payload.shelves, onPlaySong, onOpenDetail, onSongMenu = onSongMenu)
                }
                else -> Unit
            }
            val recent = (history as? UiState.Success)?.data.orEmpty()
            if (recent.isNotEmpty()) {
                item(key = "recent-header") { Header("Recently played") }
                itemsIndexed(recent, key = { index, song -> "recent-$index-${song.videoId}" }) { index, song ->
                    SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(recent, index) }
                }
            }
        }
    }
}

/**
 * The phone home's big card, watch-sized: artwork bleeds edge to edge, title
 * sits bottom-left over a scrim, circular play platter bottom-right.
 */
@Composable
private fun HeroCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String,
    onCard: () -> Unit,
    onPlay: () -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .height(168.dp)
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onCard),
    ) {
        AsyncImage(
            model = thumbnailUrl.artworkAt(480),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                        startY = constraints.maxHeight * 0.22f,
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 60.dp, bottom = 14.dp),
        ) {
            Text(
                text = title,
                style = WearType.header.copy(fontSize = WearType.header.fontSize * 0.94f),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = WearType.rowSub,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 14.dp)
                .size(46.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play),
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Home shelves and playlist shelves, flattened into the list. */
internal fun androidx.wear.compose.foundation.lazy.ScalingLazyListScope.shelfItems(
    shelves: List<HomeShelf>,
    onPlaySong: (List<Song>, Int) -> Unit,
    onOpenDetail: (String, String, String, String?, BrowseType) -> Unit,
    onSongMenu: (Song) -> Unit = {},
) {
    shelves.forEachIndexed { shelfIndex, shelf ->
        if (shelf.title.isNotBlank()) {
            item(key = "shelf-header-$shelfIndex-${shelf.title}") { Header(shelf.title) }
        }
        val songs = shelf.items.mapNotNull { it.song }
        items(shelf.items, key = { item -> "shelf-$shelfIndex-${item.videoId ?: item.browseId ?: item.title}" }) { item ->
            val song = item.song
            if (song != null) {
                SongCell(song, onMenu = { onSongMenu(song) }) { onPlaySong(songs, songs.indexOf(song).coerceAtLeast(0)) }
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
