package moe.rukamori.archivetune.data

import moe.rukamori.archivetune.data.model.SearchFilter
import moe.rukamori.archivetune.data.model.SearchResult
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.toTvSearchResult
import moe.rukamori.archivetune.data.model.toTvSong
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.WatchEndpoint

/** Real search/radio for the TV UI surfaces (remote pairing server, station seeding). */
object YtMusicRepository {
    suspend fun search(q: String, filter: SearchFilter): Result<List<SearchResult>> {
        if (q.isBlank()) return Result.success(emptyList())
        val coreFilter = when (filter) {
            SearchFilter.SONGS -> YouTube.SearchFilter.FILTER_SONG
            SearchFilter.ALBUMS -> YouTube.SearchFilter.FILTER_ALBUM
            SearchFilter.ARTISTS -> YouTube.SearchFilter.FILTER_ARTIST
            SearchFilter.PLAYLISTS -> YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST
            SearchFilter.VIDEOS -> YouTube.SearchFilter.FILTER_VIDEO
            SearchFilter.ALL -> null
        }
        return if (coreFilter == null) {
            YouTube.searchSummary(q).mapCatching { page ->
                page.summaries.flatMap { it.items }.mapNotNull { it.toTvSearchResult() }
            }
        } else {
            YouTube.search(q, coreFilter).mapCatching { result ->
                result.items.mapNotNull { it.toTvSearchResult() }
            }
        }
    }

    suspend fun radio(videoId: String?): Result<List<Song>> {
        if (videoId.isNullOrBlank()) return Result.success(emptyList())
        return YouTube.next(WatchEndpoint(videoId = videoId)).mapCatching { next ->
            next.items.map { it.toTvSong() }
        }
    }
}
