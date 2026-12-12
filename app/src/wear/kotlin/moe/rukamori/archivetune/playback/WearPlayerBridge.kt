package moe.rukamori.archivetune.playback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.data.NerdStats
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.parseDurationTextToSeconds
import moe.rukamori.archivetune.data.model.toTvSong
import moe.rukamori.archivetune.data.settings.AppSettings
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.queues.ListQueue

enum class EqualizerPreset {
    FLAT, BASS, TREBLE, TREBLE_BOOST, TREBLE_CUT, VOCAL, CLASSICAL, ELECTRONIC,
    HIP_HOP, JAZZ, LOUDNESS, ROCK, SPOKEN_WORD, SMALL_SPEAKERS, LATE_NIGHT,
    BASS_BOOST, BASS_CUT, ACOUSTIC,
}

/** Standard 5-band layout the TV equalizer dialog renders; gains are dB in [-12, 12]. */
object EqLayout {
    val MANUAL_BANDS_HZ = listOf(60f, 230f, 910f, 3600f, 14_000f)
    const val MANUAL_COUNT = 5
    const val MANUAL_RANGE_DB = 12f
}

/** Sleep-timer facade over the bound service's timer (set when the bridge connects). */
object WearSleepTimer {
    val deadline = MutableStateFlow<Long?>(null)
    val afterTrack = MutableStateFlow(false)
    private var service: MusicService? = null

    internal fun attach(service: MusicService, scope: CoroutineScope) {
        this.service = service
        scope.launch {
            snapshotFlow { service.sleepTimer.triggerTime }.collect { trigger ->
                deadline.value = trigger.takeIf { it > 0 }
            }
        }
        scope.launch {
            snapshotFlow { service.sleepTimer.pauseWhenSongEnd }.collect { afterTrack.value = it }
        }
    }

    fun start(minutes: Int) { service?.sleepTimer?.start(minutes) }
    fun startAfterTrack() { service?.sleepTimer?.start(-1) }
    fun cancel() { service?.sleepTimer?.clear() }
}

fun Song.toMediaItem(): MediaItem {
    val mediaId = videoId.ifBlank { localUri.orEmpty() }
    val metadata = MediaMetadata(
        id = mediaId,
        title = title,
        artists = if (artist.isNotBlank()) {
            listOf(MediaMetadata.Artist(id = artistId, name = artist))
        } else {
            emptyList()
        },
        duration = parseDurationTextToSeconds(durationText),
        thumbnailUrl = thumbnailUrl,
        album = albumName?.let { MediaMetadata.Album(id = albumId.orEmpty(), title = it) },
        explicit = isExplicit,
    )
    return metadata.toMediaItem()
}

/**
 * The `MediaController`-shaped surface the TV screens were written against,
 * backed by the real [PlayerConnection] so crossfade/Together guards apply.
 */
class WearPlayerBridge(
    val connection: PlayerConnection,
    private val scope: CoroutineScope,
) {
    val player: Player get() = connection.player
    val shuffleModeEnabled get() = connection.shuffleModeEnabled
    val isPlaying: Boolean get() = connection.isPlaying.value
    val currentMediaItemIndex: Int get() = connection.currentMediaItemIndex.value
    val currentMediaItem: MediaItem? get() = player.currentMediaItem
    val mediaItemCount: Int get() = player.mediaItemCount

    var repeatMode: Int
        get() = player.repeatMode
        set(value) {
            player.repeatMode = value
            AppSettings.setRepeatMode(value)
        }

    init {
        WearSleepTimer.attach(connection.service, scope)
    }

    fun play() { player.play() }
    fun pause() { player.pause() }
    fun seekTo(positionMs: Long) { player.seekTo(positionMs) }
    fun seekToNextMediaItem() { connection.seekToNext() }
    fun seekToPrevious() { connection.seekToPrevious() }

    fun seekToDefaultPosition(index: Int) {
        if (!connection.seekToIndexWithCrossfade(index)) {
            player.seekToDefaultPosition(index)
        }
    }

    fun playSongs(songs: List<Song>, index: Int = 0) {
        if (songs.isEmpty()) return
        connection.playQueue(
            ListQueue(items = songs.map { it.toMediaItem() }, startIndex = index),
        )
    }

    fun addMediaItem(item: MediaItem) { connection.addToQueue(item) }
    fun addMediaItem(index: Int, item: MediaItem) { connection.playNext(item) }
    fun addMediaItems(index: Int, items: List<MediaItem>) { connection.playNext(items) }
    fun removeMediaItems(fromIndex: Int, toIndex: Int) { player.removeMediaItems(fromIndex, toIndex) }

    fun toggleShuffle() {
        player.shuffleModeEnabled = !connection.shuffleModeEnabled.value
    }

    fun toggleAutoplay() {
        AppSettings.setAutoplay(!AppSettings.autoplay.value)
    }

    fun toggleRepeatMode() {
        repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    // Station seeding trims/rebuilds the queue itself in TvSongActionsDialog;
    // the real radio continuation comes from the related songs it inserts.
    fun beginRadioQueue() = Unit
    fun commitRadioQueue() = Unit

    @Composable
    fun rememberPlayerState(): PlayerState {
        val metadata by connection.mediaMetadata.collectAsStateWithLifecycle()
        val playing by connection.isPlaying.collectAsStateWithLifecycle()
        val playbackState by connection.playbackState.collectAsStateWithLifecycle()
        val queueWindows by connection.queueWindows.collectAsState()
        val queueIndex by connection.currentMediaItemIndex.collectAsStateWithLifecycle()
        val repeat by connection.repeatMode.collectAsStateWithLifecycle()

        var positionMs by remember { mutableLongStateOf(0L) }
        var sampledAtNanos by remember { mutableLongStateOf(0L) }
        val songId = metadata?.id
        LaunchedEffect(songId, playing) {
            while (true) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                sampledAtNanos = System.nanoTime()
                kotlinx.coroutines.delay(250)
            }
        }

        LaunchedEffect(songId) {
            val format = songId?.let { connection.database.format(it).first() }
            NerdStats.current.value = format?.let { f ->
                val mime = f.mimeType.lowercase()
                val lossless = mime.contains("flac") || mime.contains("alac") || mime == "audio/raw"
                NerdStats.Snapshot(
                    isDolbyAtmos = mime.contains("eac3") || mime.contains("ac4") || f.codecs.contains("ec-3", true),
                    isHiRes = lossless && (f.sampleRate ?: 0) >= 96_000,
                    isLossless = lossless,
                    mimeType = f.mimeType.substringBefore(';').trim(),
                    sampleRateHz = f.sampleRate,
                    bitrateKbps = (f.bitrate / 1000).takeIf { it > 0 },
                    sourceName = connection.service.activeStreamSource.value.ifBlank { null },
                )
            }
        }

        val queue = remember(queueWindows, songId) {
            queueWindows.mapNotNull { window: Timeline.Window ->
                window.mediaItem.metadata?.toTvSong()
            }
        }
        val duration = player.duration.takeIf { it > 0 } ?: (metadata?.duration?.times(1000L) ?: 0L)

        return PlayerState(
            song = metadata?.toTvSong(),
            isPlaying = playing,
            isLoading = playbackState == Player.STATE_BUFFERING,
            position = PlaybackPosition(positionMs, sampledAtNanos, playing),
            durationMs = duration,
            queue = queue,
            queueIndex = queueIndex.coerceAtLeast(0),
            repeatMode = repeat,
        )
    }
}

data class PlaybackPosition(
    val positionMs: Long = 0,
    val sampledAtNanos: Long = 0,
    val advancing: Boolean = false,
)

data class PlayerState(
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val position: PlaybackPosition = PlaybackPosition(),
    val durationMs: Long = 0,
    val queue: List<Song> = emptyList(),
    val queueIndex: Int = 0,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
)
