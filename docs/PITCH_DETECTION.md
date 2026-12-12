# Pitch detection

Source: [`pitch-detection/src/main/kotlin/org/opentune/pitch/`](../pitch-detection/src/main/kotlin/org/opentune/pitch/). No third-party code is used.

## Algorithm

`YinPitchDetector` implements YIN (de Cheveigné & Kawahara, *JASA* 111(4), 2002):

1. **Difference function** `d(τ) = Σ (x[j] − x[j+τ])²` over an integration window of half the buffer. It is computed from an FFT cross-correlation and a running energy prefix-sum (`d(τ) = E₀ + E_τ − 2·c(τ)`), which makes it O(N log N) instead of O(N²).
2. **Cumulative mean normalised difference** `d′(τ) = d(τ)·τ / Σ d`. This removes YIN's bias towards τ = 0 and makes the threshold independent of signal level.
3. **Absolute threshold (0.15).** The first run of `d′` below the threshold is taken, and its deepest point is the period. Taking the *first* dip is what returns the fundamental instead of a harmonic or sub-harmonic.
4. **Parabolic interpolation** for sub-sample resolution.
5. **Multi-period refinement.** The minimum near an integer multiple *m* of the coarse period is located and divided by *m*, so a fixed localisation error counts 1/m as much. Falls back to the coarse value unless the refined estimate is a clean dip within 2 % of it.

DC offset is removed first; windows quieter than −120 dBFS are reported as silence. The returned `probability = 1 − d′(τ)` is used by the engine as a confidence score (accepted at ≥ 0.80).

Parameters: window 4096 samples (93 ms at 44.1 kHz; lowest detectable pitch ≈ 21.5 Hz, search floor 25 Hz), hop 2048 samples, search range 25–5000 Hz (narrowed to the strings in instrument mode).

## Measured accuracy (synthetic signals)

All numbers come from the unit tests and a one-off sweep using the code in this repository, on **computer-generated** signals at 44.1 kHz. They show the algorithm is correct and how it degrades with noise; they are **not** a substitute for testing with real instruments and phone microphones (see `docs/TESTING.md`).

| Signal | Result |
| --- | --- |
| Pure sine, 30.9 Hz – 4186 Hz (B0 to C8, 20 frequencies) | error < 0.5 cent, confidence > 0.95 |
| Sine at any phase, and at 8 / 16 / 22.05 / 48 kHz sample rates | < 1.5 cent |
| Plucked-string timbre (weak fundamental, strong 2nd–4th harmonics), 41 Hz – 659 Hz (E1, E2, A2, G3, E4, E5) | fundamental reported, < 3 cents |
| Sawtooth and square wave, 146.83 Hz | < 3 cents |
| White noise, 20 seeds | confidence stays below the 0.80 gate |
| Silence, constant DC offset | no pitch |

Median error over 60 noise seeds, white noise, by signal-to-noise ratio:

| Signal | 30 dB | 20 dB | 15 dB | 10 dB |
| --- | --- | --- | --- | --- |
| Pure sine, 82.41 Hz | 0.17 c | 1.2 c | 2.6 c | 6.4 c |
| Pure sine, 329.63 Hz | 0.02 c | 0.09 c | 0.20 c | 0.53 c |
| Plucked, 82.41 Hz | 0.03 c | 0.17 c | 0.40 c | 1.2 c |
| Plucked, 329.63 Hz | 0.01 c | 0.01 c | 0.02 c | 0.06 c |

Low *pure* tones are the hardest case (few periods in the window, no harmonics to help). Real strings have rich harmonics, which behave like the "plucked" rows. At 10 dB SNR, 95 % of plucked 82 Hz readings were within 6 cents. Individual frames are further smoothed by the stabiliser before display.

Full-pipeline tests (`TunerEngineTest`) additionally check: every chromatic note of an octave, octaves E1–E6, ±20 cent sharp/flat sign and size, instrument-mode snapping to the nearest string including an 85-cent-flat string, A4 recalibration, silence, a −58 dBFS signal against the sensitivity gate, steady background noise rejection, and a 196 Hz tone inside moderate noise.

## Latency (by design, not measured on a device)

A reading reflects the last 93 ms of audio and is produced every 46 ms. The stabiliser needs 3 agreeing frames (≈ 140 ms) to first show a note, then follows the pitch smoothly. Expect a note to appear roughly a quarter of a second after it is played, depending on the device's audio input latency. Real-device latency has not been measured.

## Reproducing

```bash
./gradlew :pitch-detection:test :tuner:test
```
