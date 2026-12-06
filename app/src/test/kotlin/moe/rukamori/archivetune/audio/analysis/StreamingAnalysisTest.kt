/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.audio.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class StreamingAnalysisTest {
    private fun sine440(seconds: Int, rate: Int): ShortArray {
        val n = seconds * rate
        return ShortArray(n) { (sin(2 * PI * 440 * it / rate) * 20_000).toInt().toShort() }
    }

    @Test
    fun chunkedResampleMatchesOneShot() {
        val pcm = sine440(seconds = 5, rate = 44_100)
        val oneShot = DspAnalyzer.resampleLinearMono(pcm, 44_100)

        val streamer = StreamingResampler()
        val chunked = mutableListOf<Short>()
        var pos = 0
        val chunkSizes = listOf(500, 1024, 37, 2048, 913)
        var ci = 0
        while (pos < pcm.size) {
            val len = minOf(chunkSizes[ci % chunkSizes.size], pcm.size - pos)
            chunked.addAll(streamer.feed(pcm.copyOfRange(pos, pos + len), 44_100).toList())
            pos += len
            ci++
        }
        chunked.addAll(streamer.flush().toList())

        assertTrue("chunked=${chunked.size} oneShot=${oneShot.size}", chunked.size == oneShot.size)
        val mismatches = chunked.indices.count { kotlin.math.abs(chunked[it] - oneShot[it]) > 1 }
        assertEquals("mismatches=$mismatches", 0, mismatches)
    }

    @Test
    fun bufferNeverExceedsCapAndKeepsTheLatest() {
        val buf = LongContextBuffer()
        val hop = ShortArray(16_000)
        var maxBuffered = 0f
        repeat(150) { s ->
            hop.fill((s + 1).toShort())
            buf.feed(hop, 16_000)
            maxBuffered = maxOf(maxBuffered, buf.secondsBuffered)
        }
        // Never over the cap; trim happens in half-buffer chunks, so it can sit
        // between cap/2 and cap depending on where in the cycle playback stops.
        assertTrue("max=$maxBuffered", maxBuffered <= 120f)
        assertTrue("buffered=${buf.secondsBuffered}", buf.secondsBuffered >= 60f)
        // Slid off the oldest audio: the tail is the last hop fed, not the first.
        val snap = buf.snapshot()
        assertEquals(150.toShort(), snap.last())
        assertTrue("first=${snap.first()}", snap.first() < 150.toShort())
    }

    @Test
    fun shortTracksAccumulateLessThanCap() {
        val buf = LongContextBuffer()
        val hop = ShortArray(16_000) { 1000 }
        repeat(47) { buf.feed(hop, 16_000) }
        assertEquals(47, buf.secondsBuffered.toInt())
    }
}
