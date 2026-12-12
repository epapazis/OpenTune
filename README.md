# OpenTune

A free, open-source, privacy-first chromatic tuner for Android.

- **No ads, no subscriptions, no accounts, no tracking, no analytics.**
- **Fully offline.** The app declares no `INTERNET` permission, so it cannot send anything anywhere.
- **Local-only audio.** The microphone is analysed in memory in real time and discarded. Nothing is recorded, stored or uploaded.
- **Real pitch detection.** A from-scratch implementation of the [YIN algorithm](https://doi.org/10.1121/1.1458024), with an FFT-accelerated difference function, in plain Kotlin you can read in [`pitch-detection/`](pitch-detection/src/main/kotlin/org/opentune/pitch/YinPitchDetector.kt).
- Licensed under the [Apache License 2.0](LICENSE).

## Features

| Area | What it does |
| --- | --- |
| Chromatic tuner | Note, octave, frequency (Hz), deviation in cents, flat / in tune / sharp. Needle meter, green zone, mic level indicator. |
| Stable readings | Median + exponential smoothing, note locking with hysteresis, hold on brief dropouts, confidence gate, adjustable noise gate. |
| Instruments | Guitar (9 tunings), bass (4/5/6-string and drop tunings), violin, viola, cello, ukulele (standard, low G, baritone), mandolin, banjo, piano (chromatic). |
| Custom tunings | Create, edit, save and delete your own guitar, bass and ukulele tunings. |
| Reference tone | Click-free sine tones for any note C1–B7, adjustable octave, A4 and volume. Tap a string while tuning to hear it. |
| A4 calibration | 400–480 Hz, presets (415, 430, 432, 440, 442, 466), reset to 440. Applies immediately. |
| Metronome | 30–300 BPM, tap tempo, 10 time signatures, per-beat accents, visual beat indicator, optional sound and vibration. Sample-accurate timing. |
| Library | Favourites, recently used instruments, local tuning history (can be turned off). |
| Settings | Sensitivity, tolerance (±1–25 cents), stabilisation level, noise filter, haptics, theme (system / light / dark), keep screen on. |
| UI | Material 3, dark and light themes, phone and tablet layouts (bottom bar or side rail), portrait and landscape, font-scale aware, TalkBack labels. State is never shown by colour alone. |

## Project status — what is and is not verified

This repository was produced in a sandbox with **no Android SDK and no access to Maven/Google repositories**, so the following was *not* possible there and has **not** been done:

| Item | Status |
| --- | --- |
| Pure-Kotlin engines and logic (pitch detection, tuner, instruments, metronome, settings) | **Compiled and tested**: 159 JUnit tests pass. |
| Android modules (`audio`, `data`, `app`: Compose UI, Room, DataStore, AudioRecord/AudioTrack) | **Written but not compiled with the Android toolchain.** The `audio` module was type-checked against hand-written API stubs, which catches mistakes in our code but is not proof against the real SDK. Expect to fix a few compile errors on first build. |
| Independent review of the Android modules | **Attempted, not completed** (the reviewing tool hit a rate limit). They were desk-checked by their author only, plus a script that looked for missing imports. |
| APK | **Not built.** The release APK deliverable needs `./gradlew :app:assembleRelease` on a machine with the Android SDK; see [Building](#building). |
| Real instruments, real devices | **Not tested.** Accuracy was measured on synthetic signals only. A manual test plan is in [`docs/TESTING.md`](docs/TESTING.md). |
| Latency, battery, microphone-quality variance | **Not measured.** |
| Dependency vulnerability scan, `gradle/verification-metadata.xml`, reproducible-build check | **Not run.** Instructions are in [`docs/DEPENDENCIES.md`](docs/DEPENDENCIES.md). |
| Publishing to GitHub, tagged releases | **Not done** (needs your account). |
| Launcher icon and instrument icons | Simple original vector mark; instrument icons are emoji glyphs. Replace with custom artwork if desired. |

Please run the first build and tests on a real machine and open issues for anything that does not match this table.

## Building

Requirements: **JDK 17 or newer**, **Android SDK platform 35** (Android Studio Ladybug or newer installs both).

```bash
git clone <your-fork-url> OpenTune
cd OpenTune

# Run the unit tests of the engine modules (no Android SDK needed for these):
./gradlew :pitch-detection:test :tuner:test :instruments:test :metronome:test :settings:test

# Debug build, installable on a connected device:
./gradlew :app:installDebug

# Release build (unsigned unless keystore.properties exists):
./gradlew :app:assembleRelease
```

Or open the folder in Android Studio and press **Run**.

### Signing a release

Create `keystore.properties` in the project root (it is git-ignored):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without it, `assembleRelease` produces `app/build/outputs/apk/release/app-release-unsigned.apk`, which you can sign with `apksigner` (see the [Android docs](https://developer.android.com/tools/apksigner)).

### Installing

Enable *Install unknown apps* for your file manager or browser, copy the signed APK to the phone and open it, or use `adb install app-release.apk`. Minimum Android version: 7.0 (API 24). Target: Android 15 (API 35).

### Reproducible builds

The Gradle wrapper and every dependency version are pinned (`gradle/gradle-wrapper.properties`, `gradle/libs.versions.toml`), dependency metadata is stripped from the APK (`dependenciesInfo`), and `allowBackup` is off. To check reproducibility, build twice from a clean checkout with the same JDK and compare:

```bash
./gradlew clean :app:assembleRelease --no-build-cache && sha256sum app/build/outputs/apk/release/*.apk
```

Signed APKs differ by signature; compare the unsigned artefact. Reproducibility has not yet been verified for this project.

## Architecture

```
pitch-detection  ← tuner  ← instruments ← settings ┐
                     ↑                              ├→ data ┐
metronome ───────────┼──────────────────────────────┘       ├→ app
                     └──────── audio ──────────────────────┘
```

Five pure-Kotlin modules hold all the logic and run on any JVM. Three Android modules wrap them: `audio` (AudioRecord / AudioTrack), `data` (Room + DataStore) and `app` (Compose UI, ViewModels, navigation). Full description: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md). Pitch-detection details and measured accuracy: [`docs/PITCH_DETECTION.md`](docs/PITCH_DETECTION.md).

## Privacy and permissions

| Permission | Why | When |
| --- | --- | --- |
| `RECORD_AUDIO` | Live pitch detection | Requested only when you tap **Start tuning**; released when you stop or leave the app |
| `VIBRATE` | Optional haptic feedback | Install-time; grants no data access |

Nothing else is requested: no internet, network state, location, contacts, SMS, call log, camera or storage. Full policy: [`PRIVACY.md`](PRIVACY.md).

## Contributing and security

See [`CONTRIBUTING.md`](CONTRIBUTING.md). To report a vulnerability privately, follow [`SECURITY.md`](SECURITY.md).

## License

Apache License 2.0. See [`LICENSE`](LICENSE). Third-party components are listed in [`docs/DEPENDENCIES.md`](docs/DEPENDENCIES.md).
