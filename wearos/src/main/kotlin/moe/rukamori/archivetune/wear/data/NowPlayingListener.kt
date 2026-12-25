/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import moe.rukamori.archivetune.wear.R
import moe.rukamori.archivetune.wear.WearActivity
import moe.rukamori.archivetune.wear.WearProtocol
import moe.rukamori.archivetune.wear.playback.Speaker
import moe.rukamori.archivetune.wear.playback.WatchPlaybackService
import java.io.DataInputStream
import java.io.File

/**
 * Receives background Data Layer updates, ping probes, Watch Speaker audio
 * channels, and phone-pushed APK updates even when [WearActivity] is closed.
 */
class NowPlayingListener : WearableListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearProtocol.PATH_NOW_PLAYING
                ) {
                    PhoneLink.applyDataItem(applicationContext, event.dataItem)
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WearProtocol.PATH_SPEAKER -> {
                val msg = WearProtocol.decodeSpeakerMessage(messageEvent.data) ?: return
                Speaker.onSpeakerMessage(applicationContext, msg)
                WatchPlaybackService.sync(applicationContext)
            }

            WearProtocol.PATH_WATCH -> {
                val ping = WearProtocol.decodeWatchPing(messageEvent.data) ?: return
                when (ping.first) {
                    WearProtocol.WATCH_PING -> PhoneLink.sendWatchPong(messageEvent.sourceNodeId)
                    WearProtocol.WATCH_OPEN_UPDATE -> {
                        val intent =
                            Intent(applicationContext, WearActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        runCatching { startActivity(intent) }
                    }
                }
            }
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        when (channel.path) {
            WearProtocol.CHANNEL_STREAM -> Speaker.onChannelOpened(applicationContext, channel)
            WearProtocol.CHANNEL_APK -> receiveApkUpdate(applicationContext, channel)
        }
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        if (capabilityInfo.name == WearProtocol.CAPABILITY_PHONE) {
            PhoneLink.start(applicationContext)
        }
    }

    private fun receiveApkUpdate(
        context: Context,
        channel: ChannelClient.Channel,
    ) {
        serviceScope.launch {
            val channelClient = Wearable.getChannelClient(context)
            try {
                val input = channelClient.getInputStream(channel).await()
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(dir, "jusplayer-watch-update.apk")
                input.use { raw ->
                    val dataIn = DataInputStream(raw)
                    runCatching { dataIn.readLong() } // expected length header
                    apkFile.outputStream().use { out ->
                        raw.copyTo(out, bufferSize = 16 * 1024)
                    }
                }
                showUpdateNotification(context, apkFile)
            } catch (_: Exception) {
            } finally {
                runCatching { channelClient.close(channel).await() }
            }
        }
    }

    private fun showUpdateNotification(
        context: Context,
        apkFile: File,
    ) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channelId = "jusplayer_watch_updates"
        val channel =
            NotificationChannel(
                channelId,
                context.getString(R.string.update_channel),
                NotificationManager.IMPORTANCE_HIGH,
            )
        nm.createNotificationChannel(channel)

        val uri =
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.wearprovider",
                apkFile,
            )
        val installIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        val pi =
            PendingIntent.getActivity(
                context,
                1001,
                installIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val notification =
            NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_small_notification)
                .setContentTitle(context.getString(R.string.update_ready))
                .setContentText(context.getString(R.string.update_tap))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()

        nm.notify(1002, notification)
    }
}
