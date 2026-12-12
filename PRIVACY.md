# Privacy Policy

_Applies to the OpenTune Android app. Last updated: see `CHANGELOG.md`._

OpenTune is built so that it does not need your data. This document states what the app does and does not do; each claim can be checked in the source code.

## Summary

- OpenTune collects **no personal information** and has **no accounts**.
- It contains **no analytics, advertising, crash-reporting or tracking code**.
- It **cannot use the internet**: the `INTERNET` permission is not declared in `app/src/main/AndroidManifest.xml`.
- Microphone audio is processed **only in memory, on your device, only while you are tuning**.

## Microphone

- Permission is requested **only when you tap "Start tuning"**, never at launch.
- Audio is read in short blocks, analysed to find the pitch, and discarded. It is **never written to a file, never stored, never streamed, never sent anywhere.**
- The microphone is opened only while a tuning session is running. It is stopped and released when you tap Stop, leave the tuner screen, or send the app to the background (`MicrophoneTuner` releases it in a `finally` block).
- You can revoke the permission in Android settings at any time; the metronome and reference tone keep working.

## Data stored on your device

Stored privately in the app's own storage, never uploaded, excluded from cloud backup and device-to-device transfer (`allowBackup="false"`, `data_extraction_rules.xml`):

| Data | Content | Control |
| --- | --- | --- |
| Settings | Concert pitch, sensitivity, theme, metronome options, etc. | Settings → Reset all settings |
| Custom tunings | Names and notes you typed | Custom tunings → delete |
| Favourites | Which tunings you starred | Unstar in the app |
| Tuning history | Date, instrument/tuning name, which notes you tuned, duration. **No audio.** Capped at 200 entries. | Settings → Save tuning history (off switch); History → delete / clear all |

Uninstalling the app deletes all of it.

## Permissions

| Permission | Used for |
| --- | --- |
| `RECORD_AUDIO` | Pitch detection (above) |
| `VIBRATE` | Optional haptic feedback and metronome vibration |

Not requested: internet, network state, location, contacts, SMS, call log, camera, storage, foreground services.

## Third parties

OpenTune includes only open-source libraries from Kotlin/JetBrains and AndroidX (see `docs/DEPENDENCIES.md`). None collects data. No proprietary SDKs are used.

## Children

OpenTune collects nothing from anyone, including children.

## Changes

Any change to this policy will be recorded in `CHANGELOG.md`. A change that adds network access or data collection would be a major, clearly announced change.

## Verifying these claims

```bash
grep -n "uses-permission" app/src/main/AndroidManifest.xml      # only RECORD_AUDIO and VIBRATE
grep -rn "java.net\|okhttp\|HttpURLConnection\|retrofit" --include=*.kt .   # expect no matches
```
