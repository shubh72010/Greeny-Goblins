/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import moe.rukamori.archivetune.BuildConfig
import timber.log.Timber
import java.io.DataOutputStream

/**
 * Discovers paired Wear OS watches, opens the watch companion listing on Play
 * Store via [RemoteActivityHelper], and pushes APK files over a Wearable
 * ChannelClient stream when sideloading a companion build directly.
 */
object WatchInstaller {
    private const val TAG = "WatchInstaller"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _watches = MutableStateFlow<List<WatchEntry>>(emptyList())
    val watches: StateFlow<List<WatchEntry>> = _watches.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _update = MutableStateFlow<WatchUpdateState>(WatchUpdateState.Idle)
    val update: StateFlow<WatchUpdateState> = _update.asStateFlow()

    fun available(context: Context): Boolean {
        if (BuildConfig.DEVICE != "mobile") return false
        return runCatching {
            Wearable.getNodeClient(context.applicationContext)
            true
        }.getOrDefault(false)
    }

    fun refresh(context: Context) {
        if (!available(context)) return
        val app = context.applicationContext
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        scope.launch {
            try {
                val connected =
                    runCatching { Wearable.getNodeClient(app).connectedNodes.await() }
                        .getOrElse { emptyList() }
                val capNodes =
                    runCatching {
                        Wearable.getCapabilityClient(app)
                            .getCapability(WearProtocol.CAPABILITY_WATCH, CapabilityClient.FILTER_ALL)
                            .await()
                            .nodes
                            .map { it.id }
                            .toSet()
                    }.getOrElse { emptySet() }

                val previousById = _watches.value.associateBy { it.nodeId }
                val entries =
                    connected.map { node ->
                        val prev = previousById[node.id]
                        WatchEntry(
                            nodeId = node.id,
                            name = node.displayName,
                            isNearby = node.isNearby,
                            appInstalled = (node.id in capNodes) || (prev?.appInstalled == true),
                            versionName = prev?.versionName.orEmpty(),
                            versionCode = prev?.versionCode ?: 0L,
                        )
                    }
                _watches.value = entries

                val msgClient = Wearable.getMessageClient(app)
                val pingPayload = WearProtocol.encodeWatchPing(WearProtocol.WATCH_PING)
                for (entry in entries) {
                    runCatching {
                        msgClient.sendMessage(entry.nodeId, WearProtocol.PATH_WATCH, pingPayload).await()
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    internal fun onWatchPong(
        nodeId: String,
        versionName: String,
        versionCode: Long,
    ) {
        _watches.update { current ->
            current.map { entry ->
                if (entry.nodeId == nodeId) {
                    entry.copy(
                        appInstalled = true,
                        versionName = versionName,
                        versionCode = versionCode,
                    )
                } else {
                    entry
                }
            }
        }
    }

    fun openOnWatch(
        context: Context,
        nodeId: String,
    ) {
        if (!available(context)) return
        val app = context.applicationContext
        scope.launch {
            runCatching {
                Wearable.getMessageClient(app).sendMessage(
                    nodeId,
                    WearProtocol.PATH_WATCH,
                    WearProtocol.encodeWatchPing(WearProtocol.WATCH_OPEN_UPDATE),
                ).await()
            }.onFailure {
                Timber.tag(TAG).d(it, "Failed waking watch %s", nodeId)
            }
        }
    }

    fun openPlayStoreOnWatch(
        context: Context,
        nodeId: String,
    ) {
        if (!available(context)) return
        val app = context.applicationContext
        val marketIntent =
            Intent(Intent.ACTION_VIEW)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setData(Uri.parse("market://details?id=${app.packageName}"))
        scope.launch {
            runCatching {
                RemoteActivityHelper(app).startRemoteActivity(marketIntent, nodeId).await()
            }.onFailure {
                Timber.tag(TAG).w(it, "RemoteActivityHelper failed for %s", nodeId)
            }
        }
    }

    fun sendApkToWatch(
        context: Context,
        nodeId: String,
        apkUri: Uri,
    ) {
        if (!available(context)) return
        val app = context.applicationContext
        _update.value = WatchUpdateState.Transferring(0)
        scope.launch {
            val channelClient = Wearable.getChannelClient(app)
            var channel: com.google.android.gms.wearable.ChannelClient.Channel? = null
            try {
                val totalBytes =
                    app.contentResolver.openAssetFileDescriptor(apkUri, "r")?.use { it.length } ?: -1L
                val opened = channelClient.openChannel(nodeId, WearProtocol.CHANNEL_APK).await()
                channel = opened
                val out = channelClient.getOutputStream(opened).await()
                app.contentResolver.openInputStream(apkUri)?.use { input ->
                    val dataOut = DataOutputStream(out)
                    dataOut.writeLong(totalBytes)
                    val buf = ByteArray(16 * 1024)
                    var sent = 0L
                    var lastPct = -1
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        dataOut.write(buf, 0, read)
                        sent += read
                        if (totalBytes > 0L) {
                            val pct = ((sent * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                _update.value = WatchUpdateState.Transferring(pct)
                            }
                        }
                    }
                    dataOut.flush()
                } ?: throw IllegalStateException("Unable to read selected APK")
                _update.value = WatchUpdateState.Sent
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "APK push to watch failed")
                _update.value = WatchUpdateState.Error(e.message ?: "Transfer failed")
            } finally {
                if (channel != null) {
                    runCatching { channelClient.close(channel).await() }
                }
            }
        }
    }

    fun resetUpdateState() {
        _update.value = WatchUpdateState.Idle
    }
}
