package moe.rukamori.archivetune.ui.tv.data

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.db.entities.Album
import moe.rukamori.archivetune.db.entities.Artist
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.playback.queues.YouTubeAlbumRadio
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.ui.utils.resize
import java.util.Locale

fun String?.artworkAt(px: Int): String? = this?.takeIf { it.isNotBlank() }?.resize(px, px)

fun formatDurationSec(seconds: Int?): String? {
    val total = seconds ?: return null
    if (total <= 0) return null
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val total = (ms / 1000L).toInt()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

enum class TvBrowseType {
    ALBUM,
    ARTIST,
    PLAYLIST,
    BROWSE,
}

@Immutable
data class TvTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val albumTitle: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val durationSec: Int = 0,
    val song: Song? = null,
    val songItem: SongItem? = null,
    val mediaMetadata: MediaMetadata? = null,
) {
    val durationText: String? get() = formatDurationSec(durationSec)

    fun toMediaMetadata(): MediaMetadata =
        mediaMetadata
            ?: song?.toMediaMetadata()
            ?: songItem?.toMediaMetadata()
            ?: MediaMetadata(
                id = id,
                title = title,
                artists = listOf(MediaMetadata.Artist(id = artistId, name = artist)),
                duration = durationSec,
                thumbnailUrl = artworkUrl,
                album = albumId?.let { MediaMetadata.Album(id = it, title = albumTitle.orEmpty()) },
            )

    fun toMediaItem() =
        song?.toMediaItem()
            ?: songItem?.toMediaItem()
            ?: toMediaMetadata().toMediaItem()
}

@Immutable
data class TvBrowseCard(
    val id: String,
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
    val type: TvBrowseType,
    val playlistId: String? = null,
    val ytItem: YTItem? = null,
)

fun Song.toTvTrack(): TvTrack =
    TvTrack(
        id = id,
        title = title,
        artist = artists.joinToString(", ") { it.name },
        artworkUrl = thumbnailUrl,
        albumTitle = song.albumName ?: album?.title,
        albumId = song.albumId ?: album?.id,
        artistId = artists.firstOrNull()?.id,
        durationSec = song.duration,
        song = this,
        mediaMetadata = toMediaMetadata(),
    )

fun SongItem.toTvTrack(): TvTrack =
    TvTrack(
        id = id,
        title = title,
        artist = artists.joinToString(", ") { it.name },
        artworkUrl = thumbnail,
        albumTitle = album?.name,
        albumId = album?.id,
        artistId = artists.firstOrNull()?.id,
        durationSec = duration ?: 0,
        songItem = this,
        mediaMetadata = toMediaMetadata(),
    )

fun MediaMetadata.toTvTrack(): TvTrack =
    TvTrack(
        id = id,
        title = title,
        artist = artists.joinToString(", ") { it.name },
        artworkUrl = thumbnailUrl,
        albumTitle = album?.title,
        albumId = album?.id,
        artistId = artists.firstOrNull()?.id,
        durationSec = duration,
        mediaMetadata = this,
    )

fun YTItem.toTvBrowseCard(): TvBrowseCard? =
    when (this) {
        is AlbumItem ->
            TvBrowseCard(
                id = browseId,
                title = title,
                subtitle = artists?.joinToString(", ") { it.name }.orEmpty().ifBlank { year?.toString() },
                artworkUrl = thumbnail,
                type = TvBrowseType.ALBUM,
                playlistId = playlistId,
                ytItem = this,
            )

        is ArtistItem ->
            TvBrowseCard(
                id = id,
                title = title,
                subtitle = subscriberCountText ?: monthlyListenerCountText ?: "Artist",
                artworkUrl = thumbnail,
                type = TvBrowseType.ARTIST,
                ytItem = this,
            )

        is PlaylistItem ->
            TvBrowseCard(
                id = id,
                title = title,
                subtitle = author?.name ?: songCountText ?: "Playlist",
                artworkUrl = thumbnail,
                type = TvBrowseType.PLAYLIST,
                playlistId = id,
                ytItem = this,
            )

        is SongItem -> null
    }

fun Album.toTvBrowseCard(): TvBrowseCard =
    TvBrowseCard(
        id = id,
        title = title,
        subtitle = artists.joinToString(", ") { it.name }.ifBlank { album.year?.toString() },
        artworkUrl = album.thumbnailUrl,
        type = TvBrowseType.ALBUM,
        playlistId = album.playlistId,
    )

fun Artist.toTvBrowseCard(): TvBrowseCard =
    TvBrowseCard(
        id = id,
        title = artist.name,
        subtitle = "$songCount songs",
        artworkUrl = artist.thumbnailUrl,
        type = TvBrowseType.ARTIST,
    )

fun Playlist.toTvBrowseCard(): TvBrowseCard =
    TvBrowseCard(
        id = id,
        title = playlist.name,
        subtitle = if (songCount > 0) "$songCount songs" else "Playlist",
        artworkUrl = thumbnails.firstOrNull(),
        type = TvBrowseType.PLAYLIST,
        playlistId = playlist.browseId ?: id,
    )

fun PlayerConnection.playTracks(
    tracks: List<TvTrack>,
    startIndex: Int = 0,
    queueTitle: String? = null,
) {
    if (tracks.isEmpty()) return
    val safeIndex = startIndex.coerceIn(tracks.indices)
    if (tracks.size == 1 && tracks.first().songItem != null) {
        playQueue(YouTubeQueue.radio(tracks.first().toMediaMetadata()))
    } else {
        playQueue(
            ListQueue(
                title = queueTitle,
                items = tracks.map { it.toMediaItem() },
                startIndex = safeIndex,
            ),
        )
    }
}

fun PlayerConnection.shuffleTracks(
    tracks: List<TvTrack>,
    queueTitle: String? = null,
) {
    if (tracks.isEmpty()) return
    playQueue(
        ListQueue(
            title = queueTitle,
            items = tracks.shuffled().map { it.toMediaItem() },
            startIndex = 0,
        ),
    )
}

fun PlayerConnection.startRadio(track: TvTrack) {
    playQueue(YouTubeQueue.radio(track.toMediaMetadata()))
}

fun PlayerConnection.playBrowseCard(card: TvBrowseCard) {
    when (val item = card.ytItem) {
        is AlbumItem -> playQueue(YouTubeAlbumRadio(item.playlistId))
        is PlaylistItem -> {
            val ep = item.playEndpoint ?: WatchEndpoint(playlistId = item.id)
            playQueue(YouTubeQueue.playlist(ep))
        }
        is ArtistItem -> {
            val ep = item.playEndpoint ?: item.shuffleEndpoint ?: item.radioEndpoint ?: return
            playQueue(YouTubeQueue(ep))
        }
        is SongItem -> playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
        null -> {
            when (card.type) {
                TvBrowseType.ALBUM -> playQueue(YouTubeAlbumRadio(card.playlistId ?: card.id))
                TvBrowseType.PLAYLIST -> playQueue(YouTubeQueue.playlist(WatchEndpoint(playlistId = card.playlistId ?: card.id)))
                else -> Unit
            }
        }
    }
}
