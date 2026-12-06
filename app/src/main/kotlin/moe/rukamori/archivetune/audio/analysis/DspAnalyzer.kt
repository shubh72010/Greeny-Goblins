/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.audio.analysis

import org.jtransforms.fft.DoubleFFT_1D
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.log10
import kotlin.math.sqrt
import moe.rukamori.archivetune.audio.essentia.EssentiaNative

/**
 * Offline DSP over a captured 3s mono window. Pure JVM, no Android dependency.
 * Operates on fixed 16 kHz mono (linear-interp resample from the tee rate).
 *
 * [analyzeLongContext] is the single full-context pass (tempo + key over up to
 * 120s at the 80% checkpoint); [analyze] stays the 3s-window spectral path.
 * Both share the same STFT front-end — no second pipeline.
 */
object DspAnalyzer {
    const val TARGET_RATE = 16_000
    private const val FRAME = 2048
    private const val HOP = 1024
    private const val MIN_BPM = 60f
    private const val MAX_BPM = 200f
    private const val COMB_MAX_ELEM = 4

    /** Band levels are mapped 0..1 over this dB range (mean magnitude, peak-normalized). */
    private const val LEVEL_FLOOR_DB = -60f

    /** 8 onsets/s reads as full scale in [analyze]'s onset-density feature. */
    private const val ONSETS_FULL_SCALE = 8f

    /** Linear-interp resample, mono shorts. Locked choice for this phase: cheap + sufficient. */
    fun resampleLinearMono(input: ShortArray, fromRate: Int): ShortArray {
        if (fromRate == TARGET_RATE || input.isEmpty()) return input
        val ratio = fromRate.toDouble() / TARGET_RATE
        val outSize = (input.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outSize) { i ->
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.size - 1)
            val frac = (pos - idx).toFloat()
            val a = input[idx].toFloat()
            val b = input[(idx + 1).coerceIn(0, input.size - 1)].toFloat()
            (a + (b - a) * frac).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /** Shared STFT front-end: Hann 2048/1024, magnitude spectra per frame. */
    internal fun stftMagnitudes(x: FloatArray): List<FloatArray> {
        val fft = DoubleFFT_1D(FRAME.toLong())
        val hann = hannWindow()
        val out = FloatArray(FRAME / 2 + 1)
        val mags = mutableListOf<FloatArray>()
        var pos = 0
        while (pos + FRAME <= x.size) {
            val buf = DoubleArray(FRAME) { x[pos + it] * hann[it] }
            fft.realForward(buf)
            magnitudes(buf, out)
            mags.add(out.copyOf())
            pos += HOP
        }
        return mags
    }

    private fun hannWindow() = DoubleArray(FRAME) { 0.5 * (1 - cos(2 * PI * it / (FRAME - 1))) }

    private fun magnitudes(buf: DoubleArray, out: FloatArray) {
        // DC and Nyquist are real-only in jtransforms' realForward layout and
        // must be scaled like every other bin (they used to be 1024x too large).
        out[0] = (kotlin.math.abs(buf[0]) / (FRAME / 2)).toFloat()
        out[FRAME / 2] = (kotlin.math.abs(buf[1]) / (FRAME / 2)).toFloat()
        for (k in 1 until FRAME / 2) {
            val re = buf[2 * k]
            val im = buf[2 * k + 1]
            out[k] = sqrt(re * re + im * im).toFloat() / (FRAME / 2)
        }
    }

    /**
     * Positive spectral-difference onset envelope, one value per frame.
     * Normalized by the frame's own energy, so each value is the share of that
     * frame's spectrum which is new: bounded, comparable across tracks, and it
     * needs no magic scale factor downstream.
     */
    internal fun fluxEnvelope(mags: List<FloatArray>): FloatArray {
        val envelope = FloatArray(mags.size)
        for (fi in 1 until mags.size) {
            val m = mags[fi]
            var flux = 0f
            var power = 0f
            for (k in m.indices) {
                val v = m[k]
                power += v * v
                val d = v - mags[fi - 1][k]
                if (d > 0) flux += d * d
            }
            // Left unclipped: a frame can be almost entirely new (step change), and
            // flattening those peaks would only hurt the comb filter. [analyze] clamps
            // the mean it reports.
            envelope[fi] = if (power > 1e-9f) flux / power else 0f
        }
        return envelope
    }

    data class LongContextResult(
        val bpm: Float,
        val rhythmicity: Float,
        val key: Int?,
        /** "major"/"minor" from Essentia; null when the JVM key estimator (mode-less) won. */
        val scale: String? = null,
        val analysisSource: String = "none",
        val error: String? = null,
    )

    data class TempoCandidate(val lag: Int, val bpm: Float, val score: Float)

    data class TempoEstimate(val bpm: Float, val rhythmicity: Float, val candidates: List<TempoCandidate>)

    /**
     * Single full-context pass over up to 120s of accumulated 16 kHz mono.
     * Abstains (zeros) below [LongContextBuffer.MIN_CONTEXT_SEC] — the caller
     * then keeps the 3s-window means. Same front-end as [analyze].
     */
    fun analyzeLongContext(pcm16kMono: ShortArray): LongContextResult {
        if (pcm16kMono.size < TARGET_RATE * LongContextBuffer.MIN_CONTEXT_SEC) {
            return LongContextResult(0f, 0f, null)
        }
        val pass = longContextPass(pcm16kMono) ?: return LongContextResult(0f, 0f, null)
        val (bpm, rhythmicity) = estimateTempoV3(pass.envelope, HOP.toFloat() / TARGET_RATE)
        return LongContextResult(bpm, rhythmicity, estimateKey(pass.chroma))
    }

    /** Internal so tests can pin the chroma binning without a second implementation. */
    internal class LongContextPass(val envelope: FloatArray, val chroma: FloatArray)

    /**
     * Onset envelope + chroma in one streaming pass over the shorts.
     *
     * This used to build a float copy of the whole buffer and keep all 1875
     * magnitude frames (~7.7 MB, plus 1875 allocations) just to average them
     * into 12 chroma values. Only the previous frame is needed for the flux, so
     * the spectra are never retained and the PCM is windowed straight out of
     * the ShortArray.
     */
    internal fun longContextPass(pcm: ShortArray): LongContextPass? {
        var peak = 0
        for (v in pcm) {
            val a = if (v < 0) -v.toInt() else v.toInt()
            if (a > peak) peak = a
        }
        if (peak < 2) return null // digital silence: nothing to normalize to
        // Same as peakNormalize(FloatArray) { pcm[i] / 32768f }: the /32768 and the
        // /peak cancel into 1/peak.
        val scale = 1f / peak
        val frames = (pcm.size - FRAME) / HOP + 1
        if (frames < 8) return null

        val fft = DoubleFFT_1D(FRAME.toLong())
        val hann = hannWindow()
        val buf = DoubleArray(FRAME)
        val cur = FloatArray(FRAME / 2 + 1)
        val prev = FloatArray(FRAME / 2 + 1)
        val envelope = FloatArray(frames)
        val chroma = FloatArray(12)
        val hzPerBin = TARGET_RATE.toFloat() / FRAME
        var pos = 0
        for (fi in 0 until frames) {
            for (i in 0 until FRAME) buf[i] = pcm[pos + i] * scale * hann[i]
            fft.realForward(buf)
            magnitudes(buf, cur)
            if (fi > 0) {
                var flux = 0f
                var power = 0f
                for (k in cur.indices) {
                    val v = cur[k]
                    power += v * v
                    val d = v - prev[k]
                    if (d > 0) flux += d * d
                }
                envelope[fi] = if (power > 1e-9f) flux / power else 0f
            }
            for (k in 2 until cur.size) {
                val hz = k * hzPerBin
                if (hz < 55 || hz > 4_000) continue
                // Nearest semitone, not truncation: 261.6 Hz lands on 59.999 99 in
                // float, so toInt() filed every C under B.
                val midi = (12 * ln(hz / 440f) / ln(2f) + 69).roundToInt()
                chroma[(midi % 12 + 12) % 12] += cur[k]
            }
            cur.copyInto(prev)
            pos += HOP
        }
        return LongContextPass(envelope, chroma)
    }

    /**
     * Tempo/key with cross-engine octave resolution: Essentia (RhythmExtractor2013
     * multifeature + KeyExtractor) checked against the pure-JVM long-context pass
     * (comb-filter tempo + Krumhansl key). Beat trackers classically double —
     * 8th-note energy mistaken for the beat (e.g. 96 BPM read as ~187) — so
     * two estimates an octave apart resolve to the lower: true >170 BPM is
     * rare, doublings are not. That prior applies to the *tempo* only: the key
     * and its mode come from Essentia whenever it produced one, because folding
     * the tempo used to throw away major/minor exactly on doubled tracks.
     * [analysisSource] names the engine whose tempo survived.
     *
     * Half-time readings are reported as detected (88 for a track published as
     * 87 half-time / 174 double-time — both legitimate, so no genre prior is
     * applied; promoting would mislabel genuinely slow material).
     */
    fun analyzeTempoKey(pcm16kMono: ShortArray): LongContextResult {
        if (pcm16kMono.size < TARGET_RATE * LongContextBuffer.MIN_CONTEXT_SEC) {
            return LongContextResult(0f, 0f, null)
        }
        // Always run the JVM pass: ~200ms, thread-safe, and its comb-filter
        // tempo independently confirms (or octave-corrects) Essentia.
        val jvm = analyzeLongContext(pcm16kMono)
        var essErr: String? = if (EssentiaNative.isAvailable) null else "native lib not loaded"
        val ess = if (EssentiaNative.isAvailable) {
            EssentiaNative.analyzeTrack(pcm16kMono, TARGET_RATE).also {
                essErr = it.error
            }.takeIf { it.error == null && it.bpm > 0 }
        } else {
            null
        }
        // Breadcrumb for on-device diagnosis (logcat -s DspAnalyzer): shows which
        // engine delivered and what the loser said. Timber is a no-op in unit tests.
        Timber.d(
            "tempoKey essBpm=%s essConf=%s jvmBpm=%.2f essErr=%s",
            ess?.bpm?.toString() ?: "–",
            ess?.beatConfidence?.toString() ?: "–",
            jvm.bpm,
            essErr ?: "–",
        )
        val essKey = noteNameToPitchClass(ess?.key)
        if (ess != null && jvm.bpm > 0) {
            val agreed = resolveOctave(ess.bpm.toFloat(), jvm.bpm)
            if (agreed != null) {
                val essKept = kotlin.math.abs(ess.bpm - agreed) / agreed < 0.06f
                return LongContextResult(
                    bpm = agreed,
                    rhythmicity = jvm.rhythmicity,
                    key = essKey ?: jvm.key,
                    scale = ess.scale?.takeIf { essKey != null },
                    analysisSource = if (essKept) "essentia" else "jvm",
                )
            }
            // Unrelated estimates: trust Essentia unless it reports its own
            // confidence as "very low" (<1 on Essentia's 0..5.32 scale, see
            // BeatTrackerMultiFeature) — then the comb filter is the better bet.
            val essLowConfidence = (ess.beatConfidence ?: Float.MAX_VALUE) < 1f
            if (essLowConfidence) return jvm.copy(analysisSource = "jvm")
            return LongContextResult(
                bpm = ess.bpm.toFloat(),
                rhythmicity = jvm.rhythmicity,
                key = essKey ?: jvm.key,
                scale = ess.scale?.takeIf { essKey != null },
                analysisSource = "essentia",
            )
        }
        // One engine abstained (arrhythmic/ambient for JVM, error for Essentia):
        // take whichever actually delivered a tempo, never zeros-with-a-source.
        // The Essentia error rides along so the UI can show WHY we fell back.
        if (ess != null) {
            return LongContextResult(
                bpm = ess.bpm.toFloat(),
                rhythmicity = 0f,
                key = essKey,
                scale = ess.scale?.takeIf { essKey != null },
                analysisSource = "essentia",
            )
        }
        if (jvm.bpm > 0) return jvm.copy(analysisSource = "jvm", error = essErr)
        return jvm.copy(error = essErr)
    }

    /**
     * Internal (not private) so unit tests can pin the octave policy without audio.
     * Returns the agreed tempo, or null when the estimates are unrelated.
     */
    internal fun resolveOctave(essBpm: Float, jvmBpm: Float): Float? {
        if (essBpm <= 0 || jvmBpm <= 0) return null
        val hi = maxOf(essBpm, jvmBpm)
        val lo = minOf(essBpm, jvmBpm)
        return when (val ratio = hi / lo) {
            in 0f..1.06f -> (essBpm + jvmBpm) / 2 // agree: average absorbs jitter
            in 1.88f..2.12f -> lo // octave apart: doublings beat true-fast
            else -> null // unrelated (ratio in 1.06..1.88 or >2.12)
        }
    }

    private fun noteNameToPitchClass(note: String?): Int? {
        if (note == null) return null
        val normalized = note
            .replace(Regex("\\d+"), "")
            .replace("Db", "C#")
            .replace("Eb", "D#")
            .replace("Fb", "E")
            .replace("Gb", "F#")
            .replace("Ab", "G#")
            .replace("Bb", "A#")
            .replace("Cb", "B")
        return when (normalized) {
            "C" -> 0
            "C#" -> 1
            "D" -> 2
            "D#" -> 3
            "E" -> 4
            "F" -> 5
            "F#" -> 6
            "G" -> 7
            "G#" -> 8
            "A" -> 9
            "A#" -> 10
            "B" -> 11
            else -> null
        }
    }

    fun analyze(window16kMono: ShortArray): DspSample {
        if (window16kMono.size < FRAME) return silent()
        val x = FloatArray(window16kMono.size) { window16kMono[it] / 32768f }
        // Loudness must be measured before the peak normalization below: normalizing
        // first (the old order) turned rms into a crest factor, identical for a quiet
        // dynamic master and a squashed one.
        val rms = sqrt(x.sumOf { (it * it).toDouble() }.toFloat() / x.size).coerceIn(0f, 1f)
        peakNormalize(x)

        val mags = stftMagnitudes(x)
        if (mags.size < 3) return silent(rms)
        val hzPerBin = TARGET_RATE.toFloat() / FRAME

        var bassSum = 0f
        var midsSum = 0f
        var trebleSum = 0f
        var bassBins = 0
        var midsBins = 0
        var trebleBins = 0
        var centroidSum = 0f
        var fluxSum = 0f
        val envelope = fluxEnvelope(mags)
        for (fi in mags.indices) {
            val m = mags[fi]
            var power = 0f
            var wSum = 0f
            for (k in m.indices) {
                val hz = k * hzPerBin
                val v = m[k]
                val p = v * v
                power += p
                wSum += p * hz
                when {
                    hz < 250 -> { bassSum += v; bassBins++ }
                    hz < 2_000 -> { midsSum += v; midsBins++ }
                    hz < 8_000 -> { trebleSum += v; trebleBins++ }
                }
            }
            // Energy-weighted centroid: weighting by magnitude biased it low.
            if (power > 0) centroidSum += wSum / power
            if (fi > 0) fluxSum += envelope[fi]
        }
        val frames = mags.size.toFloat()
        // Mean magnitude per bin, not the band sum: the bands hold 32 / 224 / 768
        // bins, so summing made treble dominate (~75% of a flat spectrum) and
        // reported almost every track as treble-heavy.
        val bass = level01(bassSum / bassBins.coerceAtLeast(1))
        val mids = level01(midsSum / midsBins.coerceAtLeast(1))
        val treble = level01(trebleSum / trebleBins.coerceAtLeast(1))
        val brightness = (centroidSum / frames / (TARGET_RATE / 2)).coerceIn(0f, 1f)
        val spectralFlux = (fluxSum / frames).coerceIn(0f, 1f)
        val onsets = pickOnsets(envelope)
        val onsetDensity = (onsets.size / (x.size.toFloat() / TARGET_RATE) / ONSETS_FULL_SCALE).coerceIn(0f, 1f)
        // Tempo/key are long-context only: 3s windows are spectral-only evidence.
        return DspSample(
            rms = rms,
            bass = bass,
            mids = mids,
            treble = treble,
            brightness = brightness,
            spectralFlux = spectralFlux,
            onsetDensity = onsetDensity,
            rhythmicity = 0f,
            bpm = 0f,
            key = null,
        )
    }

    /** Mean band magnitude (peak-normalized) → 0..1 over [LEVEL_FLOOR_DB, 0] dBFS. */
    private fun level01(meanMag: Float): Float {
        if (meanMag <= 1e-7f) return 0f
        val db = 20f * log10(meanMag)
        return ((db - LEVEL_FLOOR_DB) / -LEVEL_FLOOR_DB).coerceIn(0f, 1f)
    }

    private fun silent(rms: Float = 0f) =
        DspSample(rms, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, null)

    private fun peakNormalize(x: FloatArray) {
        var peak = 0f
        for (v in x) {
            val a = kotlin.math.abs(v)
            if (a > peak) peak = a
        }
        if (peak > 1e-6f) for (i in x.indices) x[i] /= peak
    }

    private fun pickOnsets(envelope: FloatArray): List<Int> {
        if (envelope.size < 5) return emptyList()
        val mean = envelope.average().toFloat()
        val std = sqrt(envelope.sumOf { ((it - mean) * (it - mean)).toDouble() }.toFloat() / envelope.size)
        val thresh = mean + 1.2f * std
        val out = mutableListOf<Int>()
        var last = -10
        for (i in 2 until envelope.size - 2) {
            if (envelope[i] > thresh && envelope[i] >= envelope[i - 1] && envelope[i] > envelope[i + 1] && i - last > 3) {
                out.add(i)
                last = i
            }
        }
        return out
    }

    // v3 long-context tempo estimator: resonating comb filter on the onset envelope
    // (madmom / Böck & Krebs 2015 approach, simplified for offline use).
    // Only used by analyzeLongContext; 3s windows carry no tempo at all.
    //
    // For each candidate lag τ, run an IIR comb filter y[n] = α·y[n-τ] + (1-α)·x[n]
    // over the entire envelope and measure output energy. A period that matches the
    // underlying rhythm resonates strongly; competing periodicities (subdivisions,
    // half-time) produce weaker resonance because their feedback does not align with
    // the dominant beat pulses. This resolves octave/half-time ambiguity without
    // hard-coded corrections.
    // Reference: Sebastian Böck, Florian Krebs, Gerhard Widmer,
    // "Accurate Tempo Estimation based on Recurrent Neural Networks and Resonating
    // Comb Filters", ISMIR 2015. See madmom.features.tempo.
    internal fun estimateTempoV3(envelope: FloatArray, hopSec: Float): TempoEstimate {
        if (envelope.size < 8) return TempoEstimate(0f, 0f, emptyList())
        val minLag = (60f / MAX_BPM / hopSec).toInt().coerceAtLeast(1)
        val maxLag = (60f / MIN_BPM / hopSec).toInt().coerceAtMost(envelope.size - 1)
        if (maxLag <= minLag) return TempoEstimate(0f, 0f, emptyList())

        // Comb filter feedback factor. 0.79 is the madmom default; higher values
        // give sharper resonance but need longer context to build up.
        val alpha = 0.79f
        val y = FloatArray(envelope.size)
        val inputEnergy = envelope.sumOf { (it * it).toDouble() }.toFloat()
        val raw = FloatArray(maxLag + 1)

        for (lag in minLag..maxLag) {
            y.fill(0f)
            var energy = 0f
            for (n in envelope.indices) {
                val feedback = if (n >= lag) y[n - lag] else 0f
                y[n] = envelope[n] + alpha * feedback
                energy += y[n] * y[n]
            }
            // Normalize by input energy so rhythmicity is roughly in [0, 1+].
            // Resonant signals can exceed 1 because of feedback buildup.
            raw[lag] = if (inputEnergy > 1e-9f) energy / inputEnergy else 0f
        }

        // Octave fold-down: subdivisions (8th-note energy read as the beat) resonate
        // at least as strongly as the true period, so a bare argmax doubles.
        // Step to the slower octave while it holds >=85% of the faster peak's
        // energy — chained, so 4x doublings fold twice. Mainstream prior: true
        // >170 BPM is rarer than a doubling; documented, accept the trade.
        var best = (minLag..maxLag).maxBy { raw[it] }
        while (best * 2 <= maxLag && raw[best * 2] >= raw[best] * 0.85f) {
            best *= 2
        }

        val candidates = ArrayList<TempoCandidate>(maxLag - minLag + 1)
        for (lag in minLag..maxLag) {
            candidates.add(TempoCandidate(lag, 60f / (lag * hopSec), raw[lag]))
        }
        candidates.sortByDescending { it.score }

        // Parabolic interpolation around the winner: the 64ms envelope grid
        // quantizes badly (150 BPM falls between integer lags 6 and 7), so fit
        // a parabola through the neighbor scores for a fractional-lag BPM.
        val lagF = if (best - 1 >= minLag && best + 1 <= maxLag) {
            val a = raw[best - 1]
            val b = raw[best]
            val c = raw[best + 1]
            val denom = a - 2 * b + c
            if (denom < -1e-9f) {
                (best + 0.5f * (a - c) / denom).coerceIn(minLag.toFloat(), maxLag.toFloat())
            } else {
                best.toFloat()
            }
        } else {
            best.toFloat()
        }

        val bestScore = raw[best]
        val rhythmicity = bestScore.coerceAtMost(2f) / 2f  // map ~[0,2] → [0,1]
        if (rhythmicity < 0.05f) {
            return TempoEstimate(0f, rhythmicity, candidates.takeLast(5))
        }

        var bpm = 60f / (lagF * hopSec)
        while (bpm < MIN_BPM) bpm *= 2
        while (bpm > MAX_BPM) bpm /= 2
        return TempoEstimate(bpm, rhythmicity, candidates.take(5))
    }

    // Krumhansl major/minor profiles, rotated over 12 pitch classes.
    private val MAJOR = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
    private val MINOR = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)

    /** Krumhansl correlation over an accumulated chroma vector (see [longContextPass]). */
    private fun estimateKey(chromaIn: FloatArray): Int? {
        val tot = chromaIn.sum()
        if (tot <= 1e-9f) return null
        val chroma = FloatArray(12) { chromaIn[it] / tot }
        var bestKey = -1
        var bestCorr = 0.55f
        for (root in 0 until 12) {
            val cm = correlateCircular(chroma, MAJOR, root)
            val cn = correlateCircular(chroma, MINOR, root)
            if (cm > bestCorr) {
                bestCorr = cm
                bestKey = root
            }
            if (cn > bestCorr) {
                bestCorr = cn
                bestKey = root
            }
        }
        return bestKey.takeIf { it >= 0 }
    }

    private fun correlateCircular(chroma: FloatArray, profile: FloatArray, root: Int): Float {
        var sx = 0f
        var sy = 0f
        var sxx = 0f
        var syy = 0f
        var sxy = 0f
        for (i in 0 until 12) {
            val x = chroma[i]
            val y = profile[(i - root + 12) % 12]
            sx += x
            sy += y
            sxx += x * x
            syy += y * y
            sxy += x * y
        }
        val num = 12 * sxy - sx * sy
        val den = sqrt((12 * sxx - sx * sx) * (12 * syy - sy * sy))
        return if (den > 1e-9f) num / den else 0f
    }
}
