package moe.rukamori.archivetune.data.model

import kotlinx.coroutines.flow.MutableStateFlow
import moe.rukamori.archivetune.ui.utils.resize

/** UI models for the TV port. Populated by the TV `MainViewModel` from real innertube/Room data. */
data class Song(
    val videoId: String = "",
    val title: String = "",
    val artist: String = "",
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val albumName: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val subtitle: String? = null,
    val album: String? = null,
    val browseId: String? = null,
    val isExplicit: Boolean = false,
    val fromAutoplay: Boolean = false,
    val localPath: String? = null,
    val localUri: String? = null,
) {
    val id: String get() = videoId
}

enum class BrowseType { ALBUM, ARTIST, PLAYLIST, OTHER }

data class BrowseItem(
    val browseId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val type: BrowseType = BrowseType.OTHER,
)

data class ShelfItem(
    val title: String = "",
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val videoId: String? = null,
    val browseId: String? = null,
    val type: BrowseType = BrowseType.OTHER,
    val song: Song? = null,
)

data class HomeShelf(
    val title: String = "",
    val subtitle: String = "",
    val items: List<ShelfItem> = emptyList(),
    val browseId: String? = null,
)

data class DetailPage(
    val browseId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val type: BrowseType = BrowseType.OTHER,
    val songs: UiState<List<Song>> = UiState.Loading,
    val suggestedSongs: List<Song> = emptyList(),
    val sections: List<HomeShelf> = emptyList(),
    val description: String? = null,
    val monthlyListenerCount: String? = null,
    val subscriberCountText: String? = null,
    val subscription: Subscription = Subscription(),
) {
    data class Subscription(val subscribed: Boolean? = null)
}

data class MoodGenre(
    val title: String = "",
    val browseId: String? = null,
    val params: String = "",
    val color: Int = 0,
    val thumbnailUrl: String? = null,
)

data class MoodGenreSection(
    val title: String = "",
    val items: List<MoodGenre> = emptyList(),
)

enum class EntityType { TRACK, ALBUM, ARTIST, PLAYLIST, OTHER }

enum class LikeStatus { LIKE, DISLIKE, INDIFFERENT }

enum class PlaylistPrivacy { PUBLIC, PRIVATE, UNLISTED }

data class LikeState(val status: LikeStatus = LikeStatus.INDIFFERENT) {
    companion object {
        val overrides = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    }
}

sealed class UiState<out T> {
    data object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

data class SearchHistoryEntity(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val entityType: EntityType = EntityType.OTHER,
)

data class LibraryPayload(
    val likedSongs: List<Song> = emptyList(),
    val librarySongs: List<Song> = emptyList(),
    val shelves: List<HomeShelf> = emptyList(),
)

/** One row in the TV add-to-playlist picker. */
data class TvPlaylistEntry(
    val playlistId: String = "",
    val title: String = "",
    val subtitle: String = "",
)

enum class SearchFilter(val label: String, val params: String?) {
    ALL("All", null),
    SONGS("Songs", null),
    VIDEOS("Videos", null),
    ALBUMS("Albums", null),
    ARTISTS("Artists", null),
    PLAYLISTS("Playlists", null),
}

sealed interface SearchResult {
    data class TopTrack(val song: Song) : SearchResult
    data class Track(val song: Song) : SearchResult
    data class Browse(val item: BrowseItem) : SearchResult
}

fun String?.artworkAt(px: Int): String? {
    if (this.isNullOrBlank()) return null
    return runCatching { resize(px, px) }.getOrDefault(this)
}

fun Song.artworkAt(px: Int): String? = thumbnailUrl.artworkAt(px)
