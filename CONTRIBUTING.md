# Contributing to OpenTune

Thank you for helping. OpenTune is a small, focused, privacy-first project. Please read the rules that keep it that way.

## Ground rules (these protect users; PRs that break them are declined)

1. **No network access.** Do not add the `INTERNET` permission, networking libraries, or anything that makes outgoing connections.
2. **No data collection.** No analytics, crash reporters, ads, attribution, or identifiers, including "anonymous" ones.
3. **Audio stays in memory.** Never write microphone audio to storage or hand it to another component outside the analysis pipeline.
4. **Minimal permissions.** `RECORD_AUDIO` and `VIBRATE` only. Anything more needs a discussion first.
5. **Open dependencies only.** Open-source licences compatible with Apache-2.0, no proprietary SDKs. Add new dependencies to `docs/DEPENDENCIES.md` in the same PR.
6. **Real functionality.** No placeholder screens, buttons that do nothing, or simulated detection. If something is not finished, say so in the PR and the docs.

## Getting set up

```bash
git clone <repo-url> && cd OpenTune
./gradlew :pitch-detection:test :tuner:test :instruments:test :metronome:test :settings:test   # engine tests
./gradlew :app:installDebug                                                                     # run on a device
```

Requirements: JDK 17+, Android SDK 35. See `README.md` and `docs/ARCHITECTURE.md`.

## Where things go

- Logic you can test without a phone → one of the JVM modules (`pitch-detection`, `tuner`, `instruments`, `metronome`, `settings`), **with unit tests**.
- Android API glue → `audio`, `data`, or `app`. Keep it thin.
- Everything that touches the tuner's numbers (cents, tolerance, detection) must have a test that fails if you break it.

## Adding or changing a tuning preset

Edit `instruments/.../InstrumentCatalog.kt` and the matching assertions in `InstrumentCatalogTest`. **Never change an existing preset `id`**: favourites, history and recents store it. Give new tunings a new id.

## Code style

- Kotlin official style (`kotlin.code.style=official`), 4-space indent, no wildcard imports.
- Prefer immutable data classes and pure functions. No global mutable state.
- Comments explain *why*, not *what*.
- Strings shown to users should be plain and short; sizes in `sp`/`dp`.
- Accessibility: every icon-only control needs a `contentDescription`; state must never rely on colour alone.

## Pull requests

- One logical change per PR, with a description of what and why.
- Run the unit tests before opening it; CI also runs them.
- For UI changes include screenshots (portrait, landscape, dark and light).
- For detection changes include before/after accuracy numbers (see `docs/PITCH_DETECTION.md`) and, if you can, results from a real instrument.
- Update `CHANGELOG.md` under **Unreleased**.

## Reporting bugs

Open an issue with the device model, Android version, app version, what you played, and what you saw. For security problems, do **not** open an issue; follow `SECURITY.md`.

## Licence

By contributing you agree that your contribution is licensed under the Apache License 2.0 (see `LICENSE`).
