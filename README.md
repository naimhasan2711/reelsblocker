# Reels Blocker

Block or limit YouTube Shorts in the YouTube Android app and in mobile browsers — on-device, offline,
with no data collection. *Works with YouTube Shorts. Not affiliated with Google or YouTube.*

> Status: **Phase 3 (pro UI, onboarding, settings, schedules, stats, PIN & commitment lock, protection alerts) done**. See [`docs/BACKLOG.md`](docs/BACKLOG.md) for the phase plan.

## Requirements

| Tool | Version |
|---|---|
| JDK | 21 to run Gradle (Robolectric SDK 36 needs it; Android Studio's bundled JBR works) |
| Android SDK | Platform `android-37.2` (Gradle downloads it if licenses are accepted) |
| Android Studio | A release that supports AGP 9.5 |

Gradle itself comes from the wrapper (`./gradlew`, version pinned with a SHA-256 checksum).

## Build & run

```bash
./gradlew assembleDebug          # debug APK (applicationId suffix .debug)
./gradlew installDebug           # install on a connected device / emulator
./gradlew assembleRelease        # R8 full mode + resource shrinking; unsigned unless CI secrets are set
```

### Build variants

| Variant | Purpose |
|---|---|
| `debug` | Logcat logger, debug-only tools |
| `release` | Minified, no logging, signed with the upload key from CI secrets only |

## Quality gates (same as CI)

```bash
./gradlew ktlintCheck detekt checkModuleGraph   # style, static analysis, architecture rules
./gradlew test                                  # JVM + Robolectric unit tests
./gradlew -p build-logic test                   # convention-plugin tests
./gradlew koverVerify koverHtmlReport           # coverage gates; report in build/reports/kover
./gradlew lint                                  # Android Lint (security checks are errors)
./gradlew check                                 # everything above per module
```

Auto-fix formatting with `./gradlew ktlintFormat`.

## Project layout

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the module graph and data flow, and
[`docs/DECISIONS.md`](docs/DECISIONS.md) for the ADRs.

```
app/                 Application, MainActivity, nav host, DI root
build-logic/         Gradle convention plugins (reels.*)
core/*               common, model, domain, data, datastore, database, network, security,
                     designsystem, ui, testing
feature/*            home, onboarding, schedule, allowance, lock, stats, settings, blocked
blocker/engine       Pure-Kotlin detection engine
blocker/service      AccessibilityService adapter, QS tile, widget, notifications
docs/                Architecture, threat model, ADRs, compliance, release
```

## Release

Tag `vX.Y.Z` → the `Release` workflow verifies, signs with the upload key from the protected
`play-release` environment, uploads to the Play internal track, and attaches the R8 mapping and SBOM.
Details: [`docs/RELEASE.md`](docs/RELEASE.md).

## Security & privacy

- Vulnerability reports: see [`SECURITY.md`](SECURITY.md).
- Threat model: [`docs/THREAT_MODEL.md`](docs/THREAT_MODEL.md).
- All detection happens on the device. The app never stores or sends screen content, URLs or titles.
