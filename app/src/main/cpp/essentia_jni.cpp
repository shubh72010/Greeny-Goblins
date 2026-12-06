/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Canonical Essentia JNI wrapper source. The prebuilt
 * app/src/main/jniLibs/<abi>/libessentia_jni.so was compiled from THIS file.
 *
 * JNI name MUST stay
 *   Java_moe_rukamori_archivetune_audio_essentia_EssentiaNative_nativeAnalyze
 * because EssentiaNative.kt declares `private external fun nativeAnalyze`.
 * Rename both together or not at all.
 *
 * Rebuild (per ABI): app/src/main/cpp/build-essentia.sh <abi>. It rebuilds
 * libessentia.a from the pinned commit, then links this file against it.
 * ABIs without a prebuilt compile the stub (essentia_jni_stub.cpp), which
 * returns an error token — Kotlin falls back to the JVM DSP.
 *
 * Wire format, pipe separated: `bpm|key|scale|beatConfidence|keyStrength|tuningHz`
 * (e.g. `128|A|minor|4.31|0.612|442.7`). Anything with bpm <= 0 is
 * `0|||<reason>`; EssentiaNative.parseResult treats that as an error.
 *
 * Essentia is AGPL-3.0, shipped as a dynamically-linked prebuilt.
 * GPLv3 §13 permits combining GPLv3 project code with AGPLv3 Essentia; the
 * distributed combination is then subject to AGPLv3's additional terms
 * (notably the §13 Corresponding Source offer). For this locally-run app
 * that cashes out as a release checklist, not a relicense: ship the AGPLv3
 * text, Corresponding Source for the exact libessentia build (version +
 * source location, see ESSENTIA_PROVENANCE.md), preserved copyright
 * notices, and an Essentia entry in the OSS-licenses screen.
 */

#include <jni.h>

#include <android/log.h>

#include <algorithm>
#include <cmath>
#include <cstdarg>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>

#include <essentia/algorithmfactory.h>
#include <essentia/essentia.h>

#define LOG_TAG "EssentiaJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// RhythmExtractor2013 (multifeature) is documented as 44100 Hz only: its ODFs
// use fixed frame/hop/crossover tables (see OnsetDetectionGlobal's description,
// "optimized for the default sampleRate=44100Hz"). KeyExtractor and
// TuningFrequency are rate-agnostic but share the same signal.
constexpr int kEssentiaRate = 44100;
constexpr float kShortsToFloat = 1.0f / 32768.0f;

/**
 * 16 kHz mono PCM -> 44.1 kHz float, in one pass. Resampling straight out of
 * the jshort array avoids the intermediate float copy of the whole 120 s signal
 * (7.7 MB) that used to sit in front of the 21 MB 44.1 kHz vector.
 *
 * Catmull-Rom rather than linear interpolation: upsampling 2.76x with linear
 * leaves images only ~8 dB down in the top octave, which lands in the
 * high-frequency bands the multifeature beat trackers look at.
 */
void resampleFromShorts(const jshort* in, size_t n, int fromRate, std::vector<float>& out) {
    if (n == 0) {
        out.clear();
        return;
    }
    if (fromRate == kEssentiaRate) {
        out.resize(n);
        for (size_t i = 0; i < n; ++i) out[i] = in[i] * kShortsToFloat;
        return;
    }
    const double step = static_cast<double>(fromRate) / kEssentiaRate;
    const size_t outSize = static_cast<size_t>(n / step);
    out.resize(outSize);
    const long last = static_cast<long>(n) - 1;
    for (size_t i = 0; i < outSize; ++i) {
        const double pos = i * step;
        const long i1 = static_cast<long>(pos);
        const float t = static_cast<float>(pos - i1);
        const auto at = [&](long k) -> float {
            return in[std::min<long>(std::max<long>(k, 0), last)] * kShortsToFloat;
        };
        const float p0 = at(i1 - 1);
        const float p1 = at(i1);
        const float p2 = at(i1 + 1);
        const float p3 = at(i1 + 2);
        const float a = -0.5f * p0 + 1.5f * p1 - 1.5f * p2 + 0.5f * p3;
        const float b = p0 - 2.5f * p1 + 2.0f * p2 - 0.5f * p3;
        out[i] = ((a * t + b) * t + (-0.5f * p0 + 0.5f * p2)) * t + p1;
    }
}

std::string format(const char* fmt, ...) {
    char buf[192];
    va_list args;
    va_start(args, fmt);
    vsnprintf(buf, sizeof(buf), fmt, args);
    va_end(args);
    return std::string(buf);
}

/** Owns init/shutdown so an exception in any stage still leaves the registry clean. */
struct EssentiaGuard {
    EssentiaGuard() { essentia::init(); }
    ~EssentiaGuard() {
        try {
            essentia::shutdown();
        } catch (...) {
        }
    }
};

/**
 * Median tuning frequency over ~50 evenly spaced frames. KeyExtractor's
 * `tuningFrequency` parameter is what makes its HPCP bands sit on the actual
 * semitones instead of assuming A=440.
 */
float estimateTuning(const std::vector<float>& audio) {
    constexpr int frameSize = 4096;
    if (audio.size() < static_cast<size_t>(frameSize)) return 440.0f;
    using essentia::standard::Algorithm;
    using essentia::standard::AlgorithmFactory;
    Algorithm* windowing = AlgorithmFactory::create("Windowing", "size", frameSize);
    Algorithm* spectrum = AlgorithmFactory::create("Spectrum", "size", frameSize);
    Algorithm* peaks = AlgorithmFactory::create("SpectralPeaks", "maxPeaks", 60);
    Algorithm* tuning = AlgorithmFactory::create("TuningFrequency");

    std::vector<float> frame(frameSize), windowed, magSpectrum, freqs, mags;
    std::vector<float> estimates;
    const size_t hop = std::max<size_t>(frameSize, (audio.size() - frameSize) / 50);
    essentia::Real tf = 0.0f;
    essentia::Real tc = 0.0f;
    for (size_t pos = 0; pos + frameSize <= audio.size(); pos += hop) {
        std::copy(audio.begin() + pos, audio.begin() + pos + frameSize, frame.begin());
        windowing->input("frame").set(frame);
        windowing->output("frame").set(windowed);
        windowing->compute();
        spectrum->input("frame").set(windowed);
        spectrum->output("spectrum").set(magSpectrum);
        spectrum->compute();
        peaks->input("spectrum").set(magSpectrum);
        peaks->output("frequencies").set(freqs);
        peaks->output("magnitudes").set(mags);
        peaks->compute();
        if (freqs.size() < 2 || mags.size() != freqs.size()) continue;
        tuning->input("frequencies").set(freqs);
        tuning->input("magnitudes").set(mags);
        tuning->output("tuningFrequency").set(tf);
        tuning->output("tuningCents").set(tc);
        tuning->compute();
        if (tf > 400.0f && tf < 480.0f) estimates.push_back(tf);
    }
    delete windowing;
    delete spectrum;
    delete peaks;
    delete tuning;
    if (estimates.empty()) return 440.0f;
    const size_t mid = estimates.size() / 2;
    std::nth_element(estimates.begin(), estimates.begin() + mid, estimates.end());
    return estimates[mid];
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_moe_rukamori_archivetune_audio_essentia_EssentiaNative_nativeAnalyze(
        JNIEnv* env, jobject /*thiz*/, jshortArray pcm, jint sampleRate) {
    if (pcm == nullptr) return env->NewStringUTF("0|||empty input");
    const jsize n = env->GetArrayLength(pcm);
    if (n <= 0) return env->NewStringUTF("0|||empty input");

    // Pinned, not copied: the array is only read.
    jshort* raw = env->GetShortArrayElements(pcm, nullptr);
    if (raw == nullptr) return env->NewStringUTF("0|||pcm unavailable");
    std::vector<float> audio;
    resampleFromShorts(raw, static_cast<size_t>(n), sampleRate, audio);
    env->ReleaseShortArrayElements(pcm, raw, JNI_ABORT);
    if (audio.size() < static_cast<size_t>(kEssentiaRate) / 2) {
        return env->NewStringUTF("0|||too short");
    }

    try {
        EssentiaGuard guard;
        float bpm = 0.0f, confidence = 0.0f, keyStrength = 0.0f, tuning = 440.0f;
        std::string key, scale;

        // Tempo is the primary result and runs first: if the beat tracker
        // throws, the key below still has a chance to be useful.
        try {
            essentia::standard::Algorithm* rhythm =
                    essentia::standard::AlgorithmFactory::create("RhythmExtractor2013");
            essentia::ParameterMap params;
            params.add("method", "multifeature");
            params.add("minTempo", 40);
            params.add("maxTempo", 208);
            rhythm->configure(params);
            essentia::Real gotBpm = 0.0f, gotConfidence = 0.0f;
            // A standard AlgorithmComposite pushes every declared output, and an
            // unbound output throws ("Output not bound to concrete object").
            std::vector<essentia::Real> ticks, estimates, bpmIntervals;
            rhythm->input("signal").set(audio);
            rhythm->output("bpm").set(gotBpm);
            rhythm->output("confidence").set(gotConfidence);
            rhythm->output("ticks").set(ticks);
            rhythm->output("estimates").set(estimates);
            rhythm->output("bpmIntervals").set(bpmIntervals);
            rhythm->compute();
            delete rhythm;
            bpm = gotBpm;
            confidence = gotConfidence;
        } catch (const std::exception& e) {
            LOGE("tempo extraction failed: %s", e.what());
        }

        try {
            tuning = estimateTuning(audio);
        } catch (const std::exception& e) {
            LOGE("tuning estimation failed: %s", e.what());
            tuning = 440.0f;
        }

        try {
            essentia::standard::Algorithm* keyExtractor =
                    essentia::standard::AlgorithmFactory::create("KeyExtractor");
            essentia::ParameterMap params;
            params.add("sampleRate", static_cast<float>(kEssentiaRate));
            params.add("tuningFrequency", tuning);
            // 36 bins is what enables the averageDetuningCorrection pass
            // (KeyExtractor docs: "possible when hpcpSize > 12").
            params.add("hpcpSize", 36);
            keyExtractor->configure(params);
            essentia::Real strength = 0.0f;
            keyExtractor->input("audio").set(audio);
            keyExtractor->output("key").set(key);
            keyExtractor->output("scale").set(scale);
            keyExtractor->output("strength").set(strength);
            keyExtractor->compute();
            delete keyExtractor;
            keyStrength = strength;
        } catch (const std::exception& e) {
            LOGE("key extraction failed: %s", e.what());
            key.clear();
            scale.clear();
        }

        const int bpmInt = static_cast<int>(std::lround(bpm));
        if (bpmInt <= 0) return env->NewStringUTF("0|||no beat detected");
        const std::string out = format("%d|%s|%s|%.2f|%.3f|%.1f",
                                       bpmInt, key.c_str(), scale.c_str(),
                                       confidence, keyStrength, tuning);
        return env->NewStringUTF(out.c_str());
    } catch (const std::exception& e) {
        LOGE("analyze failed: %s", e.what());
        return env->NewStringUTF(format("0|||%s", e.what()).c_str());
    }
}
