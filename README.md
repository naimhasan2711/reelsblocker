# Reels Blocker

**Take back your attention.** Reels Blocker closes YouTube Shorts and Instagram Reels the moment
they open, in their apps and in mobile browsers, while leaving normal YouTube videos and the Instagram
feed, Stories and DMs alone. Everything runs on
your phone: no account, no data collection. The only network use is a daily download of signed
detection rules, so blocking keeps working when YouTube or Instagram changes its app.

*Works with YouTube Shorts and Instagram Reels. Not affiliated with Google, YouTube, Meta or Instagram.*

<p align="center">
  <a href="https://github.com/naimhasan2711/reelsblocker/raw/main/apk/ReelsBlocker.apk">
    <img src="https://img.shields.io/badge/Download-APK-FF8A1F?style=for-the-badge&logo=android&logoColor=white" alt="Download APK" height="48">
  </a>
</p>

<p align="center">
  <img src="docs/screenshots/home.png" width="19%" alt="Home">
  <img src="docs/screenshots/stats.png" width="19%" alt="Stats">
  <img src="docs/screenshots/lock.png" width="19%" alt="Lock and PIN">
  <img src="docs/screenshots/schedules.png" width="19%" alt="Schedules">
  <img src="docs/screenshots/settings.png" width="19%" alt="Settings">
</p>

## Features

- **Three blocking modes:** block every Short and Reel, allow a daily number, or a daily time allowance ("Block all", "Daily count", "Daily time").
  YouTube and Instagram each get their own mode and limit (each app has its own card on Home).
- **Instagram Reels only:** the Reels tab and any Reel you open close; the feed, Stories, DMs and
  profiles keep working.
- **Apps and browsers:** the YouTube and Instagram apps, and Chrome, Firefox and Edge (tested on devices), plus rules for Brave,
  Opera, Vivaldi, DuckDuckGo and Kiwi. Samsung Internet hides the page address, so it isn't supported.
- **Blocked YouTube channels:** add a channel by name from the YouTube card on Home and its videos and channel page
  close in the YouTube app, whatever the mode (browsers aren't covered yet).
- **Schedules:** block only during work hours, bedtime or any days and times you choose.
- **PIN lock:** a PIN is required to turn blocking off or make it weaker.
- **Commitment lock:** lock blocking on for 1 hour up to 30 days; nobody can undo it, not even with the PIN.
- **Emergency unlocks:** a limited number per day, after a short wait.
- **Stays on, even on vivo, Xiaomi, OPPO and Huawei:** step-by-step settings for your phone brand
  and an optional quiet notification, so the phone's battery manager doesn't switch blocking off.
- **For you or your child:** setup asks who the phone is for. On a child's phone, only the parent's PIN
  can unlock early, change settings or turn blocking off, and Lock & PIN lists steps that make blocking
  harder to get around (an app lock on Settings, Google Family Link).
- **Progress stats:** Shorts and Reels watched and blocked (with a YouTube / Instagram split), watch time,
  limits reached, streaks, 7 and 30 day charts.
- **Protection alerts:** a notification if blocking stops (for example, the system killed the service).
- **Liquid glass design:** charcoal and ember theme, light and dark, tablet and landscape layouts,
  text up to 200 %, "Reduce motion" and "Reduce transparency" options.
- **Self-updating detection:** when YouTube or Instagram changes its layout, new detection rules arrive within a day,
  signed with an offline key and verified on the phone before use.
- **Private by design:** detection happens on the device; screen content, URLs and titles are never stored or sent.

## Install on your phone

1. Tap **Download APK** above on your Android phone (Android 8.0 or newer), or grab
   [`apk/ReelsBlocker.apk`](apk/ReelsBlocker.apk) from this repo.
2. Open the downloaded file and allow installing from your browser or file manager if Android asks.
3. Open Reels Blocker and follow the setup: it asks you to turn it on under
   **Settings > Accessibility**, which is how it sees when a Short opens and closes it.

The APK is a debug-signed test build, not a Play Store build. To build it yourself, run
`./gradlew assembleDebug` (output in `app/build/outputs/apk/debug/`) or `./gradlew installDebug`
with a phone connected.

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
./gradlew assembleRelease        # R8 full mode + resource shrinking; unsigned unless the upload-key environment variables are set
```

### Build variants

| Variant | Purpose |
|---|---|
| `debug` | Logcat logger, debug-only tools |
| `release` | Minified, no logging, signed with the upload key from environment variables only |

## Quality gates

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

Signing and Play upload steps: [`docs/RELEASE.md`](docs/RELEASE.md).

## Security & privacy

- Vulnerability reports: see [`SECURITY.md`](SECURITY.md).
- Threat model: [`docs/THREAT_MODEL.md`](docs/THREAT_MODEL.md).
- All detection happens on the device. The app never stores or sends screen content, URLs or titles.
