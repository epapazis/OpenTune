# Changelog

All notable changes are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Chromatic tuner with a real-time YIN pitch detector (FFT-accelerated, multi-period refinement), noise filter, noise gate, confidence gate, and a stabiliser (note locking with hysteresis, median + exponential smoothing, dropout hold).
- Instrument tuning presets: guitar (standard, drop D, drop C, open G, open D, open E, DADGAD, half and whole step down), bass (4/5/6-string, drop D, drop C, drop A), violin, viola, cello, ukulele (standard, low G, baritone), mandolin, banjo, piano/chromatic. Custom tunings for guitar, bass and ukulele (create, edit, delete).
- Reference tone generator (click-free sine, C1–B7), A4 calibration 400–480 Hz with presets.
- Metronome 30–300 BPM with tap tempo, 10 time signatures, per-beat accents, visual indicator, optional sound and vibration; sample-accurate timing.
- Favourites, recent instruments, local tuning history (optional, capped at 200).
- Settings: sensitivity, tolerance, stabilisation, noise filtering, haptics, theme, keep-screen-on.
- Material 3 UI with dark/light themes, phone and tablet layouts, accessibility labels.
- 159 unit tests for the engine modules.
- Apache-2.0 licence, README, architecture, privacy, security, dependency and testing documentation; CI and Dependabot configuration.

### Known gaps

- The Android modules (`audio`, `data`, `app`) have not yet been compiled with the Android toolchain, and no APK has been built.
- Not yet tested with real instruments or devices; latency and battery are unmeasured.
- Dependency verification metadata, vulnerability scan and reproducible-build check not yet performed.

See `README.md` → *Project status*.
