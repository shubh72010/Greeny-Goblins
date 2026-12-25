/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.playback.Speaker
import moe.rukamori.archivetune.wear.playback.StandaloneEngine
import moe.rukamori.archivetune.wear.playback.WatchSpeakerState

/**
 * Coordinates the two Wear OS operating modes behind a single reactive state:
 * - Primary: [WearMode.PHONE_REMOTE] (controls phone + optional watch speaker)
 * - Secondary: [WearMode.STANDALONE] (independent search & streaming on watch)
 */
object WearModeController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appContext: Context? = null

    private val _mode = MutableStateFlow(WearMode.PHONE_REMOTE)
    val mode: StateFlow<WearMode> = _mode.asStateFlow()

    val phoneConnection: StateFlow<ConnectionState> = PhoneLink.connection
    val phoneOutputs: StateFlow<List<WearProtocol.OutputRoute>> = PhoneLink.outputs
    val speakerState: StateFlow<WatchSpeakerState> = Speaker.state

    val searchResults: StateFlow<List<StandaloneTrack>> = StandaloneEngine.searchResults
    val isSearching: StateFlow<Boolean> = StandaloneEngine.isSearching
    val searchError: StateFlow<String?> = StandaloneEngine.searchError
    val isLoadingStandaloneStream: StateFlow<Boolean> = StandaloneEngine.isLoadingStream

    val activeNowPlaying: StateFlow<NowPlayingState> =
        combine(
            _mode,
            PhoneLink.nowPlaying,
            StandaloneEngine.nowPlaying,
            Speaker.state,
        ) { currentMode, phoneState, standaloneState, watchSpeaker ->
            when (currentMode) {
                WearMode.STANDALONE -> standaloneState
                WearMode.PHONE_REMOTE -> {
                    if (watchSpeaker.active && watchSpeaker.isBuffering) {
                        phoneState.copy(isBuffering = true)
                    } else {
                        phoneState
                    }
                }
            }
        }.stateIn(scope, SharingStarted.Eagerly, NowPlayingState())

    val activeQueue: StateFlow<List<WearProtocol.QueueItem>> =
        combine(_mode, PhoneLink.queue, StandaloneEngine.queue, StandaloneEngine.currentIndex) {
            currentMode,
            phoneQueue,
            _,
            _,
            ->
            when (currentMode) {
                WearMode.PHONE_REMOTE -> phoneQueue
                WearMode.STANDALONE -> StandaloneEngine.currentQueueItems()
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun start(context: Context) {
        val app = context.applicationContext
        appContext = app
        PhoneLink.start(app)
        StandaloneEngine.init(app)
    }

    fun stop(context: Context) {
        PhoneLink.stop(context.applicationContext)
    }

    fun switchMode(target: WearMode) {
        val ctx = appContext
        if (_mode.value == target) return
        _mode.value = target
        when (target) {
            WearMode.PHONE_REMOTE -> {
                StandaloneEngine.pause()
                PhoneLink.reconnect()
            }

            WearMode.STANDALONE -> {
                if (ctx != null && Speaker.state.value.active) {
                    PhoneLink.sendSpeakerStatus(WearProtocol.SpeakerMessage(action = WearProtocol.SPEAKER_DESELECT))
                    Speaker.stop(ctx)
                }
            }
        }
    }

    fun reconnectPhone() {
        PhoneLink.reconnect()
    }

    fun togglePlayPause() {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_TOGGLE)
            WearMode.STANDALONE -> StandaloneEngine.togglePlayPause()
        }
    }

    fun next() {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_NEXT)
            WearMode.STANDALONE -> StandaloneEngine.next(appContext)
        }
    }

    fun previous() {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_PREV)
            WearMode.STANDALONE -> StandaloneEngine.prev(appContext)
        }
    }

    fun seekTo(positionMs: Long) {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_SEEK, longArg = positionMs)
            WearMode.STANDALONE -> StandaloneEngine.seekTo(positionMs)
        }
    }

    fun playQueueIndex(index: Int) {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_PLAY_INDEX, longArg = index.toLong())
            WearMode.STANDALONE -> appContext?.let { StandaloneEngine.playQueueIndex(it, index) }
        }
    }

    fun toggleShuffle() {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_SHUFFLE)
            WearMode.STANDALONE -> StandaloneEngine.toggleShuffle()
        }
    }

    fun cycleRepeat() {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_REPEAT)
            WearMode.STANDALONE -> StandaloneEngine.cycleRepeat()
        }
    }

    fun toggleLike() {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_LIKE)
            WearMode.STANDALONE -> StandaloneEngine.toggleLike()
        }
    }

    fun setVolume(fraction: Float) {
        when (_mode.value) {
            WearMode.PHONE_REMOTE -> PhoneLink.sendCommand(WearProtocol.CMD_VOLUME, floatArg = fraction.coerceIn(0f, 1f))
            WearMode.STANDALONE -> appContext?.let { StandaloneEngine.setVolume(it, fraction) }
        }
    }

    fun requestQueueRefresh() {
        if (_mode.value == WearMode.PHONE_REMOTE) {
            PhoneLink.requestQueue()
        }
    }

    fun requestOutputsRefresh() {
        if (_mode.value == WearMode.PHONE_REMOTE) {
            PhoneLink.requestOutputs()
        }
    }

    fun selectOutput(routeId: String) {
        if (_mode.value == WearMode.PHONE_REMOTE) {
            PhoneLink.selectOutput(routeId)
        }
    }

    fun searchStandalone(query: String) {
        _mode.value = WearMode.STANDALONE
        StandaloneEngine.search(query)
    }

    fun playStandaloneTrack(
        track: StandaloneTrack,
        queue: List<StandaloneTrack>,
    ) {
        val ctx = appContext ?: return
        _mode.value = WearMode.STANDALONE
        StandaloneEngine.playTrack(ctx, track, queue)
    }
}
