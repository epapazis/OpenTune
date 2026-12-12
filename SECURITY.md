# Security Policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems.

Report privately using GitHub's **private vulnerability reporting** for this repository: *Security → Report a vulnerability*. Include:

- what you found and why it matters,
- steps or a proof of concept to reproduce it,
- the app version and Android version.

> **Maintainers:** enable *Settings → Code security → Private vulnerability reporting* when you publish the repository, and add a contact email here if you want an alternative channel. Until that is enabled this process does not work.

### What to expect

- Acknowledgement within 7 days.
- An assessment and a fix or mitigation plan within 30 days for confirmed issues.
- Credit in the changelog if you wish.

## Scope

In scope: the app, its build files, and the CI configuration. Particularly interesting areas for a tuner that promises privacy:

- anything that would let audio leave the device or be written to disk,
- any added permission or network path,
- crashes or hangs triggered by crafted input (custom tuning text, stored settings),
- insecure handling of the release signing configuration.

## Security design

- Only `RECORD_AUDIO` (runtime) and `VIBRATE` (normal) are declared. No `INTERNET`.
- `allowBackup=false`; app data is excluded from cloud backup and device transfer.
- No dynamic code loading, no WebView, no reflection-based plugin mechanisms. OpenTune's own manifest exports only the launcher activity. `INTERNET` and `ACCESS_NETWORK_STATE` are explicitly removed with `tools:node="remove"`, so no library can add them through manifest merging.
- Libraries can contribute components to the merged manifest (for example AndroidX's profile installer receiver). After each dependency update, inspect `app/build/intermediates/merged_manifests/release/` and confirm the permission list is still exactly `RECORD_AUDIO` and `VIBRATE`.
- Values read from storage are sanitised (`AppSettings.sanitized()`), so corrupt data cannot crash the tuner.
- User-entered tuning text is parsed by a strict validator (`TuningParser`) before it reaches the database; Room uses parameterised queries.
- Release builds enable code shrinking; signing keys are git-ignored.

## Supported versions

Only the latest release receives security fixes.

## Dependency hygiene

Dependencies are pinned in `gradle/libs.versions.toml`, listed in `docs/DEPENDENCIES.md`, and monitored by Dependabot (`.github/dependabot.yml`). Maintainers should also run a vulnerability scan before each release; see `docs/DEPENDENCIES.md`.
