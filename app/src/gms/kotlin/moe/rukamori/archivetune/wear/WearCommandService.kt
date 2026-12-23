/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import moe.rukamori.archivetune.BuildConfig

/**
 * Receives Wearable Data Layer wake-up messages from the watch even when the
 * phone UI is closed, forwarding commands and queries into [WearBridge].
 */
class WearCommandService : WearableListenerService() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEVICE != "mobile") {
            stopSelf()
            return
        }
        WearBridge.ensureInitialized(applicationContext)
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (BuildConfig.DEVICE != "mobile") return
        WearBridge.ensureInitialized(applicationContext)
        WearBridge.onMessageReceived(messageEvent.sourceNodeId, messageEvent.path, messageEvent.data)
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        if (BuildConfig.DEVICE != "mobile") return
        if (capabilityInfo.name == WearProtocol.CAPABILITY_WATCH) {
            WearBridge.refreshWatchOutput(applicationContext)
            WatchInstaller.refresh(applicationContext)
        }
    }
}
