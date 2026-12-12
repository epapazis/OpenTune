# Dependencies

Every dependency is open source. None collects data, and none is a proprietary SDK. Versions are pinned in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml); this table must be updated together with that file.

## Runtime (ships in the APK)

| Library | Version | License | Used for |
| --- | --- | --- | --- |
| Kotlin standard library | 2.0.21 | Apache-2.0 | Language runtime |
| kotlinx.coroutines (core, android) | 1.9.0 | Apache-2.0 | Background audio processing, flows |
| AndroidX Core KTX | 1.15.0 | Apache-2.0 | Platform helpers, permission check |
| AndroidX Activity Compose | 1.9.3 | Apache-2.0 | Activity host, permission launcher |
| AndroidX Lifecycle (runtime-compose, viewmodel-compose) | 2.8.7 | Apache-2.0 | ViewModels, lifecycle-aware state |
| AndroidX Navigation Compose | 2.8.5 | Apache-2.0 | Screen navigation |
| Jetpack Compose (BOM 2024.12.01: ui, graphics, material3, material-icons-extended) | per BOM | Apache-2.0 | User interface |
| AndroidX Room (runtime, ktx) | 2.6.1 | Apache-2.0 | Custom tunings, history, favourites |
| AndroidX DataStore Preferences | 1.1.1 | Apache-2.0 | Settings |

Transitive dependencies come from these libraries (AndroidX and JetBrains artefacts). The exact resolved set depends on the versions above, and has not been enumerated in this repository yet because it requires a real build; list it with:

```bash
./gradlew :app:dependencies --configuration releaseRuntimeClasspath
```

## Build time only

| Tool | Version | License |
| --- | --- | --- |
| Android Gradle Plugin | 8.7.3 | Apache-2.0 |
| Kotlin Gradle plugin and Compose compiler plugin | 2.0.21 | Apache-2.0 |
| KSP (for the Room compiler) | 2.0.21-1.0.28 | Apache-2.0 |
| Room compiler | 2.6.1 | Apache-2.0 |
| Gradle | 8.14.3 (wrapper) | Apache-2.0 |

## Test only

| Library | Version | License |
| --- | --- | --- |
| JUnit 4 | 4.13.2 | EPL-1.0 |

## Not used

No analytics, crash reporting, advertising, attribution, A/B-testing, remote-config, Firebase, Google Play Services, or networking libraries.

## Keeping dependencies safe

1. **Automated updates.** `.github/dependabot.yml` opens weekly pull requests for Gradle and GitHub Actions updates.
2. **Vulnerability scan before each release.** Use either:
   - the [OWASP Dependency-Check Gradle plugin](https://jeremylong.github.io/DependencyCheck/dependency-check-gradle/) (`org.owasp.dependencycheck`, task `dependencyCheckAnalyze`), or
   - [OSV-Scanner](https://google.github.io/osv-scanner/) on a Gradle lockfile (enable `dependencyLocking` and run `./gradlew dependencies --write-locks`).

   Neither is added to the build by default, to keep the dependency list minimal; add one locally when scanning. No scan has been run yet.
3. **Verify downloaded artefacts.** Generate Gradle's checksum file once and commit it, so tampered artefacts fail the build:
   ```bash
   ./gradlew --write-verification-metadata sha256 :app:assembleRelease test
   ```
   This has not yet been generated for this repository because it must be produced against the real Maven repositories.
4. **Inspect the merged manifest** after dependency updates; it must still request only `RECORD_AUDIO` and `VIBRATE` (see `SECURITY.md`).
