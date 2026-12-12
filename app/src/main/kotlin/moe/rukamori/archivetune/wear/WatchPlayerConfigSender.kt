package moe.rukamori.archivetune.wear

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phone-side publisher for watch-player customisation. The real Data Layer
 * transport lives in the GMS source set (WatchPlayerConfigBridge) and
 * registers itself here on first use; FOSS/TV builds keep the unavailable
 * status. Reflection keeps this facade free of GMS types in main.
 */
object WatchPlayerConfigSender {

    private const val TAG = "WatchPlayerCfg"

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _nowPlaying = MutableStateFlow<NowPlayingInfo?>(null)
    val nowPlaying: StateFlow<NowPlayingInfo?> = _nowPlaying.asStateFlow()

    private val _connectedDevices = MutableStateFlow<List<ConnectedDevice>>(emptyList())
    val connectedDevices: StateFlow<List<ConnectedDevice>> = _connectedDevices.asStateFlow()

    private var publisher: ((Context, WatchPlayerConfig, (String) -> Unit) -> Unit)? = null
    private var nodeFetcher: ((Context, (List<ConnectedDevice>) -> Unit) -> Unit)? = null
    private var nowPlayingFetcher: ((Context, (NowPlayingInfo?) -> Unit) -> Unit)? = null

    @Volatile
    private var initialized = false

    /** Asks the GMS bridge (when present) which devices are currently reachable. */
    fun refreshDevices(context: Context) {
        ensureInitialized()
        nodeFetcher?.invoke(context) { devices -> _connectedDevices.value = devices }
    }

    fun publish(context: Context, config: WatchPlayerConfig) {
        ensureInitialized()
        val active = publisher
        Log.d(TAG, "publish: publisher=${active != null} face=${config.face}")
        if (active == null) {
            _status.value = "Watch link unavailable in this build (needs Google Play services)."
            return
        }
        _status.value = "Sending to watch…"
        active(context, config) { message -> _status.value = message }
    }

    internal fun registerPublisher(
        publisher: (Context, WatchPlayerConfig, (String) -> Unit) -> Unit,
    ) {
        this.publisher = publisher
    }

    /** Asks the bridge (when present) for the watch's current now-playing state. */
    fun refreshNowPlaying(context: Context) {
        ensureInitialized()
        nowPlayingFetcher?.invoke(context) { info -> _nowPlaying.value = info }
    }

    internal fun registerNowPlayingFetcher(
        fetcher: (Context, (NowPlayingInfo?) -> Unit) -> Unit,
    ) {
        this.nowPlayingFetcher = fetcher
    }

    internal fun registerNodeFetcher(
        fetcher: (Context, (List<ConnectedDevice>) -> Unit) -> Unit,
    ) {
        this.nodeFetcher = fetcher
    }

    private fun ensureInitialized() {
        if (initialized) return
        initialized = true
        runCatching {
            Class.forName("moe.rukamori.archivetune.wear.WatchPlayerConfigBridge")
                .getMethod("register")
                .invoke(null)
            Log.d(TAG, "bridge registered")
        }.onFailure { Log.w(TAG, "bridge registration failed", it) }
    }
}
