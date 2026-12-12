package moe.rukamori.archivetune.wear

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import moe.rukamori.archivetune.data.settings.AppSettings

/**
 * Receives the Svartifoss player config the phone publishes (Settings →
 * Watch player) and feeds it to AppSettings, which the player collects.
 */
class WatchPlayerConfigListener : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        Log.d(TAG, "onDataChanged: ${dataEvents.count} event(s)")
        for (event in dataEvents) {
            Log.d(TAG, "event type=${event.type} path=${event.dataItem.uri.path}")
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != WATCH_PLAYER_CONFIG_PATH) continue
            val bytes = event.dataItem.data ?: continue
            val json = runCatching {
                String(bytes, Charsets.UTF_8)
            }.getOrNull() ?: continue
            Log.d(TAG, "watch player config received")
            AppSettings.applyWatchPlayerConfig(applicationContext, json)
        }
    }

    private companion object {
        const val TAG = "WatchPlayerConfigListener"
    }
}
