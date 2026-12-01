# Architecture Decision Records

Format: Context → Decision → Consequences. ADR-001…021 were accepted at the Phase 0 review (2026-12-01); later ADRs note their phase.

---

### ADR-001 — Multi-module, feature-based Clean Architecture
**Context:** Brief §3.1. Large consumer app, many contributors, pure-Kotlin core needed for testability.
**Decision:** Adopt the module layout in `ARCHITECTURE.md §2`, enforced by a `checkModuleGraph` task and the dependency-analysis plugin. Pure modules use the `kotlin("jvm")` plugin.
**Consequences:** More Gradle config up front (handled by convention plugins); fast JVM tests for all decision logic; features can't couple.

### ADR-002 — AGP 9 with built-in Kotlin, Gradle 9, JDK 21 build / Java 17 bytecode
**Context:** Latest stable is AGP 9.5.3 / Gradle 9.9.3 / Kotlin 2.4.21. AGP 9 ships built-in Kotlin support (no `org.jetbrains.kotlin.android` plugin) and a new DSL. Local machine has JDK 17 and Android Studio's JBR 21.
**Decision:** Use AGP 9.5.3 built-in Kotlin, Gradle 9.9.3, Kotlin 2.4.21. Gradle toolchain = 21 (auto-provisioned/JBR); `jvmTarget` and Java compatibility = 17 to satisfy "Java 17+".
**Consequences:** If KSP/Hilt/Roborazzi turn out incompatible with built-in Kotlin, fall back to the newest compatible AGP 9.x and record the reason as ADR-002a. Verified in Phase 0.

### ADR-003 — Remote rules: self-hosted signed JSON, not Firebase Remote Config
**Context:** Rules need Ed25519 signatures, monotonic versions and `minAppVersion` (§4.2). Firebase RC can't provide end-to-end signature guarantees and adds a Google dependency to the core path.
**Decision:** Rules are a signed JSON document fetched from `<<RULES_ENDPOINT>>` by WorkManager (12–24 h, backoff) via OkHttp + Retrofit with pinning. Behind a `RuleSource` interface. Feature flags use a local `FeatureFlags` interface (static defaults now; can later be backed by the same signed document). Until the endpoint is configured, refresh is disabled by build config and only bundled rules are used.
**Consequences:** We operate a static host (CDN/object storage is enough) and a signing tool; no Firebase RC dependency.

### ADR-004 — PIN hashing with Argon2id via Bouncy Castle
**Context:** Brief requires Argon2id (or PBKDF2 ≥ 310k). Options: `argon2kt` (JNI native libs per ABI) or Bouncy Castle's pure-Java `Argon2BytesGenerator`.
**Decision:** Bouncy Castle `bcprov-jdk18on` lightweight API, Argon2id m=19 MiB, t=2, p=1 (OWASP), 16-byte random salt, 32-byte output, params stored alongside hash for future upgrade; constant-time compare (`MessageDigest.isEqual`). R8 keeps only the used classes. Hashing runs on `Dispatchers.Default`.
**Consequences:** No native code; slightly slower than native (~150–300 ms on mid-range, acceptable for PIN entry). APK size impact after R8 is small (measured in P4).

### ADR-005 — JUnit 5 on JVM modules, JUnit 4 for Robolectric & instrumented tests
**Context:** Robolectric and AndroidX instrumentation are JUnit 4-based.
**Decision:** Pure Kotlin modules (`core:model/domain/common`, `blocker:engine`) use JUnit Jupiter 6. Android library modules use JUnit 4 + Robolectric for unit/screenshot tests; instrumented tests use AndroidX JUnit 4 runner.
**Consequences:** Two test styles, cleanly split by module type in convention plugins.

### ADR-006 — Testing & coverage tooling
**Decision:** Kover for coverage (≥ 85 % domain/engine — engine targets 90 % in P1 — ≥ 70 % overall), Roborazzi for screenshot tests (JVM, Robolectric native graphics), Turbine + coroutines-test for flows, Macrobenchmark + Baseline Profiles in a `:benchmark` module (added in P6).

### ADR-007 — No SQLCipher for Room
**Context:** Room holds only per-day aggregate counts, schedules and streaks. No PII, no content.
**Decision:** Plain Room. All sensitive state (PIN hash, lock state, counter) lives in the Tink-encrypted DataStore instead.
**Consequences:** Smaller APK, no native lib; threat model I3 covers sensitive state elsewhere.

### ADR-008 — No foreground service, no wake locks, no Device Admin
**Context:** The system keeps a bound accessibility service alive; Device Admin for uninstall protection is deprecated for this purpose and risky in Play review.
**Decision:** None of these. Health monitoring + "protection is off" notification + OEM guidance instead.

### ADR-009 — Telemetry: interfaces with no-op defaults; Crashlytics opt-in in P6; no product analytics in MVP
**Decision:** `CrashReporter`, `Analytics`, `HealthSignals` interfaces in `core:common`. MVP binds no-op `Analytics`. Crashlytics implementation added in P6, collection disabled until the user opts in (`setCrashlyticsCollectionEnabled(false)` default, `firebase_crashlytics_collection_enabled=false` in manifest). Builds without `google-services.json` compile with the no-op implementation.
**Consequences:** Privacy-safe default; Data safety form stays minimal.

### ADR-010 — Launching the Blocked screen from the accessibility service
**Context:** Android restricts background activity launches (BAL). Apps with a service bound by the system as an `AccessibilityService` are exempt.
**Decision:** Primary: `startActivity` of `BlockedActivity` (`FLAG_ACTIVITY_NEW_TASK | CLEAR_TOP`, excluded from recents, `taskAffinity` own task) from the service after HOME. Fallback when the launch is blocked or in split-screen: `TYPE_ACCESSIBILITY_OVERLAY` window (no `SYSTEM_ALERT_WINDOW`). Verify on API 26, 30, 34, 37 in P2.

### ADR-011 — Safe URL matching for browser rules
**Context:** Server-supplied regex is a ReDoS and over-matching risk.
**Decision:** Primary matcher is structured: `{ hostSuffixes: ["youtube.com", "youtu.be"], pathPrefixes: ["/shorts/"] }` applied to a normalized URL (lowercase, trimmed, scheme added, `m.`/`www.` handled by suffix). `urlPatterns` (regex) are still supported for compatibility but validated at load: ≤ 256 chars, no backreferences/lookarounds/nested quantifiers, input truncated to 2 KB. Invalid pattern → target disabled, last-good rules kept.

### ADR-012 — Tamper-resistant time (`TrustedClock`)
**Decision:** Locks persist `lockedUntil` (wall), `remainingAtAnchor` + `elapsedRealtimeAnchor` + `Settings.Global.BOOT_COUNT`. Effective unlock = max(wall-based, elapsed-based) within the same boot; across reboots, the persisted remaining is decreased only by wall-clock progress capped by plausible elapsed time (periodic checkpoints every ≤ 15 min while the service runs). Clock-change broadcasts re-anchor and never shorten an active lock. Daily-reset logic uses `ZoneId.systemDefault()` with explicit DST tests.

### ADR-013 — detekt 1.23.8 (stable) rather than 2.0 alpha
**Context:** detekt 2.0 is still alpha (2.0.0-alpha.7). 1.23.8 embeds an older Kotlin compiler.
**Decision:** Use 1.23.8 with `detekt-formatting`; pin detekt's own Kotlin classpath if needed. If it can't analyze Kotlin 2.4 sources in P0, move to the latest 2.0 alpha via ADR-013a (it's a dev-time tool, not shipped).

### ADR-014 — Shorts limit semantics
**Decision:** Default "user may watch exactly N Shorts": the (N+1)th Short triggers `LockedOut` and the limit-reached action. Setting "lock at N" locks right after the Nth is counted. Count rule default: on screen ≥ 2 s; revisits within a service session de-duplicated via salted-hash LRU (50).

### ADR-015 — Proto DataStore + Tink for sensitive state
**Decision:** Two DataStores: plain `settings.pb`; `secure.pb` serialized through a Tink `Aead` (AES256_GCM) whose keyset is stored with `AndroidKeysetManager` and wrapped by an Android Keystore master key (StrongBox preferred, fallback TEE). Decryption failure (e.g. key loss after backup restore) → reset secure state to safe defaults and surface it, never crash.

### ADR-016 — Package visibility & "Do something better" app picker
**Decision:** `<queries>` declares YouTube, YouTube Music/Kids (inspection only) and the 8 launch browsers. Browsers added later via remote rules still get accessibility events (dynamic `serviceInfo.packageNames`) but their version can't be read — accepted. For alternatives, use the system `ACTION_PICK_ACTIVITY` chooser over `MAIN/LAUNCHER`; store the chosen `ComponentName` and launch via explicit intent. No `QUERY_ALL_PACKAGES`. Verified in P5.

### ADR-017 — Home-screen widget with Glance
**Decision:** Jetpack Glance for the widget (Compose-like API, Material 3 theming). QS tile via `TileService` with `BIND_QUICK_SETTINGS_TILE`.

### ADR-018 — Charts: custom Compose Canvas
**Context:** Charts are simple (daily/weekly bars, streak calendar) and need custom motion (staggered entry, reduce-motion support).
**Decision:** Custom `Canvas` components in `core:designsystem`; no Vico.
**Consequences:** Less dependency surface; we own accessibility semantics for charts.

### ADR-019 — Separate `:feature:blocked` module
**Decision:** Blocked screen is a feature module; `:app` declares `BlockedActivity` and the service launches it by explicit `ComponentName` from a constant in `core:common`, keeping `:blocker:service` free of feature dependencies.

### ADR-020 — CI on GitHub Actions
**Decision:** Workflows: `ci.yml` (ktlint → detekt → lint → unit tests + Kover → assemble → module-graph check), `security.yml` (gitleaks, osv-scanner, MobSF on release APK, CycloneDX SBOM), `instrumented.yml` (emulator matrix 26/30/33/34/37, nightly + on release branches), `release.yml` (sign from secrets → upload to Play internal track). Renovate for dependency updates.

### ADR-021 — Placeholders kept until supplied
**Decision:** `<<COMPANY>>`, `<<SUPPORT_EMAIL>>`, `<<PRIVACY_URL>>`, `<<RULES_ENDPOINT>>` live in one `gradle.properties`/`BuildConfig` place and docs; release build fails a check if any placeholder remains in release resources.

### ADR-002a — Phase 0 verification result
**Result (P0):** AGP 9.5.3 built-in Kotlin works with KSP 2.3.14, Hilt 2.60.1, Kotlin 2.4.21 and Gradle 9.9.3; configuration cache enabled. Gradle runs fine on JDK 17, so no toolchain auto-provisioning is configured; CI uses Temurin 21. The `kotlin-android` plugin is not applied anywhere.

### ADR-013a — detekt 1.23.8 confirmed
**Result (P0):** detekt 1.23.8 analyzes the Kotlin 2.4 sources when its own classpath is pinned to Kotlin 2.0.21 (done in `reels.quality`). ktlint (android_studio style) is the formatting authority; detekt-formatting rules that contradict it (trailing commas, import ordering, function signature) are disabled.

### ADR-022 — `:core:testing` is a pure JVM module (P0)
**Context:** Engine and domain tests are JVM tests and can't depend on an Android library.
**Decision:** `:core:testing` uses `reels.jvm.library` and holds fakes (`FakeTimeSource`), fixtures and fixture parsers. If Android-only test rules are needed later, they go in a separate `:core:testing-android` module.

### ADR-023 — compileSdk 37.2 (minor SDK level) (P0)
**Context:** Compose BOM 2026.11.01 libraries declare AAR metadata requiring compileSdk ≥ 37.1.
**Decision:** `compileSdk = 37`, `compileSdkMinor = 2` (catalog `compileSdkMinor`); `targetSdk = 37`.

### ADR-024 — Coverage ratchet (P0)
**Context:** Brief §8 asks for ≥ 70 % overall coverage, but the P0 skeleton is mostly Compose shell code whose UI tests arrive in P3.
**Decision:** The overall Kover rule reads `reels.coverage.overallMin` (P0 = 30, P1 = 50, P3+ = 70; never lowered). `core:domain` and `blocker:engine` enforce 85 % from P0. Generated code (Hilt, Compose singletons, BuildConfig, R) and `@Preview` functions are excluded.

### ADR-025 — Dependency-analysis plugin deferred (P0)
**Decision:** The custom `checkModuleGraph` task enforces the architecture rules now. The `com.autonomousapps.dependency-analysis` plugin (unused/misdeclared deps) is evaluated against AGP 9.5 in P1 and only added if it runs cleanly with the configuration cache.

### ADR-026 — Gradle dependency verification with platform-specific trust (P0)
**Context:** `gradle/verification-metadata.xml` pins SHA-256 checksums for every resolved artifact. A few artifacts differ per OS (e.g. `aapt2`, `protoc` native binaries), so metadata generated on one OS fails on another.
**Decision:** Verification is strict for every artifact. For OS-specific artifacts (`com.android.tools.build:aapt2`) the Linux and macOS checksums are added manually from Google Maven next to the generated Windows one (the Windows hash was cross-checked against a direct download). No artifact is trusted by coordinates alone. Metadata is regenerated in the same PR as any dependency change (CONTRIBUTING.md; Renovate post-upgrade task).
