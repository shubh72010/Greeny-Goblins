// Ported from BitChord for Wear OS (https://github.com/kushagrasinghx/BitChord) — GPL-3.0.
// The fields are theirs; the DataMap (phone) parsing is not ported — JusPlayer builds
// these locally from its own player, the way the TV port builds its PlayerState.
package moe.rukamori.archivetune.ui.wear.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap

/** What the watch player shows. Built from the local [moe.rukamori.archivetune.playback.PlayerState]. */
@Immutable
data class NowPlaying(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val playing: Boolean,
    val advancing: Boolean,
    val positionMs: Long,
    val positionAt: Long,
    val durationMs: Long,
    val speed: Float,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val liked: Boolean,
    /** The phone player's own rule: signed in, and not a local file. */
    val canLike: Boolean,
    val shuffle: Boolean,
    val repeatMode: Int,
    val colors: List<Color>,
    val artId: String?,
) {
    /** Where the playhead is now, run on from the last reading while it is moving. */
    fun positionAt(wallMs: Long): Long {
        if (!advancing || durationMs <= 0L) return positionMs
        val ran = ((wallMs - positionAt).coerceAtLeast(0L) * speed).toLong()
        return (positionMs + ran).coerceAtMost(durationMs)
    }

    fun progressAt(wallMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionAt(wallMs).toFloat() / durationMs).coerceIn(0f, 1f)
}

/** The watch's media volume, in its own steps. */
@Immutable
data class Volume(val level: Int, val max: Int) {
    val fraction: Float get() = if (max <= 0) 0f else level.toFloat() / max
}

@Immutable
data class QueueRow(
    val index: Int,
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
)

@Immutable
data class Queue(val rows: List<QueueRow>, val currentIndex: Int, val mediaId: String)
