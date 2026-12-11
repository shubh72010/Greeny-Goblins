package moe.rukamori.archivetune.data.model

import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.models.MediaMetadata
import java.util.Locale

/** innertube/Room -> TV shim model conversions. Single place, used by the TV VM and repository. */
fun formatDurationSeconds(totalSeconds: Int?): String? {
    if (totalSeconds == null || totalSeconds < 0) return null
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return if (m >= 60) String.format(Locale.ROOT, "%d:%02d:%02d", m / 60, m % 60, s)
    else String.format(Locale.ROOT, "%d:%02d", m, s)
}

fun parseDurationTextToSeconds(text: String?): Int {
    if (text.isNullOrBlank()) return -1
    val parts = text.split(':').mapNotNull { it.trim().toIntOrNull() }
    if (parts.isEmpty() || parts.size > 3) return -1
    return parts.reduce { acc, part -> acc * 60 + part }
}

fun SongItem.toTvSong(): Song = Song(
    videoId = id,
    title = title,
    artist = artists.joinToString { it.name },
    thumbnailUrl = thumbnail,
    durationText = formatDurationSeconds(duration),
    albumName = album?.name,
    albumId = album?.id,
    artistId = artists.firstOrNull()?.id,
    isExplicit = explicit,
)

fun AlbumItem.toTvShelfItem(): ShelfItem = ShelfItem(
    title = title,
    subtitle = listOfNotNull(artists.orEmpty().joinToString { it.name }.ifBlank { null }, year?.toString()).joinToString(" • "),
    thumbnailUrl = thumbnail,
    browseId = browseId,
    type = BrowseType.ALBUM,
)

fun ArtistItem.toTvShelfItem(): ShelfItem = ShelfItem(
    title = title,
    subtitle = subscriberCountText.orEmpty(),
    thumbnailUrl = thumbnail,
    browseId = id,
    type = BrowseType.ARTIST,
)

fun PlaylistItem.toTvShelfItem(): ShelfItem = ShelfItem(
    title = title,
    subtitle = listOfNotNull(author?.name, songCountText).joinToString(" • "),
    thumbnailUrl = thumbnail,
    browseId = id,
    type = BrowseType.PLAYLIST,
)

fun YTItem.toTvShelfItem(): ShelfItem? = when (this) {
    is SongItem -> toTvSong().let {
        ShelfItem(
            title = it.title,
            subtitle = it.artist,
            thumbnailUrl = it.thumbnailUrl,
            videoId = it.videoId,
            type = BrowseType.OTHER,
            song = it,
        )
    }
    is AlbumItem -> toTvShelfItem()
    is ArtistItem -> toTvShelfItem()
    is PlaylistItem -> toTvShelfItem()
    else -> null
}

fun YTItem.toTvSearchResult(): SearchResult? = when (this) {
    is SongItem -> SearchResult.Track(toTvSong())
    is AlbumItem -> SearchResult.Browse(
        BrowseItem(
            browseId = browseId,
            title = title,
            subtitle = listOfNotNull(artists.orEmpty().joinToString { it.name }.ifBlank { null }, year?.toString(), "Album").joinToString(" • "),
            thumbnailUrl = thumbnail,
            type = BrowseType.ALBUM,
        ),
    )
    is ArtistItem -> SearchResult.Browse(
        BrowseItem(
            browseId = id,
            title = title,
            subtitle = listOfNotNull(subscriberCountText, "Artist").joinToString(" • "),
            thumbnailUrl = thumbnail,
            type = BrowseType.ARTIST,
        ),
    )
    is PlaylistItem -> SearchResult.Browse(
        BrowseItem(
            browseId = id,
            title = title,
            subtitle = listOfNotNull(author?.name, songCountText, "Playlist").joinToString(" • "),
            thumbnailUrl = thumbnail,
            type = BrowseType.PLAYLIST,
        ),
    )
    else -> null
}

fun MediaMetadata.toTvSong(): Song = Song(
    videoId = id,
    title = title,
    artist = artists.joinToString { it.name },
    thumbnailUrl = thumbnailUrl,
    durationText = formatDurationSeconds(duration.takeIf { it >= 0 }),
    albumName = album?.title,
    albumId = album?.id,
    artistId = artists.firstOrNull()?.id,
    isExplicit = explicit,
)

fun moe.rukamori.archivetune.db.entities.Song.toTvSong(): Song = Song(
    videoId = song.id,
    title = song.title,
    artist = artists.joinToString { it.name },
    thumbnailUrl = song.thumbnailUrl,
    durationText = formatDurationSeconds(song.duration.takeIf { it >= 0 }),
    albumName = song.albumName,
    albumId = song.albumId,
    artistId = artists.firstOrNull()?.id,
    isExplicit = song.explicit,
    localUri = if (song.isLocal) song.id else null,
)
