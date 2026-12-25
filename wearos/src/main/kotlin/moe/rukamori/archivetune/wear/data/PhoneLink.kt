/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import moe.rukamori.archivetune.wear.BuildConfig
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.playback.Speaker

/**
 * Primary phone link maintaining live sync with JusPlayer mobile via Play
 * Services Wearable DataClient, MessageClient, and CapabilityClient.
 */
object PhoneLink :
    DataClient.OnDataChangedListener,
    MessageClient.OnMessageReceivedListener,
    CapabilityClient.OnCapabilityChangedListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connection = MutableStateFlow(ConnectionState.Connecting)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _nowPlaying = MutableStateFlow(NowPlayingState())
    val nowPlaying: StateFlow<NowPlayingState> = _nowPlaying.asStateFlow()

    private val _queue = MutableStateFlow<List<WearProtocol.QueueItem>>(emptyList())
    val queue: StateFlow<List<WearProtocol.QueueItem>> = _queue.asStateFlow()

    private val _outputs = MutableStateFlow<List<WearProtocol.OutputRoute>>(emptyList())
    val outputs: StateFlow<List<WearProtocol.OutputRoute>> = _outputs.asStateFlow()

    private var appContext: Context? = null
    private var listenersRegistered = false
    private var timeoutJob: Job? = null

    @Volatile
    private var phoneNodeId: String? = null

    @Volatile
    private var lastArtKey: String = ""

    @Volatile
    private var lastArtBitmap: Bitmap? = null

    @Volatile
    private var lastSeq: Long = -1L

    fun start(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (!listenersRegistered) {
            synchronized(this) {
                if (!listenersRegistered) {
                    runCatching {
                        Wearable.getDataClient(app).addListener(this)
                        Wearable.getMessageClient(app).addListener(this)
                        Wearable.getCapabilityClient(app)
                            .addListener(this, WearProtocol.CAPABILITY_PHONE)
                        listenersRegistered = true
                    }.onFailure {
                        _connection.value = ConnectionState.NoPhone
                    }
                }
            }
        }
        reconnect()
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        if (listenersRegistered) {
            synchronized(this) {
                if (listenersRegistered) {
                    runCatching { Wearable.getDataClient(app).removeListener(this) }
                    runCatching { Wearable.getMessageClient(app).removeListener(this) }
                    runCatching { Wearable.getCapabilityClient(app).removeListener(this) }
                    listenersRegistered = false
                }
            }
        }
    }

    fun reconnect() {
        val ctx = appContext ?: return
        _connection.value =
            if (phoneNodeId != null) ConnectionState.Connected else ConnectionState.Connecting
        timeoutJob?.cancel()
        timeoutJob =
            scope.launch {
                val capNodes =
                    runCatching {
                        Wearable.getCapabilityClient(ctx)
                            .getCapability(WearProtocol.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE)
                            .await()
                            .nodes
                            .toList()
                    }.getOrElse { emptyList() }
                val connected =
                    if (capNodes.isNotEmpty()) {
                        capNodes
                    } else {
                        runCatching { Wearable.getNodeClient(ctx).connectedNodes.await() }
                            .getOrElse { emptyList() }
                    }
                applyPhoneNodes(connected)
                loadInitialDataItem(ctx)
                if (phoneNodeId == null) {
                    delay(2500L)
                    if (phoneNodeId == null) {
                        _connection.value = ConnectionState.NoPhone
                    }
                } else {
                    sendCommand(WearProtocol.CMD_RESEND)
                }
            }
    }

    private fun applyPhoneNodes(nodes: List<Node>) {
        val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        phoneNodeId = node?.id
        _connection.value =
            if (node != null) {
                ConnectionState.Connected
            } else if (timeoutJob?.isActive == true) {
                ConnectionState.Connecting
            } else {
                ConnectionState.NoPhone
            }
    }

    private suspend fun loadInitialDataItem(context: Context) {
        runCatching {
            val items =
                Wearable.getDataClient(context)
                    .getDataItems(Uri.parse("wear://*${WearProtocol.PATH_NOW_PLAYING}"))
                    .await()
            try {
                for (item in items) {
                    applyDataItem(context, item)
                }
            } finally {
                items.release()
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val ctx = appContext ?: return
        try {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearProtocol.PATH_NOW_PLAYING
                ) {
                    applyDataItem(ctx, event.dataItem)
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    internal fun applyDataItem(
        context: Context,
        item: DataItem,
    ) {
        val map = DataMapItem.fromDataItem(item).dataMap
        val seq = map.getLong(WearProtocol.KEY_SEQ, 0L)
        if (seq > 0L && seq < lastSeq) return
        lastSeq = seq
        _connection.value = ConnectionState.Connected

        val mediaId = map.getString(WearProtocol.KEY_MEDIA_ID, "")
        val artKey = map.getString(WearProtocol.KEY_ART_KEY, "")
        val artAsset = map.getAsset(WearProtocol.KEY_ART)
        val cachedBmp =
            when {
                artKey.isBlank() -> {
                    lastArtKey = ""
                    lastArtBitmap = null
                    null
                }
                artKey == lastArtKey -> lastArtBitmap
                else -> lastArtBitmap
            }

        val state =
            NowPlayingState(
                mediaId = mediaId,
                title = map.getString(WearProtocol.KEY_TITLE, ""),
                artist = map.getString(WearProtocol.KEY_ARTIST, ""),
                album = map.getString(WearProtocol.KEY_ALBUM, ""),
                isPlaying = map.getBoolean(WearProtocol.KEY_IS_PLAYING, false),
                positionMs = map.getLong(WearProtocol.KEY_POSITION_MS, 0L),
                durationMs = map.getLong(WearProtocol.KEY_DURATION_MS, 0L),
                speed = map.getFloat(WearProtocol.KEY_SPEED, 1f).takeIf { it > 0f } ?: 1f,
                shuffleEnabled = map.getBoolean(WearProtocol.KEY_SHUFFLE, false),
                repeatMode = map.getInt(WearProtocol.KEY_REPEAT, WearProtocol.REPEAT_OFF),
                liked = map.getBoolean(WearProtocol.KEY_LIKED, false),
                volume = map.getFloat(WearProtocol.KEY_VOLUME, 0.8f).coerceIn(0f, 1f),
                outputName = map.getString(WearProtocol.KEY_OUTPUT, ""),
                outputType = map.getString(WearProtocol.KEY_OUTPUT_TYPE, WearProtocol.OUTPUT_PHONE_SPEAKER),
                watchOutputActive = map.getBoolean(WearProtocol.KEY_WATCH_OUTPUT, false),
                artwork = cachedBmp,
                artworkKey = artKey,
                receivedAtElapsedMs = SystemClock.elapsedRealtime(),
            )
        _nowPlaying.value = state

        if (artKey.isNotBlank() && artKey != lastArtKey && artAsset != null) {
            decodeArtworkAsync(context, artKey, artAsset)
        }
    }

    private fun decodeArtworkAsync(
        context: Context,
        artKey: String,
        asset: Asset,
    ) {
        scope.launch {
            val bmp =
                runCatching {
                    Wearable.getDataClient(context)
                        .getFdForAsset(asset)
                        .await()
                        .inputStream
                        .use { BitmapFactory.decodeStream(it) }
                }.getOrNull() ?: return@launch
            lastArtKey = artKey
            lastArtBitmap = bmp
            val cur = _nowPlaying.value
            if (cur.artworkKey == artKey) {
                _nowPlaying.value = cur.copy(artwork = bmp)
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        val ctx = appContext ?: return
        if (phoneNodeId == null) {
            phoneNodeId = event.sourceNodeId
            _connection.value = ConnectionState.Connected
        }
        when (event.path) {
            WearProtocol.PATH_QUEUE -> {
                _queue.value = WearProtocol.decodeQueue(event.data)
            }

            WearProtocol.PATH_OUTPUTS -> {
                _outputs.value = WearProtocol.decodeOutputs(event.data)
            }

            WearProtocol.PATH_SPEAKER -> {
                val msg = WearProtocol.decodeSpeakerMessage(event.data) ?: return
                Speaker.onSpeakerMessage(ctx, msg)
            }

            WearProtocol.PATH_WATCH -> {
                val ping = WearProtocol.decodeWatchPing(event.data) ?: return
                if (ping.first == WearProtocol.WATCH_PING) {
                    sendWatchPong(event.sourceNodeId)
                }
            }
        }
    }

    override fun onCapabilityChanged(info: com.google.android.gms.wearable.CapabilityInfo) {
        if (info.name == WearProtocol.CAPABILITY_PHONE) {
            applyPhoneNodes(info.nodes.toList())
        }
    }

    fun sendCommand(
        cmd: String,
        longArg: Long = 0L,
        floatArg: Float = 0f,
    ) {
        sendRaw(
            WearProtocol.PATH_CMD,
            WearProtocol.encodeCommand(cmd, longArg, floatArg),
        )
    }

    fun requestQueue() {
        sendRaw(WearProtocol.PATH_QUEUE_REQ, ByteArray(0))
    }

    fun requestOutputs() {
        sendRaw(WearProtocol.PATH_OUTPUTS_REQ, ByteArray(0))
    }

    fun selectOutput(routeId: String) {
        sendRaw(WearProtocol.PATH_OUTPUT_SELECT, routeId.encodeToByteArray())
    }

    fun sendSpeakerStatus(msg: WearProtocol.SpeakerMessage) {
        sendRaw(WearProtocol.PATH_SPEAKER, WearProtocol.encodeSpeakerMessage(msg))
    }

    fun sendWatchPong(targetNodeId: String? = phoneNodeId) {
        val ctx = appContext ?: return
        val node = targetNodeId ?: return
        val payload =
            WearProtocol.encodeWatchPing(
                action = WearProtocol.WATCH_PONG,
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong(),
            )
        scope.launch {
            runCatching { Wearable.getMessageClient(ctx).sendMessage(node, WearProtocol.PATH_WATCH, payload).await() }
        }
    }

    private fun sendRaw(
        path: String,
        payload: ByteArray,
    ) {
        val ctx = appContext ?: return
        scope.launch {
            val target =
                phoneNodeId ?: run {
                    val nodes = runCatching { Wearable.getNodeClient(ctx).connectedNodes.await() }.getOrElse { emptyList() }
                    val picked = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
                    phoneNodeId = picked?.id
                    picked?.id
                } ?: return@launch
            runCatching {
                Wearable.getMessageClient(ctx).sendMessage(target, path, payload).await()
            }
        }
    }
}
