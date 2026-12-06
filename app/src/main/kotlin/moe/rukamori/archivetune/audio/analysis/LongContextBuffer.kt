/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.audio.analysis

/**
 * Bounded accumulation of 16 kHz mono context for the single long-context
 * tempo/key pass at the 80% checkpoint.
 *
 * Resource guard, not a requirement: holds the most recent [maxSeconds] (120s
 * default) and slides off the oldest half when it fills, so a long track is
 * judged on what was just played rather than on its first two minutes.
 * Short tracks simply accumulate less. Transient: cleared per track, on seek,
 * and after finalization.
 * Max footprint at defaults: 120s × 16kHz × 2B ≈ 3.8 MB.
 *
 * Threading: fed from the tee handler, snapshotted from the analysis lane —
 * every access is synchronized (a plain `size` read raced with the copy and
 * could snapshot a half-written tail).
 */
class LongContextBuffer(
    private val maxSeconds: Int = MAX_SECONDS,
    private val rate: Int = DspAnalyzer.TARGET_RATE,
) {
    companion object {
        const val MAX_SECONDS = 120
        /** Below this the long-context pass abstains and window means stand. */
        const val MIN_CONTEXT_SEC = 10
    }

    private val cap = (maxSeconds * rate).coerceAtLeast(1)
    private val buf = ShortArray(cap)
    private val resampler = StreamingResampler()
    @Volatile
    private var size = 0

    val secondsBuffered: Float
        get() = size.toFloat() / rate

    fun feed(hop: ShortArray, fromRate: Int) {
        if (hop.isEmpty()) return
        synchronized(this) {
            val conv = resampler.feed(hop, fromRate)
            var i = 0
            while (i < conv.size) {
                if (size == cap) {
                    // Slide off the oldest half; the memmove of ~1.9MB happens
                    // once per half-buffer (~60s of audio at the default cap).
                    val keep = cap - cap / 2
                    buf.copyInto(buf, 0, keep, size)
                    size -= keep
                }
                val n = minOf(conv.size - i, cap - size)
                conv.copyInto(buf, size, i, i + n)
                size += n
                i += n
            }
        }
    }

    fun snapshot(): ShortArray = synchronized(this) { buf.copyOf(size) }

    fun reset() {
        synchronized(this) {
            size = 0
            resampler.reset()
        }
    }
}
