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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalDatabase
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.db.entities.SearchHistory
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.ui.tv.components.TvActivityIndicator
import moe.rukamori.archivetune.ui.tv.components.TvButton
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvEmptyState
import moe.rukamori.archivetune.ui.tv.components.TvErrorState
import moe.rukamori.archivetune.ui.tv.components.TvListRow
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvSegmented
import moe.rukamori.archivetune.ui.tv.components.TvShelf
import moe.rukamori.archivetune.ui.tv.components.TvShelfTitle
import moe.rukamori.archivetune.ui.tv.components.TvSongRow
import moe.rukamori.archivetune.ui.tv.components.TvTextField
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.playTracks
import moe.rukamori.archivetune.ui.tv.data.toTvBrowseCard
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import moe.rukamori.archivetune.ui.tv.dialogs.TvSongMenu
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.viewmodels.OnlineSearchSuggestionViewModel

private enum class TvSearchTab(val label: String, val filter: YouTube.SearchFilter?) {
    ALL("Top Results", null),
    SONGS("Songs", YouTube.SearchFilter.FILTER_SONG),
    ALBUMS("Albums", YouTube.SearchFilter.FILTER_ALBUM),
    ARTISTS("Artists", YouTube.SearchFilter.FILTER_ARTIST),
    PLAYLISTS("Playlists", YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST),
}

@Composable
fun TvSearchScreen(
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    suggestionViewModel: OnlineSearchSuggestionViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val currentMedia by (playerConnection?.mediaMetadata ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) })
        .collectAsState()
    val isPlaying by (playerConnection?.isPlaying ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val suggestionsState by suggestionViewModel.viewState.collectAsState()

    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf<String?>(null) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var summarySections by remember { mutableStateOf<List<Pair<String, List<YTItem>>>>(emptyList()) }
    var filteredItems by remember { mutableStateOf<List<YTItem>>(emptyList()) }
    var continuation by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var menuTrack by remember { mutableStateOf<TvTrack?>(null) }

    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    fun performSearch(q: String, tabIdx: Int = selectedTabIndex) {
        val trimmed = q.trim()
        if (trimmed.isBlank()) return
        submittedQuery = trimmed
        selectedTabIndex = tabIdx
        errorMessage = null
        isLoading = true
        val filter = TvSearchTab.entries[tabIdx].filter
        scope.launch {
            launch(Dispatchers.IO) {
                runCatching { database.query { insert(SearchHistory(query = trimmed)) } }
            }
            if (filter == null) {
                YouTube.searchSummary(trimmed)
                    .onSuccess { page ->
                        summarySections = page.summaries.map { it.title to it.items }
                        filteredItems = emptyList()
                        continuation = null
                    }
                    .onFailure { errorMessage = it.message ?: "Search failed" }
            } else {
                YouTube.search(trimmed, filter)
                    .onSuccess { res ->
                        filteredItems = res.items
                        continuation = res.continuation
                        summarySections = emptyList()
                    }
                    .onFailure { errorMessage = it.message ?: "Search failed" }
            }
            isLoading = false
        }
    }

    val nearEnd by remember(listState) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(nearEnd, continuation) {
        val token = continuation
        if (nearEnd && token != null && !isLoadingMore && selectedTabIndex != 0) {
            isLoadingMore = true
            YouTube.searchContinuation(token)
                .onSuccess { res ->
                    filteredItems = filteredItems + res.items
                    continuation = res.continuation
                }
            isLoadingMore = false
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

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "search-bar") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TvTextField(
                    value = query,
                    onValueChange = { next ->
                        query = next
                        suggestionViewModel.updateQuery(next)
                        if (next.isBlank()) {
                            submittedQuery = null
                            summarySections = emptyList()
                            filteredItems = emptyList()
                            continuation = null
                            errorMessage = null
                        }
                    },
                    placeholder = "Artists, Songs, Albums and Playlists",
                    leadingIcon = Icons.Rounded.Search,
                    imeAction = ImeAction.Search,
                    onImeAction = {
                        keyboard?.hide()
                        performSearch(query)
                    },
                    modifier = Modifier.widthIn(max = 576.dp),
                )
                if (submittedQuery != null) {
                    Spacer(Modifier.height(14.dp))
                    TvSegmented(
                        options = TvSearchTab.entries.map { it.label },
                        selectedIndex = selectedTabIndex,
                        onSelect = { idx ->
                            submittedQuery?.let { performSearch(it, idx) }
                        },
                    )
                }
            }
        }

        if (submittedQuery == null) {
            val suggestions = suggestionsState.suggestions
            val history = suggestionsState.history
            if (query.isNotBlank() && suggestions.isNotEmpty()) {
                items(suggestions, key = { "suggest:$it" }) { suggestion ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TvListRow(
                            title = suggestion,
                            leadingIcon = Icons.Rounded.Search,
                            resting = Color.Transparent,
                            modifier = Modifier.widthIn(max = 576.dp),
                            onClick = {
                                query = suggestion
                                keyboard?.hide()
                                performSearch(suggestion)
                            },
                        )
                    }
                }
            } else if (history.isNotEmpty()) {
                item(key = "history-title") {
                    TvShelfTitle(title = "Recent Searches")
                }
                items(history, key = { "hist:${it.id}:${it.query}" }) { item ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TvListRow(
                            title = item.query,
                            leadingIcon = Icons.Rounded.History,
                            resting = Color.Transparent,
                            modifier = Modifier.widthIn(max = 576.dp),
                            onClick = {
                                query = item.query
                                keyboard?.hide()
                                performSearch(item.query)
                            },
                        )
                    }
                }
            } else {
                item(key = "search-empty-hint") {
                    TvEmptyState(
                        title = "Search JusPlayer",
                        message = "Find songs, albums, artists, and playlists on YouTube Music.",
                    )
                }
            }
        } else when {
            isLoading -> {
                item(key = "search-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TvActivityIndicator()
                    }
                }
            }

            errorMessage != null -> {
                item(key = "search-error") {
                    TvErrorState(
                        message = errorMessage ?: "Search failed",
                        onRetry = { submittedQuery?.let { performSearch(it) } },
                    )
                }
            }

            selectedTabIndex == 0 -> {
                if (summarySections.isEmpty()) {
                    item(key = "no-results") {
                        TvEmptyState(title = "No results found", message = "Try a different query or filter.")
                    }
                } else {
                    summarySections.forEachIndexed { idx, (sectionTitle, sectionItems) ->
                        val songs = sectionItems.filterIsInstance<SongItem>().map { it.toTvTrack() }
                        val others = sectionItems.filter { it !is SongItem }
                        if (songs.isNotEmpty()) {
                            item(key = "summary-songs-$idx-$sectionTitle") {
                                TvShelfTitle(title = sectionTitle)
                            }
                            itemsIndexed(songs, key = { sIdx, t -> "sumsong:$idx:$sIdx:${t.id}" }) { sIdx, track ->
                                TvSongRow(
                                    song = track,
                                    showArtwork = true,
                                    isCurrent = currentMedia?.id == track.id,
                                    isPlaying = isPlaying && currentMedia?.id == track.id,
                                    modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                                    onClick = {
                                        playerConnection?.playTracks(songs, sIdx, submittedQuery)
                                        onNavigateToNowPlaying()
                                    },
                                    onLongClick = { menuTrack = track },
                                )
                            }
                        }
                        if (others.isNotEmpty()) {
                            item(key = "summary-other-$idx-$sectionTitle") {
                                TvShelf(
                                    title = if (songs.isEmpty()) sectionTitle else "$sectionTitle Collections",
                                    items = others,
                                    key = { "${it::class.simpleName}:${it.id}" },
                                ) { yt ->
                                    when (yt) {
                                        is ArtistItem -> TvLockup(
                                            title = yt.title,
                                            subtitle = yt.subscriberCountText ?: "Artist",
                                            artworkUrl = yt.thumbnail,
                                            circle = true,
                                            onClick = {
                                                onNavigateToDetail(yt.id, yt.title, yt.subscriberCountText.orEmpty(), yt.thumbnail, TvBrowseType.ARTIST)
                                            },
                                        )
                                        else -> yt.toTvBrowseCard()?.let { card ->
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
                }
            }

            else -> {
                if (filteredItems.isEmpty()) {
                    item(key = "no-filtered-results") {
                        TvEmptyState(title = "No results found", message = "Try another filter or query.")
                    }
                } else {
                    val songs = filteredItems.filterIsInstance<SongItem>().map { it.toTvTrack() }
                    val others = filteredItems.filter { it !is SongItem }
                    itemsIndexed(songs, key = { idx, t -> "filtsong:$idx:${t.id}" }) { index, track ->
                        TvSongRow(
                            song = track,
                            showArtwork = true,
                            isCurrent = currentMedia?.id == track.id,
                            isPlaying = isPlaying && currentMedia?.id == track.id,
                            modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
                            onClick = {
                                playerConnection?.playTracks(songs, index, submittedQuery)
                                onNavigateToNowPlaying()
                            },
                            onLongClick = { menuTrack = track },
                        )
                    }
                    others.chunked(5).forEachIndexed { rIdx, row ->
                        item(key = "filt-other-row-$rIdx") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(TvDimensions.CardSpacing),
                            ) {
                                for (c in 0 until 5) {
                                    val yt = row.getOrNull(c)
                                    val card = yt?.toTvBrowseCard()
                                    if (card != null) {
                                        TvLockup(
                                            title = card.title,
                                            subtitle = card.subtitle,
                                            artworkUrl = card.artworkUrl,
                                            circle = card.type == TvBrowseType.ARTIST,
                                            onClick = {
                                                onNavigateToDetail(card.id, card.title, card.subtitle.orEmpty(), card.artworkUrl, card.type)
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    } else {
                                        Box(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                if (isLoadingMore) {
                    item(key = "search-loading-more") {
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
}
