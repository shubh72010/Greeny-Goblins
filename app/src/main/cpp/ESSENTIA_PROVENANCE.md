# Essentia native provenance

## Current blob (reproducible)

- Locations: `app/src/main/jniLibs/arm64-v8a/libessentia_jni.so` (8.4 MB) and
  `app/src/main/jniLibs/armeabi-v7a/libessentia_jni.so` (6.5 MB) — one file per
  ABI: Essentia is linked statically, `-static-libstdc++`, 16 KB page aligned
  on the 64-bit ABI (32-bit ARM keeps 4 KB pages)
- Version: **Essentia 2.1-beta5** = `MTG/essentia` tag `v2.1_beta5`, commit
  `ed59cc48e37ac33ac15b252fc5ad7af4b9ecd51d`
- Algorithms compiled in: **31** — the transitive closure of
  `RhythmExtractor2013` (multifeature), `TuningFrequency` and `KeyExtractor`
  (exact list in `build-essentia.sh`'s `ALGOS`)
- Toolchain: NDK `28.2.13676358`, clang 19.0.1, `aarch64-linux-android26` and
  `armv7a-linux-androideabi26`, `python3.10` (bundled waf 2.0.10 breaks on 3.11+)
- ABI: **arm64-v8a and armeabi-v7a** ship the real library; `x86`/`x86_64`
  compile `essentia_jni_stub.cpp` and Kotlin falls back to the JVM DSP
- Corresponding Source = the upstream tag above + `essentia_jni.cpp` +
  `build-essentia.sh`
- Release checklist: OSS-licenses screen entry (version + license + source URL)
  and the AGPLv3 text. The app runs locally, so this is a distribution
  checklist, not a relicense.

## Rebuild 2026-12-06 (arm64-v8a, armeabi-v7a) — WORKING

Same waf recipe as below, with the wider closure:

- `--include-algos` is a FLAT list: it pulls no dependencies. Several are
  created from headers (`OnsetDetectionGlobal` creates `ERBBands`, `IIR`,
  `MovingAverage`, `AutoCorrelation` from `onsetdetectionglobal.h`;
  `FrameCutter` creates `NoiseAdder`). Regenerate the closure by scanning
  `factory.create("X")` / `AlgorithmFactory::create("X")` from the entry points
  over `src/algorithms/**` rather than by hand.
- `RhythmExtractor2013` multifeature + `OnsetDetectionGlobal` are documented
  as 44.1 kHz-only (fixed frame/hop/crossover tables), so the JNI resamples
  16 kHz → 44.1 kHz itself. The JNI now takes `jshortArray` and resamples
  straight out of the shorts (Catmull-Rom), so the 120 s PCM is never
  duplicated into a float array on either heap.
- Wire format: `bpm|key|scale|beatConfidence|keyStrength|tuningHz`
  (`0|||<reason>` on failure).

### Validation (same binary logic on host and on device)

`x86_64` host build of the same source + a small harness that mirrors the JNI
calls, then the same harness cross-compiled for each shipped ABI and run on a
Pixel 8a (API 36) via `adb`:

```
120bpm click           bpm=120.0 conf=3.79 key=A minor strength=0.689 tuning=439.2 Hz
120bpm 8ths            bpm=120.0 conf=3.39 key=A minor strength=0.686 tuning=438.0 Hz
A minor 440            bpm=166.4 conf=0.34 key=A minor strength=0.722 tuning=440.3 Hz
A minor 442            bpm=149.2 conf=0.96 key=A minor strength=0.723 tuning=441.8 Hz
D major                bpm= 96.3 conf=0.76 key=D major strength=0.772 tuning=439.2 Hz
```

Identical output on x86_64 host, arm64-v8a device and armeabi-v7a device
(32-bit run: 11 s for the five signals, vs 7 s on arm64). Click tracks are
exact; the sustained chords correctly report a very low tempo confidence (no
beats to find) while key and tuning stay right, including the 442 Hz detune.

## History: first rebuild 2026-09-25 (arm64-v8a)

- Closure was 25 algorithms around `BeatTrackerDegara` + `KeyExtractor`.
- `libessentia_jni.so` was 7.2 MB; the inherited
  `libessentia.so`/`libc++_shared.so` blobs (unknown origin, two algorithms
  registered, Corresponding Source not established) were deleted then.

  The inherited blob was proven broken on device:
  `BeatTrackerDegara could not be configured ... Identifier 'FrameCutter' not
  found in registry`. A bare `--include-algos=BeatTrackerDegara,KeyExtractor`
  reproduces exactly that.

## Old rebuild recipe (kept for other ABIs)

1. Clone `https://github.com/MTG/essentia.git`, check out the tag/commit
   matching 2.1-beta5 (or the newest release — then re-validate BPM/key
   output against the app's expectations).
2. Install build deps: Eigen3 (required), NDK r27+ toolchain, python3.10.
3. Lightweight waf configure per ABI, e.g.:
   `python3.10 waf configure --cross-compile-android --lightweight= --fft=KISS
   --build-static --mode=release --include-algos=<build-essentia.sh ALGOS>`.
4. `app/src/main/cpp/build-essentia.sh <abi>` rebuilds `libessentia.a` and
   links `essentia_jni.cpp` into `jniLibs/<abi>/libessentia_jni.so`.
5. ABIs without a blob compile the stub; no other files are needed.
6. Record here: Essentia commit SHA, waf flags, NDK version, dependency
   versions — that record + upstream source IS the Corresponding Source.
7. Add the Essentia entry (version + license + source URL) to the app's
   OSS-licenses screen; ship the AGPLv3 license text.
