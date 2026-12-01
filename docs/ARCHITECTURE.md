# Reels Blocker — Architecture

Status: **v1 (pre-Phase 0, for review)** · Owner: `<<COMPANY>>` · Last updated: 2026-12-01

Reels Blocker is a consumer Android app that blocks or limits YouTube Shorts in the YouTube app
(`com.google.android.youtube`) and in YouTube opened in mobile browsers. It does this with an
`AccessibilityService` that **observes** the screen and **performs global actions** (BACK, HOME) or
launches its own Blocked screen. It never modifies YouTube, never uses root/VPN/DNS, and never
stores screen content. See [`BLOCKING.md`](BLOCKING.md) (Phase 2) for the runtime flows and
[`THREAT_MODEL.md`](THREAT_MODEL.md) for security, [`DECISIONS.md`](DECISIONS.md) for ADRs.

---

## 1. Principles

1. **One source of truth for "block right now?"** — a pure function
   `BlockingStateCalculator(policy, counter, clock) -> BlockingState`. UI, service, tile and widget
   all observe the same `Flow<BlockingState>`.
2. **Timestamps, not timers.** The activation delay, cooldowns and locks are stored as instants
   (plus an elapsed-realtime anchor for anti-tamper). No running process is needed for a timer to
   "elapse". AlarmManager only *notifies*; it never decides.
3. **Pure Kotlin core.** `core:model`, `core:domain`, `core:common` and `blocker:engine` have no
   `android.*` imports and are covered by fast JVM tests (≥ 85–90 % coverage).
4. **Thin Android adapters.** The accessibility service wraps the active window in a lazy
   `ScreenQuery` (targeted view-ID lookups) and passes it with event metadata to the engine
   (ADR-031). Strings never leave one engine evaluation; engine outputs carry booleans, scores and
   salted hashes only (enforced by `PrivacyTest`).
5. **Offline first.** Blocking works with no network permission in the path. The only network use is
   optional refresh of **signed** detection rules.
6. **Privacy by construction.** Only settings and aggregate counters are persisted. No titles, URLs,
   video IDs, channels, or other-app usage — ever.

---

## 2. Module graph

```mermaid
graph TD
    app[":app"]

    subgraph feature
        fHome[":feature:home"]
        fOnb[":feature:onboarding"]
        fSched[":feature:schedule"]
        fAllow[":feature:allowance"]
        fLock[":feature:lock"]
        fStats[":feature:stats"]
        fSet[":feature:settings"]
        fBlocked[":feature:blocked"]
    end

    subgraph blocker
        bSvc[":blocker:service"]
        bEng[":blocker:engine"]
    end

    subgraph core
        cUi[":core:ui"]
        cDs[":core:designsystem"]
        cDomain[":core:domain"]
        cModel[":core:model"]
        cCommon[":core:common"]
        cData[":core:data"]
        cStore[":core:datastore"]
        cDb[":core:database"]
        cNet[":core:network"]
        cSec[":core:security"]
        cTest[":core:testing"]
    end

    app --> fHome & fOnb & fSched & fAllow & fLock & fStats & fSet & fBlocked
    app --> bSvc
    app --> cData

    fHome & fOnb & fSched & fAllow & fLock & fStats & fSet & fBlocked --> cUi & cDs & cDomain & cModel

    cUi --> cDs & cModel
    cDomain --> cModel & cCommon
    bEng --> cModel & cCommon

    bSvc --> bEng & cDomain & cDs
    cData --> cDomain & cStore & cDb & cNet & cSec
    cStore --> cModel & cSec
    cNet --> bEng & cCommon
    cSec --> cCommon
    cTest -.test only.-> cDomain & bEng & cModel
```

**Change vs. the brief:** one extra feature module, `:feature:blocked`, holds the full-screen Blocked
screen (Section 6.3). It is launched by the service via an explicit intent declared in `:app`, so the
service doesn't depend on a feature module (ADR-019).

### 2.1 Dependency rules (enforced)

| Module kind | May depend on | Must not |
|---|---|---|
| `:feature:*` | `core:domain`, `core:ui`, `core:designsystem`, `core:model` | other features, `core:data`, `blocker:*` |
| `:core:domain`, `:blocker:engine`, `:core:model`, `:core:common` | pure Kotlin only | any `android.*` / AndroidX |
| `:blocker:service` | `blocker:engine`, `core:domain`, `core:designsystem`, `core:common` | features, `core:data` impls (gets repos via Hilt interfaces) |
| `:core:data` | storage/network/security modules + `core:domain` | features, UI |
| `:app` | everything (DI root, nav host) | — |

Enforcement: the `checkModuleGraph` task (registered by `reels.quality` on every module, wired into
`check`) fails on forbidden project edges; rules live in `build-logic/.../ModuleGraphRules.kt` with unit
tests. `:core:testing` is a pure JVM module (ADR-022) and is allowed only from test configurations.
Pure-Kotlin modules use the `kotlin("jvm")` convention plugin, so `android.*` can't even resolve.

### 2.2 Convention plugins (`build-logic/convention`)

| Plugin id | Applies |
|---|---|
| `reels.android.application` | AGP app, compile/target SDK, R8 full mode, signing from env, lint config |
| `reels.android.library` | AGP library defaults, consumer R8 rules, Robolectric unit tests |
| `reels.android.compose` | Compose compiler, BOM, compose lint, stability config |
| `reels.android.feature` | library + compose + hilt + navigation + `core:ui/designsystem/domain/model` deps |
| `reels.android.hilt` | Hilt + KSP |
| `reels.jvm.library` | pure Kotlin JVM, JUnit 5, Kover |
| `reels.android.room` | Room + KSP + exported schema dir |
| `reels.quality` | ktlint, detekt (+formatting), Kover filters, module-graph check (applied by all of the above) |

---

## 3. Layers & data flow

```
Compose UI ──UiEvent──▶ ViewModel ──▶ UseCase ──▶ Repository (interface in core:domain)
     ▲                     │                          │
     └──StateFlow<UiState>─┘                          ▼
     └──SharedFlow<UiEffect> (one-off)     core:data impl ─▶ DataStore / Room / Network
```

- **UDF**: each screen has an immutable `@Immutable data class XUiState`, a sealed `XUiEvent`, and a
  sealed `XUiEffect` (navigation, snackbars, haptics) delivered via a `Channel`-backed flow.
- **Service path**: `BlockerAccessibilityService` collects `ObserveBlockingStateUseCase()` and
  `ObserveRuleSetUseCase()` into in-memory `@Volatile` fields on a dedicated single-thread dispatcher.
  The hot path (`onAccessibilityEvent`) reads only memory.

```mermaid
sequenceDiagram
    participant OS as Android (a11y events)
    participant S as BlockerAccessibilityService
    participant Q as ScreenQuery (adapter)
    participant E as BlockerEngine
    participant D as core:domain
    OS->>S: TYPE_WINDOW_STATE_CHANGED (YouTube)
    S->>E: onEvent(ScreenEvent, query, cached BlockingState)
    Note over E: Off / Pending / OutsideSchedule → return at once, no lookups
    E->>E: EventThrottle (content changes ≥ 250 ms)
    E->>Q: hasViewId / readText (strongest signal first, short-circuit)
    E->>E: ShortsSessionTracker → UnseenShortShown / ShortViewed / WatchTime
    E->>E: ActionDecider (episodes, 400 ms re-check, 800 ms debounce)
    E-->>S: EngineOutput(decision, usageEvents, health, recheckIn)
    S->>OS: performGlobalAction(BACK / HOME) or LockApp (pause, HOME, BlockedActivity)
    S->>D: RecordUsageEventUseCase (async, persists counter)
    S-->>E: after recheckIn: onEvent(RECHECK, fresh query, state)
```

---

## 4. Key domain types (`core:model`, `core:domain`, `blocker:engine`)

| Type | Module | Purpose |
|---|---|---|
| `BlockingPolicy` | model | enabled, `activation: TrustedDeadline?`, `mode`, `dailyResetTime`, schedules, `LockSettings` (auth, commitment, emergency budget) |
| `BlockMode` | model | `BlockAllShorts` · `ShortsLimit(limit, minWatch, onLimit, lockDuration, trigger, warnAtRemaining)` · `TimeAllowance(allowance, onLimit, warnAtRemaining)` — sealed |
| `LockDuration` / `LimitAction` / `LimitTrigger` | model | `UntilDailyReset` · `Cooldown(d)` / `LockAllYouTube` · `BlockShortsOnly` / `OnNextShort` · `AtLimit` |
| `TrustedDeadline` | model | wall deadline + boot count + elapsed deadline + checkpoint (ADR-012) |
| `UsageCounter` | model | `period`, `periodEnds: TrustedDeadline`, `shortsCount`, `watchTime`, `lock`, `emergencyUnlocks` |
| `UsageEvent` / `UsageEffect` | model | engine → domain facts / domain → UI effects (warnings, limit reached) |
| `BlockingState` | model | `Off` · `Pending(remaining)` · `OutsideSchedule` · `Active.AllShorts` · `Active.Counting(…)` · `Active.Allowance(…)` · `LockedOut(remaining, action)` |
| `TimeSource` | common | wall clock, elapsed realtime, zone, boot count, auto-time flag (port) |
| `TrustedClock` | domain | tamper-resistant deadline arithmetic over `TimeSource` (ADR-012a) |
| `BlockingStateCalculator` | domain | pure `(policy, counter) -> StateEvaluation(state, recheckIn)` |
| `UsageCounterReducer` | domain | pure counter transitions: period rollover (ADR-012b), counting, locks, allowance |
| `ProtectionGuard` | domain | PIN gate, commitment lock (≤ 30 days), emergency-unlock budget |
| `DetectionRuleSet` | engine | versioned rules: YouTube URL rule, `APP`/`BROWSER` targets, fingerprints, kill switch; `RuleSetLoader`/`RuleSetValidator` |
| `ScreenEvent` + `ScreenQuery` | engine | event metadata + lazy window lookups (ADR-031) |
| `ShortsDetector` | engine | strategy: `AppScreenDetector` (weighted, short-circuit), `BrowserUrlDetector` (`YouTubeUrlMatcher`) |
| `ShortsSessionTracker` | engine | detections over time → `UnseenShortShown` / `ShortViewed` / `WatchTime` (ADR-027) |
| `ActionDecider` | engine | `Back` · `Home` · `LockApp` with episodes, escalation and loop protection (ADR-028) |
| `BlockerEngine` | engine | façade the service calls on its evaluator thread |

State machine (from the brief, implemented by `BlockingStateCalculator` + counter transitions):

```mermaid
stateDiagram-v2
    [*] --> Off
    Off --> Pending: switch ON (delay > 0)
    Off --> Active: switch ON (delay = 0)
    Pending --> Active: delay elapsed
    Active --> Warning: count ≥ limit − warnAt
    Warning --> LockedOut: count ≥ limit
    LockedOut --> Active: reset time / cooldown ended (counter = 0)
    LockedOut --> Active: emergency unlock (friction)
    Active --> Off: switch OFF (PIN if locked)
    Warning --> Off: switch OFF (PIN if locked)
    LockedOut --> Off: switch OFF (PIN; denied while commitment lock active)
```

---

## 5. Storage

| Store | Contents | Encryption | Backup |
|---|---|---|---|
| Proto DataStore `settings.pb` | policy, mode, delays, UI prefs, consent flags | none (non-sensitive) | **included** (settings only) |
| Proto DataStore `secure.pb` | PIN hash + salt + params, failed-attempt/backoff state, commitment lock, counter & `lockedUntil` | Tink AEAD (AES-256-GCM), keyset wrapped by Android Keystore master key (StrongBox if available) | **excluded** |
| Proto DataStore `rules.pb` | last-good signed rule set (raw bytes + signature) | signature-verified, not encrypted | excluded |
| Room `stats.db` | per-day aggregates (shorts watched, blocked attempts, est. minutes saved, emergency unlocks), schedules, streaks | none (no PII — ADR-007) | included |
| Memory only | Short fingerprint hashes (LRU 50, per-session salt), URL match booleans | — | — |

---

## 6. Dependency list (resolved 2026-12-01, latest stable; pinned in `gradle/libs.versions.toml`)

| Area | Artifact | Version |
|---|---|---|
| Build | Gradle wrapper | 9.9.3 |
| | Android Gradle Plugin (built-in Kotlin, ADR-002) | 9.5.3 |
| | Kotlin | 2.4.21 |
| | KSP | 2.3.14 |
| | JDK to run Gradle / bytecode target | 17+ (CI: 21) / 17 |
| SDK | compileSdk / targetSdk / minSdk | 37.2 (ADR-023) / 37 / 26 |
| AndroidX | core-ktx | 1.19.1 |
| | activity-compose | 1.13.0 |
| | lifecycle (runtime-compose, viewmodel-compose, process) | 2.11.1 |
| | navigation-compose (type-safe routes) | 2.10.2 |
| | Compose BOM (incl. Material 3) | 2026.11.01 |
| | material3-adaptive | 1.3.0 |
| | core-splashscreen | 1.2.0 |
| | datastore (proto) | 1.3.0 |
| | room | 2.8.5 |
| | work-runtime-ktx | 2.12.0 |
| | biometric | 1.1.0 |
| | glance-appwidget (widget) | 1.2.0 |
| | profileinstaller | 1.4.1 |
| | benchmark-macro / baselineprofile plugin | 1.5.0 |
| DI | Hilt (dagger) | 2.60.1 |
| | hilt-navigation-compose / hilt-work | 1.4.0 |
| Kotlin libs | kotlinx-coroutines | 1.11.0 |
| | kotlinx-serialization-json | 1.13.0 |
| Proto | protobuf-kotlin-lite / protobuf gradle plugin | 4.36.2 / 0.10.1 |
| Security | Tink (android) | 1.24.0 |
| | Bouncy Castle `bcprov-jdk18on` (Argon2id only, ADR-004) | 1.87 |
| | Play Integrity | 1.6.0 (P6) |
| Network | OkHttp | 5.5.1 |
| | Retrofit + kotlinx-serialization converter | 3.0.0 |
| Animation | Lottie Compose | 6.7.1 |
| Telemetry (opt-in, P6) | Firebase BOM (Crashlytics only) | 35.2.0 |
| | google-services / crashlytics plugins | 4.6.0 / 3.0.8 |
| Test | JUnit Jupiter (JVM modules) | 6.1.3 |
| | JUnit 4 (Robolectric/instrumented, ADR-005) | 4.13.2 |
| | MockK | 1.14.12 |
| | Turbine | 1.2.1 |
| | Robolectric | 4.18.1 |
| | Roborazzi | 1.80.0 |
| | androidx.test runner / ext-junit / espresso / uiautomator | 1.7.0 / 1.3.0 / 3.7.0 / 2.4.1 |
| Quality | ktlint (via jlleitschuh plugin 14.2.0) | 1.8.0 |
| | detekt | 1.23.8 (ADR-013) |
| | Kover | 0.9.11 |
| | dependency-analysis plugin | 3.21.0 (deferred, ADR-025) |
| | CycloneDX SBOM plugin | 3.6.1 |

Deliberately **not** used: Vico (custom Canvas charts — ADR-018), kotlinx-datetime (`java.time` is
available on minSdk 26 and in pure-JVM modules), SQLCipher (ADR-007), Firebase Analytics /
Remote Config (ADR-003, ADR-009), `QUERY_ALL_PACKAGES`, Device Admin.

---

## 7. Build variants

| Variant | Purpose |
|---|---|
| `debug` | Inspector screen (signal debugger, p95 latency), StrictMode, verbose logging facade |
| `benchmark` | release-like, debuggable=false, signed with debug key, used by Macrobenchmark |
| `release` | R8 full mode + resource shrinking, log stripping, pinned rules endpoint, Play App Signing |

The Inspector lives in `src/debug` of `:blocker:service` / `:app` so it cannot ship in release.
