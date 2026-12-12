# Architecture

OpenTune is split so that everything that can be tested without a phone **is** testable without a phone.

## Modules

| Module | Type | Responsibility | Depends on |
| --- | --- | --- | --- |
| `pitch-detection` | Kotlin/JVM | FFT, YIN pitch detector, noise filter. No musical knowledge. | – |
| `tuner` | Kotlin/JVM | Note ↔ frequency ↔ cents maths, tolerance classification, pitch stabiliser, the complete real-time `TunerEngine`, the `SineSynth` for reference tones. | `pitch-detection` |
| `instruments` | Kotlin/JVM | Instrument families, all built-in tuning presets, custom-tuning parsing and validation. | `tuner` |
| `metronome` | Kotlin/JVM | Time signatures, accents, tap tempo, sample-accurate click renderer. | – |
| `settings` | Kotlin/JVM | `AppSettings` model, sanitising, mapping to engine configs, storage codecs. | `tuner`, `instruments`, `metronome` |
| `audio` | Android library | `AudioRecord` capture, `AudioTrack` playback for tones and metronome. | the JVM modules |
| `data` | Android library | DataStore (settings), Room (custom tunings, history, favourites). | `settings`, `instruments` |
| `app` | Android application | Compose UI, ViewModels (MVVM), navigation, haptics, manifest. | everything |

```
pitch-detection ← tuner ← instruments ← settings ┐
                    ↑                             ├→ data ┐
metronome ──────────┼─────────────────────────────┘       ├→ app
                    └──────── audio ─────────────────────┘
```

The Android modules contain only glue to platform APIs. Anything with logic worth testing lives in a JVM module.

## Real-time tuner pipeline

```
AudioRecord (44.1 kHz, mono, 16-bit, 1024-sample reads ≈ 23 ms)
  → short → float (-1..1)
  → NoiseFilter           high-pass 20 Hz + low-pass 6 kHz (stateful, per-stream)
  → sliding window        4096 samples, new analysis every 2048 (≈ 46 ms, ≈ 21 results/s)
  → noise gate            RMS below the sensitivity-derived threshold → "no signal"
  → YinPitchDetector      f0 and a periodicity score ("probability")
  → confidence check      probability ≥ 0.80, else "no reliable pitch"
  → quantise              nearest chromatic note, or nearest open string in instrument mode
  → PitchStabilizer       lock / hysteresis, median(5) + exponential smoothing, dropout hold
  → TunerReading          note, octave, Hz, target Hz, cents, FLAT / IN_TUNE / SHARP, confidence
  → StateFlow → Compose
```

`TunerEngine.feed()` accepts audio in any chunk size and returns a result every hop, so the platform's buffering never changes the output. This is covered by tests that drive the real engine with synthetic audio in irregular chunks (`TunerEngineTest`).

### Why these choices

- **YIN over plain autocorrelation or FFT peak picking.** Picking the loudest spectral peak reports the wrong octave whenever a harmonic is stronger than the fundamental, which is the normal case for low guitar and bass strings recorded by a phone microphone. YIN takes the *first* periodicity dip below a threshold, which is the fundamental. See `docs/PITCH_DETECTION.md`.
- **Instrument mode narrows the search range** to the strings (÷1.5 … ×1.5) and snaps to the nearest string. A string that is badly out of tune therefore shows e.g. "−85 cents" against its own target instead of jumping to the neighbouring semitone.
- **Hysteresis in the stabiliser.** Once locked, the display only changes note after several consecutive frames agree, and never while the pitch is still within 70 cents of the locked note.

## Threading and lifecycle

| Work | Thread | Lifetime |
| --- | --- | --- |
| Microphone read + analysis | `Dispatchers.IO` inside a cold `Flow` (`MicrophoneTuner.frames()`) | Exactly as long as the collector. Cancelling releases the `AudioRecord` in `finally`. |
| Reference tone | `Dispatchers.IO` writing to `AudioTrack` | Only while sounding or fading out (≈ 15 ms), then released. |
| Metronome | `Dispatchers.IO` writing to `AudioTrack` | Until stopped. Beats are published when the device playback head passes them. |
| UI | Main | – |

- The tuner stops when its screen leaves composition or the activity stops (`DisposableEffect`, `LifecycleEventEffect`). It never auto-starts: listening begins only from a user tap, which is also when the permission is requested.
- `MainActivity.onStop()` stops tone and metronome. There is **no foreground service**, so nothing keeps running when the app is not visible.
- Settings changes reach the running engine through `TunerEngine.config` (a `@Volatile` immutable data class), taking effect on the next analysis step with no restart.

## Data

- **DataStore (Preferences)**: `AppSettings`. Reads pass through `sanitized()`.
- **Room**: `custom_tunings`, `history` (capped at 200 rows), `favorites`. Schema export is on; there is deliberately no destructive-migration fallback.
- Preset ids are stable strings (`guitar_standard`, `custom_12`) because favourites, history and recents refer to them.

## UI

Single-activity Compose app. Top-level tabs: Tuner, Instruments, Tone, Metronome, More. A bottom bar is used below 600 dp width, a navigation rail at or above it. "More" leads to Favourites, History, Custom tunings, Settings and About.

The ten required screens map to: Home/Chromatic tuner (`TunerScreen`), Instrument selection (`InstrumentsScreen`), Instrument tuning (`InstrumentTuningScreen`: choose a tuning, the tuner then shows its strings), Reference tone (`ToneScreen`), Metronome (`MetronomeScreen`), Custom tunings (`CustomTuningsScreen`), History (`HistoryScreen`), Favourites (`FavoritesScreen`), Settings (`SettingsScreen`), About / Open source / Privacy (`AboutScreen`).

Tuning state is conveyed by colour **and** text **and** an icon (✓, ↑, ↓), never colour alone. All sizes are in `sp`.
