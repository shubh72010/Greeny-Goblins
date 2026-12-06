/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pins the visualizer band mapping: dB compression + A-weighting replaced the
 * linear magnitude * gain that snapped between 0 and 4095.
 */
class AudioProcessorTest {
    private fun levelsFor(freq: Float, amp: Float, seconds: Float = 0.5f): IntArray {
        val processor = AudioProcessor()
        val rate = 44_100
        val hop = 1024
        var out = IntArray(512)
        val frames = (rate * seconds).toInt() / hop
        for (f in 0 until frames) {
            val buf = ShortArray(hop) { i ->
                val t = (f * hop + i).toDouble() / rate
                (amp * sin(2 * PI * freq * t) * 32_767).toInt().coerceIn(-32_768, 32_767).toShort()
            }
            processor.processAudioFrame(buf, AudioProcessor.SourceType.NETWORK, 1f)?.let { out = it.fftraw }
        }
        return out
    }

    private fun at(levels: IntArray, freq: Float) = levels[AudioProcessor.findLogBinIndex(freq)]

    @Test
    fun toneShowsUpInItsOwnBand() {
        // 100 Hz at half scale is -12 dB magnitude and about -19 dB of A-weighting:
        // roughly a third of a 60 dB scale, not near full scale.
        val bass = levelsFor(100f, 0.5f)
        assertTrue("bassBand=${at(bass, 100f)} trebleBand=${at(bass, 8_000f)}", at(bass, 100f) > 1_500)
        assertTrue("trebleBand=${at(bass, 8_000f)}", at(bass, 8_000f) < 500)

        val treble = levelsFor(4_000f, 0.5f)
        assertTrue("trebleBand=${at(treble, 4_000f)} bassBand=${at(treble, 100f)}", at(treble, 4_000f) > 2_000)
        assertTrue("bassBand=${at(treble, 100f)}", at(treble, 100f) < 1_000)
    }

    @Test
    fun levelFollowsDecibelsNotLinearAmplitude() {
        // -20 dBFS must sit ~1/3 of the way down a 60 dB scale, not at 10% of the
        // 0..4095 range: linear magnitude left quiet tracks pinned at 0.
        val loud = at(levelsFor(500f, 0.5f), 500f)
        val quiet = at(levelsFor(500f, 0.05f), 500f)
        assertTrue("loud=$loud quiet=$quiet", quiet > 0)
        // 20 dB of a 60 dB scale is a third: ~0.55x here. Linear magnitude would
        // have given 0.1x (and 0 for anything quieter).
        assertTrue("loud=$loud quiet=$quiet", quiet > loud * 0.4)
        assertTrue("loud=$loud quiet=$quiet", quiet < loud * 0.7)
    }

    @Test
    fun fullScaleToneDoesNotSaturateWholeSpectrum() {
        val levels = levelsFor(1_000f, 1f)
        assertTrue("1kHz=${at(levels, 1_000f)}", at(levels, 1_000f) > 3_000)
        val silent = levels.indices.count { levels[it] >= 4_000 }
        assertTrue("saturatedBands=$silent", silent < 20)
    }
}
