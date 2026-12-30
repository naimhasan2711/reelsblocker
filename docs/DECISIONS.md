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
**Decision:** The overall Kover rule reads `reels.coverage.overallMin` (P0 = 30; raised to the brief's 70 in P1 once real logic landed; never lowered). `core:domain` and `blocker:engine` enforce 85 % from P0. Generated code (Hilt, Compose singletons, BuildConfig, R) and `@Preview` functions are excluded.

### ADR-025 — Dependency-analysis plugin deferred (P0)
**Decision:** The custom `checkModuleGraph` task enforces the architecture rules. The `com.autonomousapps.dependency-analysis` plugin (unused/misdeclared deps) is evaluated in P2, when the Android modules gain real dependencies, and only added if it runs cleanly with AGP 9.5 and the configuration cache.

### ADR-026 — Gradle dependency verification with platform-specific trust (P0)
**Context:** `gradle/verification-metadata.xml` pins SHA-256 checksums for every resolved artifact. A few artifacts differ per OS (e.g. `aapt2`, `protoc` native binaries), so metadata generated on one OS fails on another.
**Decision:** Verification is strict for every artifact. For OS-specific artifacts (`com.android.tools.build:aapt2`) the Linux and macOS checksums are added manually from Google Maven next to the generated Windows one (the Windows hash was cross-checked against a direct download). No artifact is trusted by coordinates alone. Metadata is regenerated in the same PR as any dependency change (CONTRIBUTING.md; Renovate post-upgrade task).

### ADR-012a — Trusting wall-clock progress across reboots only with network time (P1)
**Context:** After a reboot, elapsed realtime restarts, so remaining lock time must come from the wall clock — which the user can change.
**Decision:** `TrustedClock.remaining()` credits wall-clock time since the last checkpoint in full when `Settings.Global.AUTO_TIME` is on; otherwise the credit is capped at uptime + 30 min. Within one boot only elapsed realtime is used (wall changes in either direction are ignored). Deadlines are re-checkpointed on boot, on clock changes and at least every 15 min (`CheckpointDeadlinesUseCase`).
**Consequences:** Reboot + manual clock jump can shorten a lock by at most ~30 min plus the checkpoint interval; an honest user with auto time gets correct behavior even when the phone was off for hours.

### ADR-012b — Trusted period rollover with a 3 h tolerance (P1)
**Context:** Resetting daily counters purely from the wall clock lets a user skip ahead a day; using only a trusted deadline breaks time-zone travel.
**Decision:** `UsageCounter.periodEnds` is a `TrustedDeadline` to the next reset. A new period starts when that deadline passes, or when the wall-clock period label changes *and* the deadline is ≤ 3 h away. An active lock survives rollover and ends only by its own deadline.
**Consequences:** DST (±1 h) and most travel roll over correctly; a manual clock change gains at most 3 h of counter reset. Changing the reset time in settings must recompute `periodEnds` (BACKLOG).

### ADR-027 — Shorts identity: strong fingerprint > feed index > weak fingerprint (P1)
**Context:** On YouTube 21.47 the Shorts overlay exposes almost no text to accessibility; the only per-Short value is the time-bar description, whose total duration is shared by many Shorts. A duration-keyed LRU would undercount badly.
**Decision:** See DETECTION_RULES §4. Weak fingerprints are change-detection only; de-dup in the app uses the settled feed index within a visit; browsers use a strong hash of the `/shorts/<id>`.
**Consequences:** Swiping back within a visit never double-counts; returning to an old Short in a *later* app visit counts again (accepted; within ±1 acceptance tolerance for typical use). Real `TYPE_VIEW_SCROLLED` indices must be verified on device in P2.

### ADR-028 — Escalation timing vs. the 800 ms debounce (P1)
**Context:** The brief asks for ≤ 1 action per 800 ms *and* HOME escalation ~400 ms after a failed BACK, within a 500 ms budget.
**Decision:** The 800 ms debounce applies between blocking *episodes*. Within one episode, actions are spaced 400 ms: BACK, BACK, HOME, then stop with an `EscalationExhausted` health event. Lock episodes repeat `LockApp` up to 3 times. An episode ends when the screen is no longer a Short or after 5 s without action. A stronger action (e.g. a lock arriving mid-episode) starts immediately.
**Consequences:** Never more than one action per 400 ms, never an endless loop, and shared-link Shorts escalate to HOME within ~800 ms.

### ADR-029 — Remote rules can't target arbitrary apps or sites (P1)
**Context:** A compromised rules channel could otherwise send BACK on a banking app or block any website.
**Decision:** `APP` targets must have a `youtube` package segment; YouTube hosts are limited to a built-in allowlist; regexes only refine matches on those hosts; view ids must belong to the target package. Browsers may be any package (so new browsers can be added remotely), but they can only ever react to YouTube URLs.
**Consequences:** Worst case from malicious-but-signed rules is blocking YouTube itself.

### ADR-030 — A limit lock overrides schedules (P1)
**Decision:** State precedence is Off → Pending → LockedOut → OutsideSchedule → mode. Once the user hits their limit, YouTube stays locked until the lock ends even if the schedule window closes.

### ADR-031 — Lazy `ScreenQuery` instead of an eager snapshot (P1)
**Context:** The brief's `ScreenSnapshot` would make the adapter collect every possibly-needed value up front.
**Decision:** The engine receives a `ScreenEvent` (metadata only) plus a `ScreenQuery` it can ask for specific view ids / texts. The adapter implements it with targeted lookups. Strings returned stay inside one evaluation; engine outputs and persisted types are guarded by `PrivacyTest` to contain no strings.
**Consequences:** Fewer node lookups on the hot path (short-circuit scoring); the same detectors run against `uiautomator` fixtures in JVM tests.

### ADR-032 — Typed DataStore via kotlinx.serialization ProtoBuf (P2)
**Context:** The brief asks for Proto DataStore with a typed schema. The protobuf Gradle plugin + `protoc` add a native code generator per OS (another verification-metadata special case) and their AGP 9 support is unproven.
**Decision:** `DataStore<T>` with a custom `Serializer` that encodes `@Serializable` classes in the Protocol Buffers wire format (`kotlinx-serialization-protobuf`). Field numbers (`@ProtoNumber`) are the schema contract. Two files: `settings.pb` (policy, backed up) and `secure.pb` (counter + lock state, never backed up, Tink-encrypted in P4). Corrupted files are replaced by safe defaults; mappers fall back per field rather than crash.
**Consequences:** Same wire compatibility and typing as Proto DataStore, no codegen, no native tools. A `.proto` file can be generated from the classes later if another client ever needs the schema.

### ADR-033 — Service split: thin `AccessibilityService` + testable `BlockerController` (P2)
**Decision:** `BlockerAccessibilityService` only converts events, exposes windows as `ClosableScreenQuery` (`AccessibilityScreenQuery` over a `NodeView` interface) and performs actions. `BlockerController` owns caching, throttling, the evaluator thread, the engine, usage persistence (ordered channel), re-checks, checkpoints and health. The main thread does only the cached-state check, package check, settled-scroll check and throttle.
**Consequences:** The orchestration is unit-tested on the JVM with real fixtures and the real engine/domain; only the Android glue needs device testing.

### ADR-034 — Functional Home and Blocked screens in Phase 2 (P2)
**Context:** Phase 2's exit criteria need a device test, which needs a way to switch protection on, pick a mode and see the lock.
**Decision:** Ship plain Material 3 versions of Home (switch, delay presets, mode picker, limit/allowance steppers, health card, prominent-disclosure dialog) and the Blocked screen now. Phase 3 replaces the visuals; view models, events and state stay.

### ADR-035 — Split screen: never send a global BACK to the wrong app (P2)
**Context:** In split screen / freeform the focused window may belong to another app, and global BACK/HOME act on the focused window.
**Decision:** If the YouTube (or browser) window isn't the active window, the service pauses media and shows the Blocked screen instead of BACK/HOME. The window is found via `getWindows()` (`flagRetrieveInteractiveWindows`).

### ADR-010a — Blocked-screen launch fallback (P2 update)
**Decision:** The service starts `BlockedActivity` directly (background-activity-launch exemption for bound accessibility services). If the launch throws, it shows a toast. The `TYPE_ACCESSIBILITY_OVERLAY` fallback is deferred (BACKLOG) until a device shows the launch being blocked.

### ADR-010b — Blocked screen is an accessibility overlay, not an activity (P2, device-verified)
**Context:** On a Vivo V2405A (Android 17), starting `BlockedActivity` from the accessibility service while YouTube was in front was silently dropped by background-activity-launch rules; a start right after our own HOME was allowed but the OEM's recents cleanup destroyed the invisible task within ~45 ms (`recent-task-trimmed`); a start delayed until the launcher was visible was dropped by app-switch protection. The activity approach is unreliable across OEMs.
**Decision:** The Blocked screen is a full-screen `TYPE_ACCESSIBILITY_OVERLAY` window rendered with Compose (`BlockedOverlay`, own lifecycle/saved-state owner). It needs no extra permission and no activity start. Flow on lockout: pause media → HOME → overlay. The overlay counts down from the live `LockedOut` state, closes itself when the lock ends, and always has an "OK, got it" button so it never traps the user. `BlockedActivity` and `feature:blocked`'s screen were removed (the module remains for the P5 emergency-unlock flow).
**Result:** Device-measured: overlay covers YouTube 0.1–0.15 s after it appears (criterion 10: ≤ 0.5 s).

### ADR-027a — Shorts identity without feed indices (P2, device-verified)
**Context:** On YouTube 21.47.483, `TYPE_VIEW_SCROLLED` from the Shorts feed (`reel_recycler`, `reel_player_underlay`) carries **no indices** (`from = to = count = -1`). ADR-027's settled-index de-duplication therefore never engaged, and swiping back to a counted Short at the limit locked YouTube (found on device).
**Decision:** Any feed scroll event is a swipe signal. A non-null weak fingerprint change within 2 s after a swipe moves one step in a per-visit list of fingerprints: back if it equals the previous item, forward-revisit if it equals the next, otherwise a new Short (stale forward history dropped). Unreadable fingerprints (late time bar, ad Shorts) are never moves; scroll events within 700 ms after a move belong to the same swipe; changes without a swipe are ignored. Settled indices are still used when an app reports them; browsers keep the strong `/shorts/<id>` hash.
**Consequences:** Device-verified: forward ×2, back ×1, forward ×1 → exactly 3 counted, no lock; the next new Short locks. Adjacent Shorts with the same duration would be confused (rare); revisits in a *later* visit count again (accepted, THREAT_MODEL residual 8).

### ADR-035a — Picture-in-picture is paused, never covered (P2, device-verified)
**Context:** YouTube auto-enters PiP on HOME. Events from the PiP window re-triggered the lock overlay over unrelated apps, including Reels Blocker's own settings.
**Decision:** If the target's window is in PiP mode and not focused, the service only pauses media. Expanding the PiP brings YouTube into focus and the normal lock applies.

### ADR-002b — Gradle runs on JDK 21 (P2)
**Context:** Robolectric's SDK 36 sandbox requires Java 21.
**Decision:** JDK 21 is required to run Gradle (CI already uses Temurin 21; locally Android Studio's bundled JBR works). Bytecode target stays Java 17.

### ADR-036 — PIN is a PBKDF2 hash in its own never-backed-up file (P3)
A 4–8 digit PIN is hashed with PBKDF2-HMAC-SHA256 (120 000 iterations, 16-byte random salt,
constant-time compare) in `core:security` and stored in `datastore/pin.pb`, which the backup allowlist
excludes. Online guessing is limited in the domain: 5 tries, then 30 s, doubling per round up to
15 min, with deadlines on the trusted clock. A correct PIN opens a 5-minute in-memory `AuthSession`.
Argon2id and biometric unlock stay in P4 (ADR-021). If a backup restores `authRequired` without a PIN
file, `AuthSession` treats "no PIN" as authenticated, so nobody is locked out of their own settings.

### ADR-037 — One `PinGate` per screen retries the guarded change (P3)
Every change that can relax protection goes through `GuardedPolicyUpdate` (PIN session + commitment).
Screens run it through a per-view-model `PinGate`: "needs PIN" opens the PIN pad and the *same* change
is retried after a correct PIN, instead of a dead-end "unlock first" message. A commitment lock is
reported, never bypassed.

### ADR-038 — Stats in Room, numbers only, 90 days (P3)
`stats.db` holds one row per counting period (Shorts watched, watch time, Shorts blocked, limits
reached). It is in the backup allowlist; it contains no titles, ids or URLs. Rows older than 90 days
are pruned once per period. A blocked Short is counted once per blocking episode (the BACK, BACK, HOME
escalation within 2 s).

### ADR-039 — Protection-stopped alert: service callback + 15-minute watchdog (P3)
When the service is unbound while protection is on, it posts one high-importance notification
("Shorts aren't being blocked"). Because OEM battery savers can kill the process without a callback,
a WorkManager periodic job (15 min, the platform minimum) re-checks and posts or clears the same
notification. Notifications need the Android 13 permission, asked in onboarding and optional.
Battery-optimization exemption is offered through the system list (the direct request is restricted
by Play policy), with OEM-specific instructions for vivo/iQOO, Xiaomi, OPPO/realme/OnePlus, Samsung
and Huawei/Honor.

### ADR-040 — Address-bar fallback for unverified browsers (P3)
If none of a browser target's address-bar ids yields text, the detector asks the screen for the first
*editable native* text field containing "youtu", via a breadth-first walk of at most 200 nodes that
never enters a WebView, so a URL typed into a web page can't trigger blocking. The structured URL
matcher still decides. This makes Firefox, Samsung Internet, Edge, Opera, DuckDuckGo, Vivaldi and the
five browsers added in P3 work even if their guessed ids are wrong; it costs one bounded walk per
throttled event in those browsers only.

### ADR-041 — Brand type and motion (P3)
Plus Jakarta Sans (SIL OFL 1.1) is bundled as one 176 KB variable font; weights come from the `wght`
axis. Signature motion: progress rings animate with a spring, counters roll, the active-protection
ring breathes (2.4 s), sub-screens slide from the end edge and tabs cross-fade. Everything collapses to
instant changes with the in-app "Reduce motion" switch or when the system animator scale is 0.

### ADR-042 — Subtle glass: frosted bars only, via Haze (P3 UI pass)
The phone navigation bar and the top bars of Schedules and Lock & PIN are frosted glass over the
content scrolling beneath them, using Haze 2.1 (`haze` + `haze-blur`, Apache 2.0, checksum-pinned).
Cards, dialogs and text panels stay solid so text contrast never depends on what scrolls behind.
Android 12+ blurs live (RenderEffect); Android 8–11 get a 95 % tint. A "Reduce transparency" setting
draws the bars solid. Screens only use `GlassState`/`glassSource`/`glassSurface` from the design
system, so the library can be swapped without touching features.

### ADR-043 — Adaptive layout from the window size (P3 UI pass)
The app frame reads the window size once (`ReelsWindow`, Material breakpoints 600/840 dp): compact
phones get the floating glass bottom bar; medium/expanded windows and landscape phones (height < 480 dp)
get a navigation rail. Single-column screens are capped at 640 dp and centred; on expanded windows
Home splits into status and settings panes and Stats shows its four totals in one row. In landscape
the hero ring shrinks to 132 dp and the Blocked overlay scrolls.

### ADR-044 — Screenshot tests with Roborazzi, recorded not enforced in CI (P3 UI pass)
`app/src/test/.../ScreenshotTest` renders 21 screens across phone (dark/light), 200 % font, tablet,
landscape and solid-bar variants through the real app frame. Goldens live in
`app/src/test/screenshots` (`./gradlew recordRoborazziDebug`) and are compared locally with
`./gradlew verifyRoborazziDebug`. A plain `test` run (CI) only renders them, because font
antialiasing differs between the Windows dev machine and Linux CI runners and would cause false failures.

### ADR-045 — Charcoal and ember palette with a soft glow (P3 UI pass)
The violet/navy palette is replaced by charcoal surfaces and an orange accent, following the
user's reference design. Dark theme: `#0C0C0E` background, `#151518` cards, `#FF8A1F` primary;
light theme: warm `#FBF8F5` with `#B04A00` primary so white-on-orange text passes AA. Tonal keys are
charcoal with orange glyphs. The glow is a translucent halo under progress arcs and an orange-tinted
shadow on selected cards and the primary button (colored shadows draw on Android 9+). Warnings move
to yellow so they stay distinct from the accent; in light mode that yellow is darkened for contrast.
Orange is far from YouTube red, so the branding rule in PLAY_COMPLIANCE still holds.

### ADR-046 — Browsers that hide the path: page element ids, not page text (P3 reliability)
Device testing on 2026-12-02 (Pixel 4a, Android 13) showed: Firefox 160 moved its address bar to a
Jetpack Compose toolbar whose URL is only in the content description of a node tagged
`ADDRESSBAR_URL_BOX` (Compose tags aren't Android view ids, so id lookup can't find them); Edge 158 and
Samsung Browser show only the host. Rules gain `urlBarTags` (read by a bounded walk of native views)
and `youtube.webShortsIds`, HTML element ids present only on YouTube's mobile Shorts page, checked in
the web view when the address bar shows a bare YouTube host (bounded to 600 nodes; ids only, never
text). Chromium's former page-URL extra is not present in these versions. Samsung Browser exposes
neither the path nor its web content to accessibility services, so it is not supported; Settings shows
a notice when it is installed. Bare-host detections carry no fingerprint, so in limit mode a Short
revisited in those browsers counts again.

### ADR-047 — Liquid glass dock replaces the frosted bars (supersedes ADR-042's look)
Device review showed the ADR-042 bars didn't read as glass: a 72 % tint over a dark theme left only a
faint smudge. The phone navigation is now a floating capsule dock (64 dp, 24 dp side margins, above
the system navigation area) rendered with Haze's liquid-glass module (`haze-glass` 2.1, replacing
`haze-blur`): Squircle refraction at the edges, specular rim, edge shadow, a light 16 % (dark) / 45 %
(light) white tint and an 18 dp centre frost so labels stay legible over busy content. Pressing lights
the glass. Top bars are solid on the page color again: with nothing scrolled under them glass read as
a grey slab, and iOS likewise reserves the effect for floating controls. Full optics need Android 13+
(runtime shaders); older versions get blur and tint; "Reduce transparency" draws the dock solid.

### ADR-048 — Liquid glass on every element, over an ember backdrop (extends ADR-047)
Requested after ADR-047: the whole app, not only the dock, should look like liquid glass. Glass only
reads as glass when something colorful sits behind it, so every screen (and the blocked overlay) now
draws on `GlassBackdrop`: the page color with three soft ember orbs (orange/amber on charcoal in dark,
peach in light), which is the single Haze source. Cards, banners, buttons, chips (`ReelsChip`), the
segmented control (`ReelsSegmented`), PIN pad keys, step buttons and top bars use `Modifier.glass()`:
the same optics as the dock with a stronger 22 dp centre frost so body text keeps its contrast.
Selected and primary elements are orange-tinted glass; small shapes on glass (icon circles, ring
tracks, badges) are translucent (`GLASS_FILL_ALPHA` 10 %) instead of solid. Material dialogs stay
solid: they must stand out from everything behind them. "Reduce transparency", or any element drawn
outside a backdrop, falls back to a solid surface.

### ADR-049 — Signed remote rule updates from GitHub (closes the P4 "remote rules" item)
When YouTube changes its layout, detection can break until a new APK ships. Installed apps now fetch
`rules/remote-rules.signed.json` from this repository's `main` branch (`raw.githubusercontent.com`) once a
day on any network (WorkManager, 24 h, exponential backoff) and on demand from Settings. The envelope
carries base64 rules JSON and an Ed25519 signature (Tink `Ed25519Verify`, works on API 26) over a
context string plus the payload; the private key stays offline with the maintainer
(`scripts/rules/sign_rules.py`), public keys live in `RulesPublicKeys` keyed by id for rotation. Accepted
only if the signature verifies, `RuleSetValidator` passes, `minAppVersion` fits and the version is strictly
newer (rollback protection); otherwise the active rules stay. The accepted envelope is stored in
`noBackupFilesDir` and re-verified on start. Transport is a plain `HttpURLConnection` GET (no new HTTP
dependency, no redirects, 15 s timeouts, 360 KB cap, HTTPS only, no identifiers sent). No certificate
pinning: GitHub rotates certificates without notice, so pins would risk silently stopping updates, and
integrity already comes from the signature, so a network attacker can at most withhold updates. The app
now holds INTERNET for this single purpose; blocking never waits on the network. GitHub (or anyone who can
push to `main`) controls availability but cannot forge rules without the offline key.

### ADR-050 — Custom selection tiles and capsule switch (extends ADR-048)
Material's radio buttons and switch looked generic on the glass UI. `ChoiceRow` is now a tile per option:
selected = accent-tinted glass, 1.5 dp accent outline, filled gradient icon square with a soft glow and a
round check mark that springs in; unselected = faint frosted tile with an empty ring. A 0.98 press scale
gives touch feedback. `ReelsSwitch` (52 × 32 dp) replaces Material `Switch`: frosted track with a hairline
edge when off, accent gradient with glow when on, white thumb with a shadow on a spring. Both are purely
visual inside `selectable` / `toggleable` rows, so semantics and touch targets are unchanged, and both snap
instead of animating when "Reduce motion" is on. Row dividers on glass are 8 % `onSurface` hairlines.

### ADR-051 — Instagram Reels, one shared limit
Reels Blocker now treats Instagram Reels like YouTube Shorts. **Scope: Reels only.** The Instagram app's
Reels viewer (`clips_viewer_view_pager`, `root_clips_layout`, `clips_viewer_container`; device-verified on
Instagram 457 on a vivo, 2026-12-07) is closed with the same Back/Home escalation. This covers the Reels
tab and a Reel opened from the feed or a DM. The home feed, Stories (internally `reel_*` ids, deliberately
not used), DMs and profiles keep working. In browsers, `instagram.com/reel/ID` and `/reels/` are blocked;
`/reelsfan` (a profile) is not, because a prefix ending in `/` matches its bare form but never a longer
word.
**One shared limit** (replaced by ADR-053)**:** a Reel counted against the same daily count or time allowance as a Short. "Lock all of
YouTube" still locks only YouTube, and Instagram Reels stay blocked during that lock. Instagram as a whole
is never locked, which keeps the "Reels only" promise.
**Stats:** totals stay combined. A `PlatformShare` (watched, watch time, blocked) records Instagram's part,
so the Stats tiles show "YouTube N" and "Instagram M" lines once Instagram has been seen. This needs Room schema 2
(an auto-migration adds three columns with default 0).
**Rules schema:** a new optional `instagram` URL rule, validated against `ALLOWED_INSTAGRAM_HOSTS`
(`instagram.com`). APP targets may now be YouTube clients or exactly `com.instagram.android`, so remote
rules still can't point the blocker at arbitrary apps. Each `Detection` carries a `ShortsPlatform`. Rules
v3 (bundled and remote) set `minAppVersion` 2000 (app 0.2.0): older apps reject v3 and keep v2.
**Known gap:** Edge and Samsung Browser show only the host in their address bar. Without Instagram-specific
page ids (`webShortsIds` is empty for now), Reels in those two browsers aren't blocked yet. A rules update
can add the ids later, without a new APK.

### ADR-052 — Choose which apps to block
Users can block YouTube Shorts, Instagram Reels, or both: two switches under "Block on" on Home.
`BlockingPolicy.platforms` holds the choice. It is stored as *exclusions* (`excludedPlatforms`, by enum
name), so existing users, and any platform added later, are blocked by default. At least one app always
stays on: the master switch is the way to pause blocking, and a tampered "everything excluded" reads back
as "block all". Switching an app **on** only strengthens protection, so it is always allowed, even under a
commitment lock. Switching one **off** while protection is on counts as relaxing, so it needs the PIN and is
refused during a commitment lock (same rule as changing the mode). The engine treats a switched-off app's
Short or Reel as an ordinary screen: not counted, not blocked, never locked. The service also stops
watching that app's own package. Browsers stay watched because they serve both sites. A switched-off app's
views never reach its counter.

### ADR-053 — A mode, limit and lock per app
Replaces ADR-051's shared limit. YouTube and Instagram each have their own mode (block all, daily count,
or time allowance), their own count or watch time, and their own lock. Each app has its own card on Home
(ADR-054).
**Model:** `BlockingPolicy.instagramMode` sits next to `mode` (YouTube's). `UsageCounter.instagram` is a
`PlatformUsage` (count, watch time, lock). `forPlatform` projects the policy and counter onto one app's
view, so `UsageCounterReducer` and `BlockingStateCalculator` run unchanged per app, and `withPlatform`
writes the result back. `ObserveBlockingStateUseCase.all()` yields `BlockingStates` (one per app); the
engine picks the state of the platform each detection belongs to.
**Shared, on purpose:** the master switch, activation delay, schedules, the daily/weekly period and its
emergency-unlock budget. One emergency unlock clears every app that is locked and uses one unlock.
**Instagram has no "lock the app" action:** when its limit runs out, only Reels are blocked (ADR-051's
"Reels only" promise). "Lock all of YouTube" stays a YouTube-only option.
**Storage:** new optional proto fields (policy 8, counter 8–10). Older stores have none, so Instagram
starts with a copy of the YouTube mode and an empty counter. Onboarding sets the chosen mode for both
apps. Stats "on track" judges each app's share against its own mode.

### ADR-054 — One card per app on Home
Many users are parents who are not technical. Home used to spread one app's settings over three places:
the "Block on" switches, an app selector and the Mode section, which applied only to the selected app.
Now each app has one card under "What to block". The card holds the app's on/off switch, then "How
strict" (a Block all / Daily limit / Time limit picker with a one-line explanation), its limit stepper
and, for YouTube on a daily limit, a "Pause all of YouTube at the limit" switch. A switched-off app's
card folds down to its switch. While blocking runs, the card's subtitle shows that app's live status.
The top card stays the summary: master switch, and a ring for the app that matters most right now (a
locked app first, then one that is counting). With both apps on, its status names the app ("YouTube: 7 /
10 watched"); when both block everything it says "Shorts & Reels are blocked".

### ADR-055 — For yourself or for your child
Many users are parents. Setup now asks "Who is this phone for?" (Myself / My child), and Lock & PIN can
change it later. `LockSettings.audience` stores the choice (proto field 4 of the lock, by enum name;
absent or unknown reads as "Myself"). Blocking works the same either way; a child's phone differs in:
**Unlocks:** with a PIN set, emergency unlock asks for the PIN instead of the wait-and-type sentence
(`EmergencyUnlockDenied.NeedsPin`, handled through the same `PinGate` prompt). Turning blocking off and
relaxing settings already need the PIN.
**Parent PIN banner:** until a PIN exists, Home shows "Set a parent PIN" with a button to Lock & PIN.
**Wording:** Home's tagline speaks to the parent, and the blocked screen says "Time for a break".
**Tips:** Lock & PIN lists what the app can't do alone: set a PIN the child doesn't know, lock Settings
with the phone's app lock, use Google Family Link for full control.
**Switching:** making it a child's phone only adds protection, so it is always allowed. Going back to
"Myself" is a relaxing change: it needs the PIN and is refused during a commitment.
**Not included:** uninstall protection (device admin) was left out on purpose, and alerts still show only
on the phone itself, because telling another phone would need an account or a server.

### ADR-056 — Keeping the blocker alive on vivo, Xiaomi, OPPO and Huawei
On these phones the maker's own battery manager force-stops apps it thinks are idle, and a
force-stopped app also loses its accessibility switch, so users had to turn Reels Blocker on again
and again. An app can't re-enable its own accessibility service (that needs `WRITE_SECURE_SETTINGS`
over adb), so two things make it rarer:
**Guide:** `PhoneBrand.of(Build.MANUFACTURER)` picks numbered steps for the brand (auto-start, the
maker's battery setting, locking the app in Recents). "Open phone settings" tries the maker's own
screens (for example vivo's `BgStartUpManagerActivity`, device-verified) and falls back to the app's
settings page. The steps show on the onboarding battery page even when Android reports no
restriction, in Settings → Reliability, and behind "Stop this from happening" on Home's "Protection
is off" banner.
**Keep-alive notification:** a silent, minimum-importance "Reels Blocker is on" notification makes the
accessibility service a foreground service (`specialUse` type on Android 14+), which these battery
managers are much less likely to close. It is a Settings switch, stored as phone default / on / off;
the default is on for brands whose manager closes apps (not Samsung, whose sleeping apps are fixed in
battery settings). If a phone refuses the foreground start, blocking carries on without it.
**Recents (device-verified on the vivo, 2026-12-21):** swiping Reels Blocker out of Recents turns its
accessibility switch off even while the keep-alive service runs and the process survives. vivo
writes the setting itself, so no in-app fix exists. The vivo guide's lock step now says why it matters,
and the "blocking stopped" alert still fires.

### ADR-057 — Stats chart: watched or blocked, with readable dates
The daily chart plotted only Shorts and Reels *watched*. With blocking on, almost all history is
*blocked*, so the 7- and 30-day charts looked empty except for one day (or said "nothing watched"),
and users thought past days were lost. The card now has a Watched | Blocked switch; until the user
picks one it shows Blocked when nothing was watched in the range. The selected-bar header shows the
full date (30-day bars mostly have no axis label), and axis labels may spill over their empty
neighbours instead of being clipped to one character.

### ADR-058 — Facebook Reels
Facebook is a third app next to YouTube and Instagram, with its own card on Home, its own mode,
count, watch time and lock, and its own line in Stats. **Scope: Reels only**, like Instagram: the feed,
Stories, Marketplace and Messenger keep working, and Facebook is never locked as a whole.
**Detection without view ids:** the Facebook app (`com.facebook.katana`, 588 on a vivo, 2026-12-08)
strips its resource ids ("(name removed)"), so the YouTube/Instagram view-id signals can't work. A new
signal kind, `DESCRIPTION`, matches a visible node whose accessibility description is *exactly* a
value. The Reels viewer has a full-screen node described "Reel" (weight 1.0), plus "Tap to show video
controls" (0.3, not enough alone). Exact matching keeps "Reels, tab 2 of 5", the "Reels" heading and
"View <author>'s reels" from counting. The service uses the platform's own
`findAccessibilityNodeInfosByText` and then compares exactly, so no tree walk runs in our code. The
fingerprint (WEAK) is the description containing "'s reels", i.e. the author; it is read and hashed in
memory only, like the other fingerprints.
**Counting swipes (daily limit):** without view ids, Facebook's scroll events could not be tied to the
Reels list, so every swipe was dropped and a new author looked like a redraw of the same Reel. Only
the first Reel of each visit counted, and once the limit was reached the next Reel stayed open until
Facebook was reopened. Device capture (2026-12-08): a swipe to the next Reel scrolls an
`androidx.recyclerview.widget.RecyclerView` (indices like 1→2, never settled), switching tabs scrolls a
`ViewPager`. `AppTarget.feedScrollClasses` names the RecyclerView; its scrolls are forwarded as "a swipe
happened" with their indices dropped, so the weak author fingerprint decides "new Reel". Two Reels in a
row from the same author still count as one.
**Known limits:** descriptions are in the phone's language, so the bundled rule only works with an
English Facebook UI; a rules update can add translations. The home feed was not captured on a device
yet: a feed Reel opened full screen should match, an inline feed video should not.
**Browsers:** `facebook.com/reel/ID` and `/reels/` (`ALLOWED_FACEBOOK_HOSTS` = `facebook.com`).
**Storage:** policy proto field 9 (`facebookMode`, absent = YouTube's mode), counter fields 11–13,
Room schema 3 (auto-migration adds three `facebook*` columns, default 0). Existing users have
Facebook switched on after the update, as `excludedPlatforms` lists only what they turned off.
**Rules:** bundled rules v4 need app 0.3.0 (`minAppVersion` 3000), since older apps don't know
`DESCRIPTION`. The signed remote rules stay at v3 until they are re-signed.

### ADR-059 — TikTok (and Douyin), the whole app
TikTok is a fourth app with its own card on Home, mode, count, watch time, lock and Stats line. Unlike
the others it is **blocked as a whole**: TikTok is almost entirely a short-video feed, and it was not
installed on the test phone, so no screen could be captured to pick out "only the feed". The card
covers TikTok (`com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`), TikTok Lite
(`com.zhiliaoapp.musically.go`) and Douyin / Douyin Lite (`com.ss.android.ugc.aweme(.lite)`; Douyin
Lite 41.4 is on the vivo).
**Detection:** a new signal kind `ANY_SCREEN` (value `*`) matches every screen of the app. The
validator allows it only for `TIKTOK_APP_PACKAGES`, so remote rules can never use it to shut down an
arbitrary app. In browsers, `SiteUrlRule.wholeSite` makes every page of `tiktok.com` and `douyin.com`
a short (only the tiktok rule may set it); `/video/ID` gives a strong fingerprint, and a bare host in
Edge or Samsung Browser is enough.
**Limits:** "Block all" closes TikTok whenever it opens. A time limit counts time anywhere in TikTok. A
daily video count needs swipes: `eachSwipeIsAShort` makes every forwarded swipe the next video, since
TikTok screens offer no fingerprint. Which view scrolls on a swipe was not captured (two recording
attempts on Douyin Lite saw no Douyin events), so `feedScrollClasses` is empty and, until a rules
update names it, a daily count counts about one video per visit. A time limit is the better mode
for TikTok for now.
**Storage:** policy proto field 10, counter fields 14–16, Room schema 4 (adds `tiktok*` columns).
Existing users have TikTok switched on after the update. Bundled rules v5 need app 0.4.0
(`minAppVersion` 4000), since older apps don't know `ANY_SCREEN` or `wholeSite`.

### ADR-060 — Liquid glass PIN prompt
The "Enter your PIN" prompt now has the same liquid glass as the navigation dock. A dialog is a
separate window that glass can't sample, and over the plain ember backdrop the glass looked frosted
rather than liquid: there was nothing to bend. So the prompt copies the screen underneath with
`PixelCopy` when it opens and refracts that copy, under a light scrim, so the app's own cards and text
bend through the card like content through the dock. The keypad keys bend only the ember glow
(a second glass source without the copy), so app text never shows through the digits. The card uses the dock's light
frost (18 dp), has 32 dp corners, is at most 420 dp wide, and fades and scales in over 260 ms. Until
the copy is ready, or if it fails, the ember backdrop shows. With "Reduce transparency" on, the glass
draws solid. Back and Cancel still dismiss it. PIN setup reuses `PinEntry` unchanged.

### ADR-061 — Every dialog is liquid glass
All dialogs now look like the PIN prompt (ADR-060). `GlassDialog` in core/ui holds the shared part:
a full-screen dialog window that copies the screen underneath and refracts it through the card, with
the ember backdrop as fallback, a fade-and-scale entrance, and glass elements on the card refracting
only the ember glow. Tapping outside the card or Back dismisses it. `GlassAlertDialog` is a drop-in
for Material's `AlertDialog`, with the same slots and layout (icon, title, text, buttons at the end) on
a 28 dp glass card. It replaces the time picker, keep-alive guide, emergency unlock, disclosure,
commitment confirmation, schedule editor and licences dialogs. "Reduce transparency" still draws solid.

### ADR-062 — Hardening from the full-project review
Five fixes from the December 2026 review:
1. **Per-app locks outside YouTube's schedule.** `BlockingStates.isIdle` looked only at YouTube, so
   once YouTube was outside its schedule every event was dropped, even while Instagram, Facebook or
   TikTok was locked. Idle now means all four apps are off, pending or outside their schedule.
2. **PIN and lock screens are protected.** `SecureWindow` (core/ui) sets `FLAG_SECURE` (no
   screenshots, recordings, casting or recents thumbnail), hides other apps' overlays on Android 12+
   (`HIDE_OVERLAY_WINDOWS`, declared in core/ui's manifest), and drops touches while the view is
   obscured. It covers the PIN prompt's dialog window and the Lock & PIN screen, including PIN setup.
3. **Lock state is no longer backed up.** `settings.pb` holds the commitment lock, "PIN required"
   and child mode. Restoring an old copy (`adb restore` on Android 8–11, or a cloud restore) could
   end a commitment, or bring back "PIN required" without `pin.pb`, leaving child mode with no PIN.
   Backups now hold `stats.db` only. Settings start fresh on a new phone.
4. **PIN checks run one at a time.** The hash check is slow, and parallel guesses read the same
   attempt count and were recorded as one failure. A process-wide mutex serialises checks. The
   lockout cap is raised from 15 minutes to the documented 1 hour.
5. **Time credited across a reboot is always capped.** With automatic time on, credited downtime was
   uncapped. Moving the clock while offline and switching automatic time back on could end a lock.
   The cap is now uptime + 12 hours with automatic time on (30 minutes with it off). A phone that was
   really off longer keeps its lock that much longer.

### ADR-063 — Test timeouts, an app-aware Blocked screen, and large-text fixes
- **Test timeouts.** A hung test once ran for two hours. `QualityConventionPlugin` now sets
  `junit.jupiter.execution.timeout.default = 2 m` (each JUnit 5 test) and a 10-minute `timeout` on
  every `Test` task, which also covers the Robolectric/JUnit 4 tests.
- **The Blocked screen names the closed app.** `BlockerHost.perform` now receives the detected
  platform. The overlay shows that app's own lock (ADR-053), not YouTube's, and its wording names
  the app and what its short videos are called ("Reels are paused until your lock ends. The rest of
  Instagram still works."). Without a timed lock it says the app is blocked right now, instead of
  falling back to "YouTube is paused".
- **Dock labels at large text.** The dock keeps its fixed height (screens pad by it), so its labels
  scale with the system font only up to 130% and stay on one line. Icons carry the meaning and
  TalkBack reads the full label.
- **PIN setup scrolls.** The setup card stays centred when it fits and scrolls when it doesn't
  (landscape, large text), so the confirm key is always reachable.

### ADR-064 — Blocking accuracy: crash guard, full watch time, per-app charging
- **Crash guard.** The controller's scope has a `CoroutineExceptionHandler`, and each evaluation
  catches runtime errors, so one bad screen or rule logs a warning instead of crashing the service
  (a crashed accessibility service stays off on some phones).
- **Full watch time.** In allowance mode the engine asks for a re-check every 5 s while a Short is
  on screen, so a Short playing untouched counts in full (it used to count only up to 10 s after
  the last screen change). The stretch between the last event and leaving the app now counts too.
  `openScreen` returns nothing while the screen is off, so ticks never count a dark screen.
- **Per-app charging.** `TrackerEvent.WatchTime` carries the platform of the visit it was spent in
  and `EngineOutput.usagePlatforms` passes it on, so time flushed when switching apps is charged to
  the app that was left, under that app's own allowance (ADR-053).
- **Swipe bursts collapse.** Events wait in a per-package slot; a burst becomes one evaluation of
  the latest screen, keeping the burst's scroll signal, instead of queueing every event.
- **Clock jumps can't wipe stats.** Each daily prune drops at most 7 of the oldest days.
- **No false "detection may need update".** Escalation exhaustion is ignored when the app isn't
  focused (split screen, picture-in-picture), where it's covered instead of navigated away.

### ADR-065 — TalkBack and accessibility fixes
- **PIN dots** are one node that reads "3 digits entered" and is announced politely as digits change.
- **Chips** in a one-of grid (`ReelsChipGrid`) are radio buttons ("radio button, 2 of 6"); toggles
  such as schedule days stay checkboxes (`ReelsChip(role = …)`). Chips are 48 dp tall, the minimum
  touch target (were 40).
- **Emergency unlock field** has a label, "Type the sentence", instead of a bare edit box.
- **Home hero headline** is a polite live region, so a change of state is announced. The status line
  under it ticks and is deliberately not one.
- **Dialog text scrolls** in `GlassAlertDialog`, so long text at large font keeps the title and
  buttons in view.
- **Blocked screen** follows the user's Reduce motion, Reduce transparency and wallpaper-color
  settings (and the system's Remove animations), and TalkBack reads its countdown as
  "1 hour 23 minutes" rather than "1:22:59". `blocker:service` now depends on `core:ui`.

### ADR-066 — Engineering cleanup: migration tests, empty modules, release safety
- **Room migration tests.** `StatsMigrationTest` (Robolectric) builds a version 1 database from the
  exported schema, migrates it to the latest and checks the stats survive with the new per-app
  columns at zero, and validates every single step against its schema. Schemas are test assets.
- **Empty modules removed.** `:feature:allowance` and `:feature:blocked` had no code: allowance mode
  lives in `:feature:home`, and the Blocked screen is the service's overlay (ADR-010b).
- **HomeScreen split.** The 1,003-line file is now `HomeScreen.kt` plus `HomeHero.kt`,
  `HomeBanners.kt`, `HomeCards.kt` and `HomeDialogs.kt`; no behaviour change.
- **Unsigned releases fail.** `packageRelease` / `signReleaseBundle` stop with a message when the
  upload key isn't configured, unless `-Preels.allowUnsigned=true`.
- **versionCode follows the documented scheme:** 0.4.0 is 40_000 (was 4_000).
- **Compose stability config** lists only the read-only `List`, `Set` and `Map`, not every
  `kotlin.collections` type (which made mutable collections count as stable).
- **PIN setup is deliberately not restored after process death.** Restoring it would write the
  first-entered PIN into the saved-instance state, which the system stores outside the app; starting
  setup again is the safer behaviour.

### ADR-067 — Schedules during a commitment, same-author Reels, more browsers
- **Schedules can't be escaped by moving the clock during a commitment lock.** While a commitment
  is active, schedule windows are evaluated on `TrustedClock.steadyNow`: the commitment's
  checkpoint wall time carried forward by the monotonic clock, so a manual clock change has no
  effect until the next reboot. Checkpoints within a boot carry that steady time forward instead of
  re-reading the wall clock, so a changed clock never becomes the new anchor. Without a commitment,
  schedules still follow the phone's clock (they describe the user's day).
- **Back-to-back Reels with the same weak fingerprint count.** A weak fingerprint (the author on
  Facebook, the length on YouTube) isn't unique. A swipe after which it stays unchanged for the
  whole swipe window is a move to the next Reel. A swipe that snapped back may count once too; the
  error is on the side of blocking sooner.
- **More browsers.** Bundled rules v6 add Chrome Dev/Canary, Brave Beta/Nightly, Edge Beta/Dev,
  Firefox Beta/Nightly and Opera Beta (Chromium and Mozilla default ids, unverified; an id that
  doesn't match falls back to the address-bar search, ADR-040). Samsung Internet stays unsupported:
  it exposes no page content. Facebook Lite and Instagram Lite draw their own UI without
  accessibility nodes, so they can't be detected.

### ADR-068 — Remote rules hardening and an honest threat model
- **Known packages only.** `RuleSetLoader.acceptRemote` refuses remote rules that name any package
  the bundled rules don't (`UnknownPackages`). The bundled list matches the manifest's `<queries>` and
  the accessibility config, so even a leaked signing key can't point the service at another app.
  New apps or browsers ship in a release.
- **Signed rules expire.** Remote rules must carry `expiresOn` (ISO date, UTC), not past and at most
  400 days away. Stored rules past it stop applying at the next check and the bundled rules take
  over. `sign_rules.py sign` stamps it (180 days by default, `--days`).
- **Stricter regex guard.** `SafeRegex` also rejects quantified alternation (`(a|ab)*`), repeat
  bounds over 99 and more than three unbounded quantifiers (`.*a.*b.*c.*`).
- **Passphrase on the signing key.** `keygen` encrypts new keys; `protect` encrypts an existing
  one in place. `REELS_RULES_KEY_PASSPHRASE` avoids the prompt.
- **THREAT_MODEL matches the code.** PINs use PBKDF2-HMAC-SHA256 (120 000 iterations), not
  Argon2id; `secure.pb` / `pin.pb` aren't encrypted at rest; there's no certificate pinning
  (ADR-049), BiometricPrompt, tamper detection or Play Integrity. Those are marked planned.

### ADR-069 — UI polish: readable glass, clearer modes, right-to-left chart
- **Text on glass is tested.** `GlassContrastTest` rebuilds the ember backdrop exactly as
  `GlassBackdrop` draws it on a tall phone screen, takes the brightest points under the glass tint,
  and requires 4.5:1 for body text and 3:1 for the accent. It found dark-theme secondary text at
  2.6:1 and orange text at 2.8:1 over the glow, so the dark orbs are 30 % dimmer and dark
  `onSurfaceVariant` is lighter (`Ink200`). The off switch's edge now uses `outline` (3:1 boundary).
- **Mode names:** "Block all", "Daily count", "Daily time" (were "Daily limit" and "Time limit",
  which read as the same thing).
- **Bar chart in right-to-left languages** draws and hit-tests bars in mirrored order, so taps,
  bars and the (already mirrored) labels line up.
- **Light warning colour** is golden amber `#8F6500` instead of olive `#7A5C00`, still AA.
- **No hand-joined text:** lists use ICU `ListFormatter`, and "Version %1$s", the overnight end
  time and the chart's spoken summary are single translatable strings. No translations are
  shipped yet: machine translations would be worse than English for a focus app's tone.
- **Screenshot goldens re-recorded.** Robolectric draws glass as milky white in dark mode, so the
  README keeps real-device screenshots rather than goldens.

### ADR-070 — Fixes from the Pixel 4a regression pass
- **Snackbars clear the dock.** Screens use `ReelsSnackbarHost`, which lifts the snackbar by
  `LocalBottomBarInset`; a plain `SnackbarHost` sat under the floating glass dock and was half hidden.
- **Shorts-only limits say why.** When a count or time limit closes a Short with BACK (no Blocked
  screen), the service shows "Today's Shorts limit is used up"; before, the Short just vanished.
- **Testing note:** `uiautomator dump` pauses other accessibility services while it runs, so the
  app briefly reports "Protection is off". Use screenshots when checking blocking on a device.

### ADR-071 — Fixes from the Galaxy S9 (Android 10) regression pass
- **Glass is solid on Android 11 and older.** Those versions can't blur, so the glass was a thin
  tint and text behind a dialog showed through it. `glassSurface` now draws the solid surface there,
  as "Reduce transparency" does. Android 12+ is unchanged.
- **Back gets time to work on slow phones.** Each event carries its lag (system delivery plus our
  queue). An episode waits `max(400 ms, 2 × lag)`, capped at 2 s, before escalating. On the S9,
  events arrived up to 1 s late and still showed the Short after BACK had been pressed, so the
  engine pressed BACK, BACK, HOME. Fast phones (lag ~100–200 ms) keep the 400 ms wait.
- **Floating YouTube players are never read**, so a vertical ad in picture-in-picture no longer
  counts as a Short. Under "pause all of YouTube", the lock closes any floating YouTube player with
  the window's accessibility "dismiss" action (media keys don't stop YouTube's ads), and so does
  any later event from one. Device-verified on a vivo V2405A (Android 17): a lock triggered in
  Chrome closed a floating YouTube video 47 ms later (`pip ... closed=true`, no pinned task left).
- **Docs:** Samsung Internet 29 shows the full address and is blocked fine; the "not supported"
  note in DETECTION_RULES applies to newer versions that show only the host.

### ADR-072 — Edges on solid glass; minutes snap to the step
- **Solid glass gets a hairline edge** (`outlineVariant`) when it's untinted and rounded. Glass is
  solid with "Reduce transparency" and on Android 11 and older (ADR-071), where an unselected chip or
  a − / + button had the same color as its card and disappeared. Tinted elements (orange buttons,
  selected chips) and square edge-to-edge bars stay unedged. Screenshot goldens re-recorded.
- **Daily time steps land on multiples of 5**, with 1 minute as the floor: 1 → 5 → 10 and
  15 → 10 → 5 → 1. Plain adding gave 1, 6, 11, 16…, so after going down to 1 the round values were
  gone.

### ADR-073 — Block YouTube channels by name
- **What:** Home → YouTube card → Blocked channels (moved from Settings so it sits with YouTube's other controls) opens its own screen (add field, "Blocked · n of 50" list with
  a monogram per channel, Undo after unblocking) and holds up to 50 names. In the YouTube app, a blocked channel's
  video page or channel page gets BACK (then the usual BACK, HOME escalation) with the message
  "You blocked this channel". It applies whenever YouTube's state is live, whatever the mode, and
  even with YouTube's Shorts switched off; it follows the master switch and schedules. It is not
  counted as a blocked Short.
- **Names, not handles:** YouTube draws the `@handle` but leaves it out of the accessibility tree
  (dumped on a vivo V2405A, YouTube 21.50.522). The display name is there: the owner's avatar on a
  video page ("<name> 6.77M subscribers") and the channel page's title text and header
  ("<name>, Verified"). The user types the name as shown; a leading "@" is dropped, case is ignored.
- **Matching:** only on a video page (`video_metadata_layout`) or a page with channel tabs
  (`tabs_bar_text_tab_view`). On a channel page the platform's own text search finds the title; on a
  video page that search misses the avatar's description, so the labels under `watch_list` are read
  with one bounded walk (about 70 nodes, capped at 200) shared by every name. A label counts when it *starts* with the name followed by nothing, a comma, or a space and a digit,
  and has no further " - " card separator. So a recommended video from a blocked channel doesn't close the
  video above it, and blocking "Mr" doesn't match "Mr Beast 300M subscribers". One " - " right after
  the name continues a dashed channel name: "CoComelon" matches "Cocomelon - Nursery Rhymes, Official
  Artist Channel 204M subscribers" (vivo, 2026-12-21); cards carry several separators. A channel
  page's title text must equal the name; its header description follows the label rule.
- **Stopping the video:** BACK alone left the video playing: YouTube shrank it to a floating
  window on the home screen. For a blocked channel the service now pauses media before BACK and,
  0.7 s later, closes any floating YouTube player (as "pause all of YouTube" does, ADR-071) and taps
  the in-app mini player's close button (`modern_miniplayer_close`), where the paused video could
  otherwise be played again without opening its page.
- **Device-verified** on the vivo V2405A (Android 17, YouTube 21.50.522): the channel page and a
  video page each closed with "You blocked this channel", no floating window was left, and
  YouTube's media session was inactive afterwards.
- **Guarding:** adding a channel only tightens protection and is always allowed; removing one goes
  through the PIN and commitment lock like any relaxing change.
- **Privacy:** the names are settings the user typed, stored in the policy (`StoredPolicy` field 11)
  and, like the rest of `settings.pb`, never backed up (ADR-062). Screen text read for matching stays inside one evaluation and only a
  yes/no leaves the matcher (THREAT_MODEL I1).
- **Not covered yet:** browsers, the Shorts player, other languages (untested; the name itself
  doesn't change, but the label shape might), and names that two channels share exactly.

### ADR-074 — Release readiness: alert, Recents tip, CI, 1.0.0
- **Alert opens Accessibility:** when the service was switched off, the "Shorts aren't being blocked"
  notification now opens Android's Accessibility settings directly and says what to tap. When the
  phone stopped the service instead, it still opens the app, whose banner explains the battery fix.
- **Recents tip:** on brands whose cleaner closes apps (`PhoneBrand.closesBackgroundApps`: vivo,
  Xiaomi, OPPO, Huawei), Home shows a one-time "Lock Reels Blocker in recent apps" banner once
  protection runs, because swiping the card away turns the service off (vivo, ADR-056). "Got it"
  stores `AppPreferences.recentsTipSeen` (`StoredPreferences` field 7).
- **CI:** `.github/workflows/ci.yml` runs ktlint, detekt, the debug build and every unit test on each
  push and pull request. Screenshot goldens are recorded on Windows, so CI compares them for
  information only and uploads the diffs. The three long-standing detekt findings were cleared
  (unused imports; two flat rule checklists and the layout file suppressed with reasons).
- **Play:** `versionName` 1.0.0 (`versionCode` 1 000 000) and the first "What's new" text in
  `fastlane/metadata/android/en-US/changelogs/`. Store paperwork: `docs/PLAY_COMPLIANCE.md`,
  `docs/PRIVACY_POLICY.md`. The minified release build was installed and onboarded on the vivo.

### ADR-075 — Ten micro-interactions
- **What:** toggle squash (`ReelsSwitch`), hold to confirm (emergency unlock), liquid heart (streak card on
  Stats, full at 7 days), expanding search (Blocked channels), skeleton handoff (Home, Stats), gliding pill
  (dock and `ReelsSegmented`), origin-aware menu (each blocked channel: Find on YouTube, Unblock), magnetic
  press (`PrimaryButton`, `ProgressButton`), button to progress (Settings, rules check) and scroll-speed tilt
  (cards on Home and Stats).
- **Where:** `core/designsystem/component/`: `ReelsPhysics`, `ReelsActionButtons`, `LiquidHeart`,
  `ReelsMenu`, `ExpandingSearch`, `Skeleton`.
- **Rules:** "Reduce motion" turns the movement off or into a short fade. Hold to confirm is a plain button
  for TalkBack, switch access and keyboards, which can't hold. Skeletons wait 120 ms, so a normal fast load
  shows none. The menu and search add a step to unblocking, which already asked for the PIN.
- **Fixed on the way:** the rules check result was cleared before its message was shown, which cut the
  message off.
