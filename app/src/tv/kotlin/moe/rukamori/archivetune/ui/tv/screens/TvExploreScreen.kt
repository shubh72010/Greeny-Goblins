package moe.rukamori.archivetune.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import moe.rukamori.archivetune.innertube.pages.MoodAndGenres
import moe.rukamori.archivetune.ui.tv.components.ProvideTvFeedScrolling
import moe.rukamori.archivetune.ui.tv.components.TvChromeScrollEffect
import moe.rukamori.archivetune.ui.tv.components.TvEmptyState
import moe.rukamori.archivetune.ui.tv.components.TvLockup
import moe.rukamori.archivetune.ui.tv.components.TvMoodCard
import moe.rukamori.archivetune.ui.tv.components.TvShelf
import moe.rukamori.archivetune.ui.tv.components.TvShelfPlaceholder
import moe.rukamori.archivetune.ui.tv.components.TvShelfTitle
import moe.rukamori.archivetune.ui.tv.data.TvBrowseType
import moe.rukamori.archivetune.ui.tv.data.toTvBrowseCard
import moe.rukamori.archivetune.ui.tv.theme.TvDimensions
import moe.rukamori.archivetune.viewmodels.ExploreViewModel
import moe.rukamori.archivetune.viewmodels.MoodAndGenresViewModel

@Composable
fun TvExploreScreen(
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, artworkUrl: String?, type: TvBrowseType) -> Unit,
    modifier: Modifier = Modifier,
    exploreViewModel: ExploreViewModel = hiltViewModel(),
    moodAndGenresViewModel: MoodAndGenresViewModel = hiltViewModel(),
) {
    val explorePage by exploreViewModel.explorePage.collectAsState()
    val moods by moodAndGenresViewModel.moodAndGenres.collectAsState()

    val newReleases = explorePage?.newReleaseAlbums.orEmpty()
    val moodList = moods ?: explorePage?.moodAndGenres.orEmpty()

    if (explorePage == null && moods == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(top = TvDimensions.ContentTop),
            verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing),
        ) {
            TvShelfPlaceholder()
            TvShelfPlaceholder()
        }
        return
    }

    if (newReleases.isEmpty() && moodList.isEmpty()) {
        Box(modifier = modifier.fillMaxSize()) {
            TvEmptyState(
                title = "Nothing to explore right now",
                message = "Check your internet connection and try again shortly.",
            )
        }
        return
    }

    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)
    val moodRows = moodList.chunked(4)

    ProvideTvFeedScrolling(anchor = TvDimensions.ContentTop + 34.dp) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
            verticalArrangement = Arrangement.spacedBy(TvDimensions.ShelfSpacing),
        ) {
            if (newReleases.isNotEmpty()) {
                item(key = "new-releases") {
                    TvShelf(
                        title = "New Releases",
                        items = newReleases,
                        key = { it.browseId },
                    ) { album ->
                        val card = album.toTvBrowseCard() ?: return@TvShelf
                        TvLockup(
                            title = card.title,
                            subtitle = card.subtitle,
                            artworkUrl = card.artworkUrl,
                            onClick = {
                                onNavigateToDetail(
                                    card.id,
                                    card.title,
                                    card.subtitle.orEmpty(),
                                    card.artworkUrl,
                                    TvBrowseType.ALBUM,
                                )
                            },
                        )
                    }
                }
            }

            if (moodRows.isNotEmpty()) {
                item(key = "moods-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvShelfTitle(title = "Moods & Genres")
                        moodRows.forEach { rowItems: List<MoodAndGenres.Item> ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(TvDimensions.CardSpacing),
                            ) {
                                for (col in 0 until 4) {
                                    val item = rowItems.getOrNull(col)
                                    if (item != null) {
                                        TvMoodCard(
                                            item = item,
                                            onClick = {
                                                onNavigateToDetail(
                                                    item.endpoint.browseId,
                                                    item.title,
                                                    "Moods & Genres",
                                                    null,
                                                    TvBrowseType.BROWSE,
                                                )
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
            }
        }
    }
}
