/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.data.NowPlayingState
import moe.rukamori.archivetune.wear.data.StandaloneTrack
import okhttp3.OkHttpClient
import org.jusplayer.engine.model.Song
import org.jusplayer.engine.provider.newpipe.NewPipeProvider
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Secondary Wear OS mode: standalone YouTube Music search and audio playback
 * running directly on the watch via JusPlayer-Engine ([NewPipeProvider]) and
 * Media3 [ExoPlayer] — zero phone dependency required.
 */
@OptIn(UnstableApi::class)
object StandaloneEngine {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val provider: NewPipeProvider by lazy { NewPipeProvider() }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req =
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
                        ).build()
                chain.proceed(req)
            }.build()
    }

    private val _nowPlaying = MutableStateFlow(NowPlayingState())
    val nowPlaying: StateFlow<NowPlayingState> = _nowPlaying.asStateFlow()

    private val _queue = MutableStateFlow<List<StandaloneTrack>>(emptyList())
    val queue: StateFlow<List<StandaloneTrack>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _searchResults = MutableStateFlow<List<StandaloneTrack>>(emptyList())
    val searchResults: StateFlow<List<StandaloneTrack>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _isLoadingStream = MutableStateFlow(false)
    val isLoadingStream: StateFlow<Boolean> = _isLoadingStream.asStateFlow()

    private val _likedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _shuffleEnabled = MutableStateFlow(false)
    private val _repeatMode = MutableStateFlow(WearProtocol.REPEAT_OFF)

    private var player: ExoPlayer? = null
    private var appContext: Context? = null
    private var loadJob: Job? = null
    private var artJob: Job? = null
    private var radioJob: Job? = null
    private val playGen = AtomicLong(0L)

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun search(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        _isSearching.value = true
        _searchError.value = null
        scope.launch {
            try {
                val result = provider.search(trimmed)
                val mapped = result.songs.map { it.toStandaloneTrack() }
                _searchResults.value = mapped
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _searchError.value = e.message ?: "Search failed"
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun playTrack(
        context: Context,
        track: StandaloneTrack,
        sourceList: List<StandaloneTrack> = listOf(track),
    ) {
        appContext = context.applicationContext
        Speaker.stop(context.applicationContext)

        val queueList = if (sourceList.any { it.id == track.id }) sourceList else listOf(track)
        val idx = queueList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _queue.value = queueList
        _currentIndex.value = idx
        startTrackAtIndex(context.applicationContext, idx)

        if (queueList.size <= 1) {
            radioJob?.cancel()
            radioJob =
                scope.launch {
                    val recs =
                        runCatching { provider.getRecommendations(track.id, 12) }
                            .getOrElse { emptyList() }
                            .map { it.toStandaloneTrack() }
                            .filter { it.id != track.id }
                    if (recs.isNotEmpty() && _queue.value.firstOrNull()?.id == track.id) {
                        _queue.value = listOf(track) + recs
                    }
                }
        }
    }

    fun playQueueIndex(
        context: Context,
        index: Int,
    ) {
        val list = _queue.value
        if (index !in list.indices) return
        _currentIndex.value = index
        startTrackAtIndex(context.applicationContext, index)
    }

    private fun startTrackAtIndex(
        context: Context,
        index: Int,
    ) {
        val track = _queue.value.getOrNull(index) ?: return
        val gen = playGen.incrementAndGet()
        _isLoadingStream.value = true
        updateSnapshotFromTrack(track, isPlaying = false, isBuffering = true)
        loadArtwork(context, track)

        loadJob?.cancel()
        loadJob =
            scope.launch {
                try {
                    val streamUrl =
                        resolveStreamUrl(track.id) ?: throw IllegalStateException("No audio stream")
                    if (playGen.get() != gen) return@launch
                    withContext(Dispatchers.Main) {
                        val p = ensurePlayer(context)
                        val item =
                            MediaItem.Builder()
                                .setMediaId(track.id)
                                .setUri(streamUrl.toUri())
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(track.title)
                                        .setArtist(track.artist)
                                        .setAlbumTitle(track.album)
                                        .build(),
                                ).build()
                        p.setMediaItem(item)
                        p.prepare()
                        p.play()
                        _isLoadingStream.value = false
                        WatchPlaybackService.sync(context)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (playGen.get() == gen) {
                        _isLoadingStream.value = false
                        _nowPlaying.update { it.copy(isPlaying = false, isBuffering = false) }
                        if (_queue.value.size > index + 1) {
                            _currentIndex.value = index + 1
                            startTrackAtIndex(context, index + 1)
                        }
                    }
                }
            }
    }

    private suspend fun resolveStreamUrl(videoId: String): String? {
        val candidates =
            listOf(
                "https://www.youtube.com/watch?v=$videoId",
                videoId,
                "https://music.youtube.com/watch?v=$videoId",
            )
        for (candidate in candidates) {
            val stream = runCatching { provider.getStream(candidate) }.getOrNull()
            if (stream != null && stream.url.isNotBlank()) {
                return stream.url
            }
        }
        return null
    }

    fun togglePlayPause() {
        mainHandler.post {
            val p = player ?: return@post
            if (p.isPlaying) {
                p.pause()
            } else {
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                p.play()
            }
        }
    }

    fun pause() {
        mainHandler.post { player?.pause() }
    }

    fun next(context: Context? = appContext) {
        val list = _queue.value
        if (list.isEmpty()) return
        val cur = _currentIndex.value.coerceAtLeast(0)
        val nextIdx =
            if (_shuffleEnabled.value && list.size > 1) {
                list.indices.filter { it != cur }.random()
            } else if (cur + 1 < list.size) {
                cur + 1
            } else if (_repeatMode.value == WearProtocol.REPEAT_ALL) {
                0
            } else {
                return
            }
        _currentIndex.value = nextIdx
        context?.let { startTrackAtIndex(it, nextIdx) }
    }

    fun prev(context: Context? = appContext) {
        mainHandler.post {
            val p = player
            if (p != null && p.currentPosition > 3000L) {
                p.seekTo(0L)
                return@post
            }
            val list = _queue.value
            if (list.isEmpty()) return@post
            val cur = _currentIndex.value.coerceAtLeast(0)
            val prevIdx =
                when {
                    cur > 0 -> cur - 1
                    _repeatMode.value == WearProtocol.REPEAT_ALL -> list.lastIndex
                    else -> 0
                }
            _currentIndex.value = prevIdx
            context?.let { startTrackAtIndex(it, prevIdx) }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        mainHandler.post {
            player?.seekTo(clamped)
            _nowPlaying.update {
                it.copy(
                    positionMs = clamped,
                    receivedAtElapsedMs = SystemClock.elapsedRealtime(),
                )
            }
        }
    }

    fun toggleShuffle() {
        _shuffleEnabled.update { !it }
        _nowPlaying.update { it.copy(shuffleEnabled = _shuffleEnabled.value) }
    }

    fun cycleRepeat() {
        _repeatMode.update { cur ->
            when (cur) {
                WearProtocol.REPEAT_OFF -> WearProtocol.REPEAT_ALL
                WearProtocol.REPEAT_ALL -> WearProtocol.REPEAT_ONE
                else -> WearProtocol.REPEAT_OFF
            }
        }
        _nowPlaying.update { it.copy(repeatMode = _repeatMode.value) }
    }

    fun toggleLike() {
        val id = _nowPlaying.value.mediaId
        if (id.isBlank()) return
        val nowLiked =
            if (id in _likedIds.value) {
                _likedIds.update { it - id }
                false
            } else {
                _likedIds.update { it + id }
                true
            }
        _nowPlaying.update { it.copy(liked = nowLiked) }
    }

    fun setVolume(
        context: Context,
        fraction: Float,
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val am = context.getSystemService(AudioManager::class.java)
        if (am != null) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = (clamped * max).toInt().coerceIn(0, max)
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        }
        mainHandler.post { player?.volume = clamped }
        _nowPlaying.update { it.copy(volume = clamped) }
    }

    fun currentSystemVolume(context: Context): Float {
        val am = context.getSystemService(AudioManager::class.java) ?: return 0.8f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    fun currentQueueItems(): List<WearProtocol.QueueItem> {
        val cur = _currentIndex.value
        return _queue.value.mapIndexed { idx, track ->
            WearProtocol.QueueItem(
                index = idx,
                mediaId = track.id,
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                isCurrent = idx == cur,
            )
        }
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        val upstream = OkHttpDataSource.Factory(httpClient)
        val factory = DefaultDataSource.Factory(context, upstream)
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { exo ->
                exo.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            syncPlayerState(exo)
                            if (playbackState == Player.STATE_ENDED) {
                                if (_repeatMode.value == WearProtocol.REPEAT_ONE) {
                                    exo.seekTo(0L)
                                    exo.play()
                                } else {
                                    next(context)
                                }
                            }
                            WatchPlaybackService.sync(context)
                        }

                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            syncPlayerState(exo)
                            WatchPlaybackService.sync(context)
                        }

                        override fun onPositionDiscontinuity(
                            oldPosition: Player.PositionInfo,
                            newPosition: Player.PositionInfo,
                            reason: Int,
                        ) {
                            syncPlayerState(exo)
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            _nowPlaying.update { it.copy(isPlaying = false, isBuffering = false) }
                            WatchPlaybackService.sync(context)
                        }
                    },
                )
                player = exo
            }
    }

    private fun syncPlayerState(exo: ExoPlayer) {
        val track = _queue.value.getOrNull(_currentIndex.value)
        val dur =
            exo.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                ?: track?.durationMs
                ?: 0L
        _nowPlaying.update { cur ->
            cur.copy(
                isPlaying = exo.isPlaying,
                positionMs = exo.currentPosition.coerceAtLeast(0L),
                durationMs = dur,
                receivedAtElapsedMs = SystemClock.elapsedRealtime(),
                isBuffering = exo.playbackState == Player.STATE_BUFFERING,
                shuffleEnabled = _shuffleEnabled.value,
                repeatMode = _repeatMode.value,
                volume = appContext?.let(::currentSystemVolume) ?: cur.volume,
            )
        }
    }

    private fun updateSnapshotFromTrack(
        track: StandaloneTrack,
        isPlaying: Boolean,
        isBuffering: Boolean,
    ) {
        _nowPlaying.update { prev ->
            NowPlayingState(
                mediaId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                isPlaying = isPlaying,
                positionMs = 0L,
                durationMs = track.durationMs,
                speed = 1f,
                shuffleEnabled = _shuffleEnabled.value,
                repeatMode = _repeatMode.value,
                liked = track.id in _likedIds.value,
                volume = appContext?.let(::currentSystemVolume) ?: 0.8f,
                outputName = "Standalone",
                outputType = WearProtocol.OUTPUT_WATCH,
                watchOutputActive = true,
                artwork = if (prev.mediaId == track.id) prev.artwork else null,
                artworkKey = track.thumbnailUrl.orEmpty(),
                receivedAtElapsedMs = SystemClock.elapsedRealtime(),
                isBuffering = isBuffering,
            )
        }
    }

    private fun loadArtwork(
        context: Context,
        track: StandaloneTrack,
    ) {
        val url = track.thumbnailUrl?.takeIf { it.isNotBlank() } ?: return
        artJob?.cancel()
        artJob =
            scope.launch {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context).data(url).size(256, 256).build()
                val res = runCatching { loader.execute(req) }.getOrNull()
                val bmp: Bitmap? = (res as? SuccessResult)?.image?.toBitmap()
                if (bmp != null) {
                    _nowPlaying.update { cur ->
                        if (cur.mediaId == track.id) cur.copy(artwork = bmp) else cur
                    }
                }
            }
    }

    private fun Song.toStandaloneTrack(): StandaloneTrack =
        StandaloneTrack(
            id = id,
            title = title,
            artist = artists.joinToString { it.name }.ifBlank { "YouTube Music" },
            album = album?.title.orEmpty(),
            durationMs = if (duration > 10_000L) duration else duration * 1000L,
            thumbnailUrl = thumbnailUrl,
        )
}
