# Testing

## Automated tests (159, all passing in the authoring environment)

Run with `./gradlew test`, or per module. These cover everything that is pure Kotlin.

| Module | Tests | Covers |
| --- | --- | --- |
| `pitch-detection` | 21 | FFT vs. a naive DFT and round-trip; YIN accuracy across B0–C8, at several sample rates and phases; fundamental vs. harmonic on plucked-string timbres; saw/square waves; noise tolerance by SNR; silence, DC offset and white-noise rejection; range limits; input validation; noise-filter behaviour including chunk independence |
| `tuner` | 64 | **Frequency → note** and **note → frequency** for all 128 MIDI notes under several A4 values; **cents** maths and sign; note-boundary rounding; scientific-pitch parsing; tolerance classification; stabiliser (locking, hysteresis, outlier rejection, dropout hold, jitter); the full `TunerEngine` driven with synthetic audio in irregular chunks (all 12 notes, octaves, sharp/flat, A4 recalibration, noise gate and sensitivity, noise rejection, instrument-mode snapping, update rate); the sine synthesiser (frequency checked by the real pitch detector, click-free fades, volume, block independence) |
| `instruments` | 30 | Every required preset, its exact notes, uniqueness and stable ids; musical sanity (violin/viola/cello fifths, bass = guitar − 1 octave, drop and stepped-down relationships, reentrant ukulele); custom-tuning parsing, validation and id mapping |
| `metronome` | 30 | Beat spacing at 30–300 BPM; no drift over 10 minutes; accents, compound meters, muted beats; sound-off still reports beats; volume and clipping; output independent of buffer size; tempo/signature changes mid-run; tap tempo (averaging, jitter, pause reset, clamping) |
| `settings` | 14 | Defaults, clamping of corrupt values, NaN/∞ handling, mapping to `TunerConfig`, recents list, storage codecs |

Not covered by automated tests (needs an Android build environment): the `audio`, `data` and `app` modules. Recommended next additions: Room DAO tests (instrumented), Compose UI tests for permission flow and navigation, and a `MicrophoneTuner` instrumented test that plays a tone through the speaker and reads it back.

## Manual test plan (not yet performed)

The specification requires testing with real instruments and devices. That has not been done. Use this checklist on at least two devices (one low-end, one recent) and record results in the pull request or an issue.

### Accuracy and note recognition

For each instrument — guitar, bass, violin, cello, ukulele, piano — tune against a reference (a calibrated hardware tuner or strobe app) and compare:

- [ ] Every open string reads the correct note and octave.
- [ ] Deliberately detune a string ±10, ±25, ±40 cents; the sign (flat/sharp) and size agree with the reference to within ±2 cents.
- [ ] Low strings (guitar E2, bass B0/E1) are not reported an octave high (harmonic confusion).
- [ ] High strings (violin E5, ukulele A4) are not reported an octave low.
- [ ] A4 = 432 / 442 changes the reading immediately.
- [ ] Piano: check A0, A1, C4, A4, C8 in chromatic mode.
- [ ] Display does not flicker between neighbouring notes while a note decays.

### Noise and sensitivity

- [ ] With background noise (fan, speech, TV at normal volume) and no instrument: no note is shown.
- [ ] With the same noise and a plucked string: the string is read correctly.
- [ ] Sensitivity slider at 0 % / 50 % / 100 %: quieter notes are picked up as it increases.

### Permissions and lifecycle

- [ ] Fresh install: no permission prompt until **Start tuning** is tapped.
- [ ] Deny → explanatory text and **Open app settings**; metronome and tone still work.
- [ ] Grant → tuning starts immediately.
- [ ] Switching tab, pressing Home, or locking the screen stops the microphone (check the system microphone indicator).
- [ ] Incoming call / another app taking the microphone: no crash; a message or silence, and recovery on restart.
- [ ] Airplane mode: everything works.
- [ ] `adb shell dumpsys package org.opentune | grep permission` lists only `RECORD_AUDIO` and `VIBRATE`.

### Metronome and tone

- [ ] 30, 120, 300 BPM against a reference metronome or a DAW click for 2 minutes: no audible drift.
- [ ] Beat indicator follows the sound; vibration pulses on audible beats only.
- [ ] Reference tone: start/stop makes no click; changing note or A4 while playing is smooth; volume works.
- [ ] Leaving the app stops both.

### Layout and accessibility

- [ ] Portrait and landscape on a phone; a tablet (side rail).
- [ ] Font size at 200 %: nothing is clipped; screens scroll.
- [ ] TalkBack announces the note, status and meter description.
- [ ] Dark and light themes; high-contrast text is readable outdoors.

### Performance

Measure and record, do not estimate:

- **Audio latency:** play a click near the phone, record screen and sound together, count frames between sound and display change.
- **Battery:** 30 minutes of continuous tuning on a charged device; compare `adb shell dumpsys batterystats` before and after (or Android Studio Energy Profiler).
- **CPU / memory:** Android Studio Profiler while tuning; check for steady memory (no leak) over 10 minutes and across 20 rotate/tab-switch cycles.

Record device, Android version and result for each section.
