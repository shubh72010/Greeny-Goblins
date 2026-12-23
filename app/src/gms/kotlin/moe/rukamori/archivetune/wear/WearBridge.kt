/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.playback.MusicService
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Play Services Wearable bridge running in the GMS mobile build.
 * Streams live playback state + artwork to paired watches, handles remote
 * transport/queue/output commands, and streams decoded track audio over a
 * Wear Data Layer ChannelClient when "This watch" output is active.
 */
object WearBridge {
    private const val TAG = "WearBridge"
    private const val MAX_ARTWORK_PX = 256
    private const val STREAM_BUFFER_BYTES = 16 * 1024

    val available: Boolean get() = BuildConfig.DEVICE == "mobile"

    private val _watchSession = MutableStateFlow(false)
    val watchSession: StateFlow<Boolean> = _watchSession.asStateFlow()

    private val _watchOutput = MutableStateFlow(WatchOutputState(available = available))
    val watchOutput: StateFlow<WatchOutputState> = _watchOutput.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null
    private var serviceRef: WeakReference<MusicService>? = null
    private var listenersRegistered = false
    private val publishSeq = AtomicLong(0L)
    private val streamGen = AtomicLong(0L)
    private var streamJob: Job? = null
    private var publishJob: Job? = null
    private var lastQueuedSnapshot: WearPlaybackSnapshot? = null

    @Volatile
    private var activeWatchNodeId: String? = null

    @Volatile
    private var lastArtKey: String? = null

    @Volatile
    private var lastArtBytes: ByteArray? = null

    private val artHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val capabilityListener =
        CapabilityClient.OnCapabilityChangedListener { info ->
            updateConnectedNodes(info.nodes.toList())
        }

    private val messageListener =
        MessageClient.OnMessageReceivedListener { event ->
            onMessageReceived(event.sourceNodeId, event.path, event.data)
        }

    fun ensureInitialized(context: Context) {
        if (!available) return
        val app = context.applicationContext
        if (appContext == null) {
            appContext = app
        }
        if (!listenersRegistered) {
            synchronized(this) {
                if (!listenersRegistered) {
                    runCatching {
                        Wearable.getCapabilityClient(app)
                            .addListener(capabilityListener, WearProtocol.CAPABILITY_WATCH)
                        Wearable.getMessageClient(app).addListener(messageListener)
                        listenersRegistered = true
                    }.onFailure {
                        Timber.tag(TAG).d(it, "Wearable API unavailable on device")
                    }
                }
            }
        }
        refreshWatchOutput(app)
    }

    fun attachService(service: MusicService) {
        if (!available) return
        ensureInitialized(service)
        serviceRef = WeakReference(service)
        scope.launch {
            val snapshot = withContext(Dispatchers.Main) { service.wearSnapshotState() }
            onPlaybackStateChanged(snapshot)
        }
    }

    fun detachService(service: MusicService) {
        if (!available) return
        if (serviceRef?.get() === service) {
            stopWatchSpeakerInternal(notifyWatch = true, resumePhonePlayback = false)
            serviceRef = null
            publishSnapshotDataItem(null)
        }
    }

    fun refreshWatchOutput(context: Context) {
        if (!available) return
        val app = context.applicationContext
        appContext = app
        scope.launch {
            val nodes =
                runCatching {
                    val cap =
                        Wearable.getCapabilityClient(app)
                            .getCapability(WearProtocol.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE)
                            .await()
                    cap.nodes.toList()
                }.getOrElse { emptyList() }
            val fallbackNodes =
                if (nodes.isNotEmpty()) {
                    nodes
                } else {
                    runCatching { Wearable.getNodeClient(app).connectedNodes.await() }.getOrElse { emptyList() }
                }
            updateConnectedNodes(fallbackNodes)
        }
    }

    private fun updateConnectedNodes(nodes: List<Node>) {
        val preferred = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        activeWatchNodeId = preferred?.id
        val connected = preferred != null
        _watchSession.value = connected || _watchOutput.value.active
        _watchOutput.update { prev ->
            val stillActive = prev.active && connected
            prev.copy(
                available = available,
                connected = connected,
                active = stillActive,
                transferring = if (stillActive) prev.transferring else false,
                watchName = preferred?.displayName.orEmpty(),
            )
        }
    }

    fun onPlaybackStateChanged(snapshot: WearPlaybackSnapshot?) {
        if (!available) return
        val ctx = appContext ?: return
        ensureInitialized(ctx)
        lastQueuedSnapshot = snapshot
        publishJob?.cancel()
        publishJob =
            scope.launch {
                publishSnapshotDataItem(snapshot)
            }
    }

    fun onQueueChanged() {
        if (!available) return
        val nodeId = activeWatchNodeId ?: return
        val ctx = appContext ?: return
        val service = serviceRef?.get() ?: return
        scope.launch {
            val items = withContext(Dispatchers.Main) { service.wearSnapshotQueue() }
            sendMessage(ctx, nodeId, WearProtocol.PATH_QUEUE, WearProtocol.encodeQueue(items))
        }
    }

    fun onOutputsChanged() {
        if (!available) return
        val nodeId = activeWatchNodeId ?: return
        val ctx = appContext ?: return
        val service = serviceRef?.get() ?: return
        scope.launch {
            val routes = withContext(Dispatchers.Main) { service.wearSnapshotOutputs() }
            sendMessage(ctx, nodeId, WearProtocol.PATH_OUTPUTS, WearProtocol.encodeOutputs(routes))
        }
    }

    fun onMessageReceived(
        sourceNodeId: String,
        path: String,
        data: ByteArray,
    ) {
        if (!available) return
        if (activeWatchNodeId == null) {
            activeWatchNodeId = sourceNodeId
            _watchSession.value = true
            _watchOutput.update { it.copy(available = true, connected = true) }
        }
        when (path) {
            WearProtocol.PATH_CMD -> {
                val cmd = WearProtocol.decodeCommand(data) ?: return
                handlePlaybackCommand(sourceNodeId, cmd)
            }

            WearProtocol.PATH_QUEUE_REQ -> sendQueueToWatch(sourceNodeId)

            WearProtocol.PATH_OUTPUTS_REQ -> sendOutputsToWatch(sourceNodeId)

            WearProtocol.PATH_OUTPUT_SELECT -> {
                val routeId = data.decodeToString()
                scope.launch {
                    val service = serviceRef?.get() ?: return@launch
                    withContext(Dispatchers.Main) {
                        service.wearSelectOutput(routeId)
                    }
                    onPlaybackStateChanged(withContext(Dispatchers.Main) { service.wearSnapshotState() })
                    sendOutputsToWatch(sourceNodeId)
                }
            }

            WearProtocol.PATH_SPEAKER -> {
                val msg = WearProtocol.decodeSpeakerMessage(data) ?: return
                handleSpeakerMessage(msg)
            }

            WearProtocol.PATH_WATCH -> {
                val ping = WearProtocol.decodeWatchPing(data) ?: return
                if (ping.first == WearProtocol.WATCH_PING) {
                    val ctx = appContext ?: return
                    scope.launch {
                        val pong =
                            WearProtocol.encodeWatchPing(
                                action = WearProtocol.WATCH_PONG,
                                versionName = BuildConfig.VERSION_NAME,
                                versionCode = BuildConfig.VERSION_CODE.toLong(),
                            )
                        sendMessage(ctx, sourceNodeId, WearProtocol.PATH_WATCH, pong)
                    }
                    WatchInstaller.onWatchPong(sourceNodeId, ping.second, ping.third)
                }
            }
        }
    }

    private fun handlePlaybackCommand(
        sourceNodeId: String,
        command: WearProtocol.Command,
    ) {
        val ctx = appContext ?: return
        val service = serviceRef?.get()
        if (service == null) {
            if (command.cmd == WearProtocol.CMD_TOGGLE || command.cmd == WearProtocol.CMD_PLAY) {
                runCatching {
                    ContextCompat.startForegroundService(
                        ctx,
                        Intent(ctx, MusicService::class.java).apply {
                            action = "moe.rukamori.archivetune.WIDGET_PLAY_PAUSE"
                        },
                    )
                }
            } else if (command.cmd == WearProtocol.CMD_RESEND) {
                publishSnapshotDataItem(lastQueuedSnapshot)
            }
            return
        }

        scope.launch {
            when (command.cmd) {
                WearProtocol.CMD_PLAY -> withContext(Dispatchers.Main) { service.wearPlay() }
                WearProtocol.CMD_PAUSE -> withContext(Dispatchers.Main) { service.wearPause() }
                WearProtocol.CMD_TOGGLE -> withContext(Dispatchers.Main) { service.wearTogglePlayPause() }
                WearProtocol.CMD_NEXT -> withContext(Dispatchers.Main) { service.wearNext() }
                WearProtocol.CMD_PREV -> withContext(Dispatchers.Main) { service.wearPrevious() }
                WearProtocol.CMD_SEEK -> withContext(Dispatchers.Main) { service.wearSeekTo(command.longArg) }
                WearProtocol.CMD_PLAY_INDEX -> withContext(Dispatchers.Main) { service.wearPlayQueueIndex(command.longArg.toInt()) }
                WearProtocol.CMD_SHUFFLE -> withContext(Dispatchers.Main) { service.wearToggleShuffle() }
                WearProtocol.CMD_REPEAT -> withContext(Dispatchers.Main) { service.wearCycleRepeatMode() }
                WearProtocol.CMD_LIKE -> withContext(Dispatchers.Main) { service.wearToggleLike() }
                WearProtocol.CMD_VOLUME -> withContext(Dispatchers.Main) { service.wearSetVolume(command.floatArg) }
                WearProtocol.CMD_RESEND -> {
                    val snap = withContext(Dispatchers.Main) { service.wearSnapshotState() }
                    publishSnapshotDataItem(snap)
                    sendQueueToWatch(sourceNodeId)
                    sendOutputsToWatch(sourceNodeId)
                    return@launch
                }
            }
            val updated = withContext(Dispatchers.Main) { service.wearSnapshotState() }
            onPlaybackStateChanged(updated)
        }
    }

    private fun handleSpeakerMessage(msg: WearProtocol.SpeakerMessage) {
        when (msg.action) {
            WearProtocol.SPEAKER_SELECT -> selectWatchOutput()
            WearProtocol.SPEAKER_DESELECT -> leaveWatchOutput(resumePhonePlayback = true)
            WearProtocol.SPEAKER_PLAYING -> {
                _watchOutput.update {
                    it.copy(
                        watchIsPlaying = msg.playWhenReady,
                        watchPositionMs = msg.positionMs.coerceAtLeast(0L),
                    )
                }
                val service = serviceRef?.get() ?: return
                scope.launch {
                    val snap = withContext(Dispatchers.Main) { service.wearSnapshotState() }
                    onPlaybackStateChanged(snap)
                }
            }

            WearProtocol.SPEAKER_ENDED -> {
                val service = serviceRef?.get() ?: return
                if (!_watchOutput.value.active) return
                scope.launch {
                    val hasNext =
                        withContext(Dispatchers.Main) {
                            service.wearAdvanceFromWatchEnd()
                        }
                    if (hasNext) {
                        streamCurrentToWatch(playWhenReady = true, startPositionMs = 0L)
                    } else {
                        _watchOutput.update { it.copy(watchIsPlaying = false) }
                        val snap = withContext(Dispatchers.Main) { service.wearSnapshotState() }
                        onPlaybackStateChanged(snap)
                    }
                }
            }
        }
    }

    fun selectWatchOutput() {
        if (!available) return
        val ctx = appContext ?: return
        val service = serviceRef?.get() ?: return
        val nodeId = activeWatchNodeId
        if (nodeId == null) {
            refreshWatchOutput(ctx)
            return
        }
        scope.launch {
            val (startPos, shouldPlay) =
                withContext(Dispatchers.Main) {
                    val pos = service.player.currentPosition.coerceAtLeast(0L)
                    val playing = service.player.isPlaying || service.player.playWhenReady
                    if (service.player.isPlaying) service.player.pause()
                    pos to playing
                }
            _watchSession.value = true
            _watchOutput.update {
                it.copy(
                    connected = true,
                    active = true,
                    watchIsPlaying = shouldPlay,
                    watchPositionMs = startPos,
                )
            }
            streamCurrentToWatch(playWhenReady = shouldPlay, startPositionMs = startPos)
        }
    }

    fun leaveWatchOutput(resumePhonePlayback: Boolean = true) {
        if (!available) return
        val resumePos = _watchOutput.value.watchPositionMs
        val wasPlaying = _watchOutput.value.watchIsPlaying
        stopWatchSpeakerInternal(notifyWatch = true, resumePhonePlayback = false)
        val service = serviceRef?.get() ?: return
        scope.launch {
            withContext(Dispatchers.Main) {
                if (resumePos > 0L && resumePos < (service.player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)) {
                    service.player.seekTo(resumePos)
                }
                if (resumePhonePlayback && wasPlaying) {
                    if (service.player.playbackState == androidx.media3.common.Player.STATE_IDLE) {
                        service.player.prepare()
                    }
                    service.player.play()
                }
            }
            val snap = withContext(Dispatchers.Main) { service.wearSnapshotState() }
            onPlaybackStateChanged(snap)
        }
    }

    fun toggleWatchSpeakerPlayPause() {
        if (!available || !_watchOutput.value.active) return
        val ctx = appContext ?: return
        val nodeId = activeWatchNodeId ?: return
        val nextPlay = !_watchOutput.value.watchIsPlaying
        _watchOutput.update { it.copy(watchIsPlaying = nextPlay) }
        val action = if (nextPlay) WearProtocol.SPEAKER_RESUME else WearProtocol.SPEAKER_PAUSE
        scope.launch {
            sendMessage(
                ctx,
                nodeId,
                WearProtocol.PATH_SPEAKER,
                WearProtocol.encodeSpeakerMessage(
                    WearProtocol.SpeakerMessage(
                        action = action,
                        volume = _watchOutput.value.watchVolume,
                    ),
                ),
            )
            val snap = serviceRef?.get()?.let { withContext(Dispatchers.Main) { it.wearSnapshotState() } }
            onPlaybackStateChanged(snap)
        }
    }

    fun seekWatchSpeaker(positionMs: Long) {
        if (!available || !_watchOutput.value.active) return
        _watchOutput.update { it.copy(watchPositionMs = positionMs.coerceAtLeast(0L)) }
        streamCurrentToWatch(
            playWhenReady = _watchOutput.value.watchIsPlaying,
            startPositionMs = positionMs.coerceAtLeast(0L),
        )
    }

    fun streamCurrentToWatch(
        playWhenReady: Boolean = true,
        startPositionMs: Long = 0L,
    ) {
        if (!available || !_watchOutput.value.active) return
        val ctx = appContext ?: return
        val nodeId = activeWatchNodeId ?: return
        val service = serviceRef?.get() ?: return
        val gen = streamGen.incrementAndGet()
        streamJob?.cancel()
        streamJob =
            scope.launch {
                val trackInfo =
                    withContext(Dispatchers.Main) {
                        val snap = service.wearSnapshotState()
                        val currentItem = service.player.currentMediaItem
                        val meta = service.currentMediaMetadata.value
                        val mediaId = snap?.mediaId ?: meta?.id ?: currentItem?.mediaId.orEmpty()
                        val title =
                            snap?.title
                                ?: meta?.title
                                ?: currentItem?.mediaMetadata?.title?.toString().orEmpty()
                        val artist =
                            snap?.artist
                                ?: meta?.artists?.joinToString { it.name }
                                ?: currentItem?.mediaMetadata?.artist?.toString().orEmpty()
                        val dur =
                            snap?.durationMs
                                ?: ((meta?.duration ?: 0).coerceAtLeast(0) * 1000L)
                        val uri = currentItem?.localConfiguration?.uri ?: mediaId.toUri()
                        listOf(mediaId, title, artist, dur.toString(), uri.toString())
                    }
                val mediaId = trackInfo[0]
                if (mediaId.isBlank()) return@launch
                val title = trackInfo[1]
                val artist = trackInfo[2]
                val durationMs = trackInfo[3].toLongOrNull() ?: 0L
                val uri = trackInfo[4].toUri()

                _watchOutput.update {
                    it.copy(
                        transferring = true,
                        watchIsPlaying = playWhenReady,
                        watchPositionMs = startPositionMs,
                    )
                }
                val updatedSnap = withContext(Dispatchers.Main) { service.wearSnapshotState() }
                onPlaybackStateChanged(updatedSnap)

                val startMsg =
                    WearProtocol.encodeSpeakerMessage(
                        WearProtocol.SpeakerMessage(
                            action = WearProtocol.SPEAKER_START,
                            mediaId = mediaId,
                            title = title,
                            artist = artist,
                            mimeType = "audio/mp4",
                            positionMs = startPositionMs,
                            durationMs = durationMs,
                            playWhenReady = playWhenReady,
                            volume = _watchOutput.value.watchVolume,
                        ),
                    )
                sendMessage(ctx, nodeId, WearProtocol.PATH_SPEAKER, startMsg)

                val channelClient = Wearable.getChannelClient(ctx)
                val channel =
                    runCatching { channelClient.openChannel(nodeId, WearProtocol.CHANNEL_STREAM).await() }
                        .onFailure { Timber.tag(TAG).w(it, "Failed to open wear audio channel") }
                        .getOrNull()
                if (channel == null) {
                    _watchOutput.update { it.copy(transferring = false) }
                    return@launch
                }

                try {
                    val out = channelClient.getOutputStream(channel).await()
                    service.wearStreamMediaToOutput(
                        mediaId = mediaId,
                        uri = uri,
                        outputStream = out,
                        bufferSize = STREAM_BUFFER_BYTES,
                        isCancelled = { !isActive || streamGen.get() != gen || !_watchOutput.value.active },
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "Failed streaming track %s to watch", mediaId)
                } finally {
                    runCatching { channelClient.close(channel).await() }
                    if (streamGen.get() == gen) {
                        _watchOutput.update { it.copy(transferring = false) }
                    }
                }
            }
    }

    fun setWatchVolume(fraction: Float) {
        if (!available) return
        val clamped = fraction.coerceIn(0f, 1f)
        _watchOutput.update { it.copy(watchVolume = clamped) }
        val ctx = appContext ?: return
        val nodeId = activeWatchNodeId ?: return
        scope.launch {
            sendMessage(
                ctx,
                nodeId,
                WearProtocol.PATH_SPEAKER,
                WearProtocol.encodeSpeakerMessage(
                    WearProtocol.SpeakerMessage(
                        action = WearProtocol.SPEAKER_VOL,
                        volume = clamped,
                    ),
                ),
            )
            val snap = serviceRef?.get()?.let { withContext(Dispatchers.Main) { it.wearSnapshotState() } }
            onPlaybackStateChanged(snap)
        }
    }

    private fun stopWatchSpeakerInternal(
        notifyWatch: Boolean,
        @Suppress("UNUSED_PARAMETER") resumePhonePlayback: Boolean,
    ) {
        streamGen.incrementAndGet()
        streamJob?.cancel()
        streamJob = null
        val wasActive = _watchOutput.value.active
        _watchOutput.update {
            it.copy(
                active = false,
                transferring = false,
                watchIsPlaying = false,
            )
        }
        _watchSession.value = _watchOutput.value.connected
        if (notifyWatch && wasActive) {
            val ctx = appContext
            val nodeId = activeWatchNodeId
            if (ctx != null && nodeId != null) {
                scope.launch {
                    sendMessage(
                        ctx,
                        nodeId,
                        WearProtocol.PATH_SPEAKER,
                        WearProtocol.encodeSpeakerMessage(
                            WearProtocol.SpeakerMessage(action = WearProtocol.SPEAKER_STOP),
                        ),
                    )
                }
            }
        }
    }

    private fun sendQueueToWatch(nodeId: String) {
        val ctx = appContext ?: return
        val service = serviceRef?.get() ?: return
        scope.launch {
            val items = withContext(Dispatchers.Main) { service.wearSnapshotQueue() }
            sendMessage(ctx, nodeId, WearProtocol.PATH_QUEUE, WearProtocol.encodeQueue(items))
        }
    }

    private fun sendOutputsToWatch(nodeId: String) {
        val ctx = appContext ?: return
        val service = serviceRef?.get() ?: return
        scope.launch {
            val routes = withContext(Dispatchers.Main) { service.wearSnapshotOutputs() }
            sendMessage(ctx, nodeId, WearProtocol.PATH_OUTPUTS, WearProtocol.encodeOutputs(routes))
        }
    }

    private fun publishSnapshotDataItem(snapshot: WearPlaybackSnapshot?) {
        val ctx = appContext ?: return
        val req = PutDataMapRequest.create(WearProtocol.PATH_NOW_PLAYING)
        val map = req.dataMap
        map.putLong(WearProtocol.KEY_SEQ, publishSeq.incrementAndGet())
        map.putLong(WearProtocol.KEY_SENT_AT_MS, System.currentTimeMillis())

        if (snapshot == null || snapshot.mediaId.isBlank()) {
            map.putString(WearProtocol.KEY_MEDIA_ID, "")
            map.putString(WearProtocol.KEY_TITLE, "")
            map.putString(WearProtocol.KEY_ARTIST, "")
            map.putString(WearProtocol.KEY_ALBUM, "")
            map.putBoolean(WearProtocol.KEY_IS_PLAYING, false)
            map.putLong(WearProtocol.KEY_POSITION_MS, 0L)
            map.putLong(WearProtocol.KEY_DURATION_MS, 0L)
            map.putFloat(WearProtocol.KEY_SPEED, 1f)
            map.putBoolean(WearProtocol.KEY_SHUFFLE, false)
            map.putInt(WearProtocol.KEY_REPEAT, WearProtocol.REPEAT_OFF)
            map.putBoolean(WearProtocol.KEY_LIKED, false)
            map.putFloat(WearProtocol.KEY_VOLUME, 1f)
            map.putString(WearProtocol.KEY_OUTPUT, "")
            map.putString(WearProtocol.KEY_OUTPUT_TYPE, WearProtocol.OUTPUT_PHONE_SPEAKER)
            map.putBoolean(WearProtocol.KEY_WATCH_OUTPUT, false)
            map.putString(WearProtocol.KEY_ART_KEY, "")
            lastArtKey = null
            lastArtBytes = null
        } else {
            map.putString(WearProtocol.KEY_MEDIA_ID, snapshot.mediaId)
            map.putString(WearProtocol.KEY_TITLE, snapshot.title)
            map.putString(WearProtocol.KEY_ARTIST, snapshot.artist)
            map.putString(WearProtocol.KEY_ALBUM, snapshot.album)
            map.putBoolean(WearProtocol.KEY_IS_PLAYING, snapshot.isPlaying)
            map.putLong(WearProtocol.KEY_POSITION_MS, snapshot.positionMs)
            map.putLong(WearProtocol.KEY_DURATION_MS, snapshot.durationMs)
            map.putFloat(WearProtocol.KEY_SPEED, snapshot.speed)
            map.putBoolean(WearProtocol.KEY_SHUFFLE, snapshot.shuffleEnabled)
            map.putInt(WearProtocol.KEY_REPEAT, snapshot.repeatMode)
            map.putBoolean(WearProtocol.KEY_LIKED, snapshot.liked)
            map.putFloat(WearProtocol.KEY_VOLUME, snapshot.volume)
            map.putString(WearProtocol.KEY_OUTPUT, snapshot.outputName)
            map.putString(WearProtocol.KEY_OUTPUT_TYPE, snapshot.outputType)
            map.putBoolean(WearProtocol.KEY_WATCH_OUTPUT, snapshot.watchOutputActive)

            val artKey =
                snapshot.artworkUrl?.takeIf { it.isNotBlank() }?.let { "${snapshot.mediaId}|$it" }
            if (artKey == null) {
                lastArtKey = null
                lastArtBytes = null
                map.putString(WearProtocol.KEY_ART_KEY, "")
            } else {
                val bytes =
                    if (artKey == lastArtKey && lastArtBytes != null) {
                        lastArtBytes
                    } else {
                        fetchScaledArtworkBytes(snapshot.artworkUrl).also { fetched ->
                            lastArtKey = artKey
                            lastArtBytes = fetched
                        }
                    }
                map.putString(WearProtocol.KEY_ART_KEY, artKey)
                if (bytes != null && bytes.isNotEmpty()) {
                    map.putAsset(WearProtocol.KEY_ART, Asset.createFromBytes(bytes))
                }
            }
        }

        runCatching {
            Wearable.getDataClient(ctx)
                .putDataItem(req.asPutDataRequest().setUrgent())
        }.onFailure {
            Timber.tag(TAG).d(it, "putDataItem failed")
        }
    }

    private fun fetchScaledArtworkBytes(url: String): ByteArray? =
        runCatching {
            val req = Request.Builder().url(url).build()
            artHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body.bytes()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
                var sample = 1
                while ((bounds.outWidth / sample) > MAX_ARTWORK_PX * 2 ||
                    (bounds.outHeight / sample) > MAX_ARTWORK_PX * 2
                ) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts) ?: return@use null
                val scaled =
                    if (bmp.width > MAX_ARTWORK_PX || bmp.height > MAX_ARTWORK_PX) {
                        val ratio = MAX_ARTWORK_PX.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width * ratio).toInt().coerceAtLeast(1),
                            (bmp.height * ratio).toInt().coerceAtLeast(1),
                            true,
                        ).also { bmp.recycle() }
                    } else {
                        bmp
                    }
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                scaled.recycle()
                out.toByteArray()
            }
        }.getOrNull()

    private suspend fun sendMessage(
        context: Context,
        nodeId: String,
        path: String,
        data: ByteArray,
    ) {
        runCatching {
            Wearable.getMessageClient(context).sendMessage(nodeId, path, data).await()
        }.onFailure {
            Timber.tag(TAG).d(it, "sendMessage(%s) failed", path)
        }
    }
}
