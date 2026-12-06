/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.audio.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class LongContextBufferTest {
    @Test
    fun slidesToTheMostRecentAudioWhenFull() {
        // 1s cap; feeding the target rate bypasses resampling entirely.
        val buffer = LongContextBuffer(maxSeconds = 1, rate = 16_000)
        buffer.feed(ShortArray(8_000) { 1 }, 16_000)
        buffer.feed(ShortArray(8_000) { 2 }, 16_000)
        assertEquals(16_000, buffer.snapshot().size)

        buffer.feed(ShortArray(8_000) { 3 }, 16_000)

        val out = buffer.snapshot()
        assertEquals(16_000, out.size)
        // The oldest half is gone: the tail of hop 2 then all of hop 3.
        assertEquals(2.toShort(), out.first())
        assertEquals(2.toShort(), out[7_999])
        assertEquals(3.toShort(), out[8_000])
        assertEquals(3.toShort(), out.last())
    }

    @Test
    fun resetDropsBufferedAudio() {
        val buffer = LongContextBuffer(maxSeconds = 1, rate = 16_000)
        buffer.feed(ShortArray(4_000) { 7 }, 16_000)
        assertEquals(0.25f, buffer.secondsBuffered, 1e-4f)
        buffer.reset()
        assertEquals(0, buffer.snapshot().size)
        assertEquals(0f, buffer.secondsBuffered, 1e-4f)
    }
}
