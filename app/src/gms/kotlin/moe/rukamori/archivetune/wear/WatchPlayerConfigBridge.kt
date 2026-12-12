package moe.rukamori.archivetune.wear

import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

/**
 * GMS transport for WatchPlayerConfigSender: registers a publisher that
 * puts the config as a persistent, urgent DataItem for the watch's
 * WatchPlayerConfigListener. Invoked reflectively by the facade's init.
 */
object WatchPlayerConfigBridge {

    private const val TAG = "WatchPlayerCfg"

    @Volatile
    private var nowPlayingRegistered = false

    @JvmStatic
    fun register() {
        WatchPlayerConfigSender.registerNowPlayingFetcher { context, report ->
            val client = Wearable.getDataClient(context.applicationContext)
            if (!nowPlayingRegistered) {
                nowPlayingRegistered = true
                client.addListener { events ->
                    for (event in events) {
                        if (event.type != DataEvent.TYPE_CHANGED) continue
                        if (event.dataItem.uri.path != NOW_PLAYING_PATH) continue
                        val bytes = event.dataItem.data ?: continue
                        report(parseNowPlaying(String(bytes, Charsets.UTF_8)))
                    }
                }
            }
            runCatching {
                client.getDataItems(Uri.parse("wear://*$NOW_PLAYING_PATH"))
                    .addOnSuccessListener { items ->
                        val item = items.firstOrNull { it.uri.path == NOW_PLAYING_PATH }
                        val bytes = item?.data
                        report(if (bytes != null) parseNowPlaying(String(bytes, Charsets.UTF_8)) else null)
                        items.release()
                    }
                    .addOnFailureListener { report(null) }
            }.onFailure { report(null) }
        }

        WatchPlayerConfigSender.registerNodeFetcher { context, report ->
            runCatching {
                Wearable.getNodeClient(context.applicationContext)
                    .connectedNodes
                    .addOnSuccessListener { nodes ->
                        report(nodes.map { ConnectedDevice(it.displayName, it.isNearby) })
                    }
                    .addOnFailureListener { report(emptyList()) }
            }.onFailure { report(emptyList()) }
        }

        WatchPlayerConfigSender.registerPublisher { context, config, report ->
            runCatching {
                val request = PutDataRequest.create(WATCH_PLAYER_CONFIG_PATH).apply {
                    data = config.toJson().toByteArray(Charsets.UTF_8)
                }.setUrgent()
                Log.d(TAG, "putDataItem: ${WATCH_PLAYER_CONFIG_PATH}")
                Wearable.getDataClient(context.applicationContext)
                    .putDataItem(request)
                    .addOnSuccessListener {
                        Log.d(TAG, "putDataItem success")
                        report("Sent — applies on your paired watch when connected.")
                    }
                    .addOnFailureListener { error ->
                        Log.w(TAG, "putDataItem failed", error)
                        report("Couldn't send to watch: ${error.message ?: "unknown error"}")
                    }
            }.onFailure { error ->
                report("Couldn't send to watch: ${error.message ?: "unknown error"}")
            }
        }
    }

    private fun parseNowPlaying(json: String): NowPlayingInfo? = runCatching {
        val obj = JSONObject(json)
        val title = obj.optString("title")
        if (title.isBlank()) {
            null
        } else {
            NowPlayingInfo(
                title = title,
                artist = obj.optString("artist"),
                artworkUrl = obj.optString("artwork").takeIf { it.isNotBlank() },
                isPlaying = obj.optBoolean("playing"),
                positionMs = obj.optLong("position"),
                durationMs = obj.optLong("duration"),
            )
        }
    }.getOrNull()
}
