/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.data.PhoneLink
import java.io.File

data class WatchSpeakerState(
    val active: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val volume: Float = 0.8f,
)

/**
 * Plays audio streamed directly from the phone over a Play Services Wearable
 * [ChannelClient] byte pipe ("This watch" output route in Primary Mode).
 */
@OptIn(UnstableApi::class)
object Speaker {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(WatchSpeakerState())
    val state: StateFlow<WatchSpeakerState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var streamSession: ChannelStreamSession? = null
    private var progressSyncJob: Job? = null

    @Volatile
    private var pendingStartMsg: WearProtocol.SpeakerMessage? = null

    @Volatile
    private var seekAppliedForCurrentTrack = false

    fun onSpeakerMessage(
        context: Context,
        msg: WearProtocol.SpeakerMessage,
    ) {
        val app = context.applicationContext
        when (msg.action) {
            WearProtocol.SPEAKER_START -> {
                StandaloneEngine.pause()
                pendingStartMsg = msg
                seekAppliedForCurrentTrack = false
                _state.value =
                    WatchSpeakerState(
                        active = true,
                        title = msg.title,
                        artist = msg.artist,
                        isPlaying = msg.playWhenReady,
                        isBuffering = true,
                        volume = msg.volume.coerceIn(0f, 1f),
                    )
                WatchPlaybackService.sync(app)
            }

            WearProtocol.SPEAKER_PAUSE -> {
                mainHandler.post {
                    player?.pause()
                }
                _state.update { it.copy(isPlaying = false) }
                WatchPlaybackService.sync(app)
            }

            WearProtocol.SPEAKER_RESUME -> {
                mainHandler.post {
                    player?.let { p ->
                        if (p.playbackState == Player.STATE_IDLE) p.prepare()
                        p.play()
                    }
                }
                _state.update { it.copy(isPlaying = true) }
                WatchPlaybackService.sync(app)
            }

            WearProtocol.SPEAKER_VOL -> {
                val vol = msg.volume.coerceIn(0f, 1f)
                mainHandler.post { player?.volume = vol }
                _state.update { it.copy(volume = vol) }
            }

            WearProtocol.SPEAKER_STOP -> stop(app)
        }
    }

    fun onChannelOpened(
        context: Context,
        channel: ChannelClient.Channel,
    ) {
        val app = context.applicationContext
        scope.launch {
            val channelClient = Wearable.getChannelClient(app)
            val input =
                runCatching { channelClient.getInputStream(channel).await() }
                    .getOrNull() ?: return@launch
            val cacheFile = File(app.cacheDir, "watch_stream_${System.currentTimeMillis()}.tmp")
            val oldSession = streamSession
            val newSession =
                ChannelStreamSession(
                    cacheFile = cacheFile,
                    sourceStream = input,
                    onFinished = {
                        runCatching { channelClient.close(channel) }
                    },
                )
            streamSession = newSession
            oldSession?.close()

            mainHandler.post {
                StandaloneEngine.pause()
                val p = ensurePlayer(app)
                val msg = pendingStartMsg
                p.volume = (msg?.volume ?: _state.value.volume).coerceIn(0f, 1f)
                val mediaSource =
                    ProgressiveMediaSource.Factory(PhoneStreamDataSource.Factory(newSession))
                        .createMediaSource(
                            MediaItem.Builder()
                                .setUri(Uri.parse("wear://jusplayer/stream/${msg?.mediaId.orEmpty()}"))
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(msg?.title.orEmpty())
                                        .setArtist(msg?.artist.orEmpty())
                                        .build(),
                                ).build(),
                        )
                p.setMediaSource(mediaSource)
                p.prepare()
                if (msg != null && msg.positionMs > 0L) {
                    p.seekTo(msg.positionMs)
                    seekAppliedForCurrentTrack = true
                }
                p.playWhenReady = msg?.playWhenReady ?: true
                startProgressReporter(app)
                WatchPlaybackService.sync(app)
            }
        }
    }

    fun stop(context: Context) {
        progressSyncJob?.cancel()
        progressSyncJob = null
        mainHandler.post {
            player?.stop()
            player?.clearMediaItems()
        }
        streamSession?.close()
        streamSession = null
        pendingStartMsg = null
        _state.value = WatchSpeakerState(active = false)
        WatchPlaybackService.sync(context.applicationContext)
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        return ExoPlayer.Builder(context)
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
                            val buffering = playbackState == Player.STATE_BUFFERING
                            _state.update { it.copy(isBuffering = buffering) }
                            if (playbackState == Player.STATE_READY && !seekAppliedForCurrentTrack) {
                                val pos = pendingStartMsg?.positionMs ?: 0L
                                if (pos > 0L) exo.seekTo(pos)
                                seekAppliedForCurrentTrack = true
                            }
                            if (playbackState == Player.STATE_ENDED && _state.value.active) {
                                _state.update { it.copy(isPlaying = false, isBuffering = false) }
                                PhoneLink.sendSpeakerStatus(
                                    WearProtocol.SpeakerMessage(
                                        action = WearProtocol.SPEAKER_ENDED,
                                    ),
                                )
                            }
                            WatchPlaybackService.sync(context)
                        }

                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _state.update { it.copy(isPlaying = isPlaying) }
                            if (_state.value.active) {
                                PhoneLink.sendSpeakerStatus(
                                    WearProtocol.SpeakerMessage(
                                        action = WearProtocol.SPEAKER_PLAYING,
                                        playWhenReady = exo.playWhenReady,
                                        positionMs = exo.currentPosition.coerceAtLeast(0L),
                                    ),
                                )
                            }
                            WatchPlaybackService.sync(context)
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            _state.update { it.copy(isPlaying = false, isBuffering = false) }
                            WatchPlaybackService.sync(context)
                        }
                    },
                )
                player = exo
            }
    }

    private fun startProgressReporter(context: Context) {
        progressSyncJob?.cancel()
        progressSyncJob =
            scope.launch(Dispatchers.Main) {
                while (isActive && _state.value.active) {
                    delay(1500L)
                    val p = player ?: break
                    if (p.isPlaying) {
                        PhoneLink.sendSpeakerStatus(
                            WearProtocol.SpeakerMessage(
                                action = WearProtocol.SPEAKER_PLAYING,
                                playWhenReady = true,
                                positionMs = p.currentPosition.coerceAtLeast(0L),
                            ),
                        )
                    }
                }
            }
    }
}
