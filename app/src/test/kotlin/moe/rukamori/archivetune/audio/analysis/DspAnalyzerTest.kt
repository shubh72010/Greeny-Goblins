/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.audio.analysis

import moe.rukamori.archivetune.audio.essentia.EssentiaNative
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class DspAnalyzerTest {
    private fun sine440(durationSec: Float = 3f, rate: Int = 16_000, amp: Int = 20_000): ShortArray {
        val n = (durationSec * rate).toInt()
        return ShortArray(n) { (sin(2 * PI * 440 * it / rate) * amp).toInt().toShort() }
    }

    private fun clickTrack(bpm: Int, durationSec: Int, rate: Int = 16_000): ShortArray {
        val pcm = ShortArray(rate * durationSec)
        val period = (rate * 60 / bpm)
        var i = 0
        while (i < pcm.size) {
            for (k in 0 until 200) {
                if (i + k < pcm.size) pcm[i + k] = 25_000
            }
            i += period
        }
        return pcm
    }

    @Test
    fun sine440HasMidEnergyNotBass() {
        val s = DspAnalyzer.analyze(sine440())
        assertTrue("mids=${s.mids} bass=${s.bass}", s.mids > s.bass)
        assertTrue("treble=${s.treble}", s.treble < 0.3f)
        assertTrue("rms=${s.rms}", s.rms > 0.3f)
    }

    @Test
    fun rmsIsAbsoluteNotPeakNormalized() {
        // rms used to be measured after peak normalization, which made it a crest
        // factor: 8x quieter audio reported the same loudness.
        val loud = DspAnalyzer.analyze(sine440(amp = 20_000))
        val quiet = DspAnalyzer.analyze(sine440(amp = 2_500))
        assertTrue("loud=${loud.rms} quiet=${quiet.rms}", loud.rms > quiet.rms * 5f)
    }

    @Test
    fun flatSpectrumIsNotTrebleDominated() {
        // Deterministic white noise: every band has the same mean magnitude per bin.
        // The old band-sum features reported ~75% treble for a flat spectrum because
        // the bands hold 32 / 224 / 768 bins.
        var seed = 12345L
        val pcm = ShortArray(16_000 * 3) {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            ((seed ushr 33) and 0xFFFF).toInt().let { v -> (v - 32768).toShort() }
        }
        val s = DspAnalyzer.analyze(pcm)
        assertTrue(
            "bass=${s.bass} mids=${s.mids} treble=${s.treble}",
            kotlin.math.abs(s.treble - s.bass) < 0.2f,
        )
    }

    @Test
    fun resample44100to16000KeepsDuration() {
        val pcm = sine440(rate = 44_100)
        val out = DspAnalyzer.resampleLinearMono(pcm, 44_100)
        assertTrue("size=${out.size}", kotlin.math.abs(out.size - 16_000 * 3) <= 2)
    }

    // Native lib never loads on the JVM unit-test runtime, so these pin the
    // Essentia→JVM fallback chain deterministically (source must be "jvm",
    // never "essentia" with zeros).

    @Test
    fun fallbackDetects120bpmClickViaJvm() {
        val long = DspAnalyzer.analyzeTempoKey(clickTrack(bpm = 120, durationSec = 12))
        assertEquals("jvm", long.analysisSource)
        assertTrue("bpm=${long.bpm}", long.bpm in 110f..130f)
        assertTrue("rhythmicity=${long.rhythmicity}", long.rhythmicity > 0f)
    }

    @Test
    fun offGrid150bpmClickDetected() {
        // 150 BPM sits between integer envelope lags — the reported Diet Pepsi case.
        val long = DspAnalyzer.analyzeTempoKey(clickTrack(bpm = 150, durationSec = 12))
        assertTrue("bpm=${long.bpm}", long.bpm in 140f..160f)
    }

    @Test
    fun shortContextAbstainsWithNoneSource() {
        val long = DspAnalyzer.analyzeTempoKey(clickTrack(bpm = 120, durationSec = 3))
        assertEquals(0f, long.bpm)
        assertEquals("none", long.analysisSource)
    }

    @Test
    fun pureSineHasNoTempo() {
        val long = DspAnalyzer.analyzeTempoKey(sine440(durationSec = 12f))
        assertEquals(0f, long.bpm)
    }

    @Test
    fun parseResultAcceptsWireFormat() {
        val ok = EssentiaNative.parseResult("120|C|major")
        assertEquals(120, ok.bpm)
        assertEquals("C", ok.key)
        assertEquals("major", ok.scale)
        assertNull(ok.error)
    }

    @Test
    fun parseResultKeepsMinorScale() {
        val minor = EssentiaNative.parseResult("88|F#|minor")
        assertEquals(88, minor.bpm)
        assertEquals("F#", minor.key)
        assertEquals("minor", minor.scale)
    }

    @Test
    fun parseResultTreatsStubTokenAsError() {
        val err = EssentiaNative.parseResult("0|||essentia not bundled for this ABI")
        assertEquals(0, err.bpm)
        assertNotNull(err.error)
    }

    @Test
    fun parseResultReadsConfidenceStrengthAndTuning() {
        val r = EssentiaNative.parseResult("128|A|minor|4.31|0.612|442.7")
        assertEquals(128, r.bpm)
        assertEquals("A", r.key)
        assertEquals("minor", r.scale)
        assertEquals(4.31f, r.beatConfidence!!, 0.001f)
        assertEquals(0.612f, r.keyStrength!!, 0.001f)
        assertEquals(442.7f, r.tuningHz!!, 0.05f)
    }

    @Test
    fun chromaBinsLandOnTheNearestSemitone() {
        // Truncation instead of rounding filed every C under B and every A under
        // G#: 261.626 Hz is 59.9999 9 in float, so toInt() dropped a semitone.
        val a = DspAnalyzer.longContextPass(sine440(durationSec = 12f))!!.chroma
        assertEquals(9, a.indices.maxBy { a[it] }) // A
        val cTone = ShortArray(16_000 * 12) { (sin(2 * PI * 261.626 * it / 16_000) * 20_000).toInt().toShort() }
        val chroma = DspAnalyzer.longContextPass(cTone)!!.chroma
        assertEquals(0, chroma.indices.maxBy { chroma[it] }) // C (261.626 Hz is C4)
    }

    @Test
    fun resolveOctaveAveragesAgreement() {
        assertEquals(121f, DspAnalyzer.resolveOctave(120f, 122f)!!, 0.01f)
    }

    @Test
    fun resolveOctavePrefersLowerOnDoubling() {
        // The reported case: 96 BPM song read as ~187.
        assertEquals(93.75f, DspAnalyzer.resolveOctave(187f, 93.75f)!!, 0.01f)
        assertEquals(96f, DspAnalyzer.resolveOctave(96f, 190f)!!, 0.01f)
    }

    @Test
    fun resolveOctaveRejectsUnrelatedEstimates() {
        assertNull(DspAnalyzer.resolveOctave(120f, 80f))
        assertNull(DspAnalyzer.resolveOctave(0f, 100f))
    }
}
