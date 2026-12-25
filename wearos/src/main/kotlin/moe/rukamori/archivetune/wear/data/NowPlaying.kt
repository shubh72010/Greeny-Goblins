/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear.data

import android.graphics.Bitmap
import android.os.SystemClock
import moe.rukamori.archivetune.wear.WearProtocol

enum class ConnectionState {
    Connecting,
    Connected,
    NoPhone,
}

enum class WearMode {
    PHONE_REMOTE,
    STANDALONE,
}

data class StandaloneTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val thumbnailUrl: String? = null,
)

data class NowPlayingState(
    val mediaId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = WearProtocol.REPEAT_OFF,
    val liked: Boolean = false,
    val volume: Float = 0.8f,
    val outputName: String = "",
    val outputType: String = WearProtocol.OUTPUT_PHONE_SPEAKER,
    val watchOutputActive: Boolean = false,
    val artwork: Bitmap? = null,
    val artworkKey: String = "",
    val receivedAtElapsedMs: Long = SystemClock.elapsedRealtime(),
    val isBuffering: Boolean = false,
) {
    val hasTrack: Boolean get() = mediaId.isNotBlank() || title.isNotBlank()

    fun estimatedPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying) return positionMs.coerceIn(0L, durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)
        val delta = (nowElapsedMs - receivedAtElapsedMs).coerceAtLeast(0L)
        val advanced = positionMs + (delta * speed.coerceAtLeast(0.25f)).toLong()
        return if (durationMs > 0L) advanced.coerceIn(0L, durationMs) else advanced.coerceAtLeast(0L)
    }

    fun progressFraction(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Float {
        if (durationMs <= 0L) return 0f
        return (estimatedPositionMs(nowElapsedMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}
