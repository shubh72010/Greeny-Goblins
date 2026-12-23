/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import moe.rukamori.archivetune.wear.R
import moe.rukamori.archivetune.wear.WearActivity

/**
 * Keeps watch audio alive in background (for either Phone Speaker streaming or
 * Standalone Mode) and displays an [OngoingActivity] chip on the watch face.
 */
class WatchPlaybackService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (!shouldStayForeground()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val (title, subtitle) = currentNotificationText()
        val notification = buildOngoingNotification(title, subtitle)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        return START_STICKY
    }

    private fun currentNotificationText(): Pair<String, String> {
        val speaker = Speaker.state.value
        if (speaker.active) {
            return (speaker.title.ifBlank { getString(R.string.app_name) }) to speaker.artist
        }
        val standalone = StandaloneEngine.nowPlaying.value
        return (standalone.title.ifBlank { getString(R.string.app_name) }) to standalone.artist
    }

    private fun buildOngoingNotification(
        title: String,
        subtitle: String,
    ): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )

        val tapIntent =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, WearActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val builder =
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_small_notification)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(tapIntent)
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        runCatching {
            val status = Status.Builder().addTemplate(title).build()
            OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
                .setStaticIcon(R.drawable.ic_small_notification)
                .setTouchIntent(tapIntent)
                .setStatus(status)
                .build()
                .apply(applicationContext)
        }

        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "jusplayer_watch_playback"
        private const val NOTIFICATION_ID = 4101

        fun shouldStayForeground(): Boolean {
            val speaker = Speaker.state.value
            val standalone = StandaloneEngine.nowPlaying.value
            return speaker.active && (speaker.isPlaying || speaker.isBuffering) ||
                standalone.isPlaying || standalone.isBuffering
        }

        fun sync(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, WatchPlaybackService::class.java)
            if (shouldStayForeground()) {
                runCatching { ContextCompat.startForegroundService(app, intent) }
            } else {
                runCatching { app.stopService(intent) }
            }
        }
    }
}
