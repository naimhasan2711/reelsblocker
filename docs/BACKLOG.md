# Backlog

Work that is out of scope for the current phase. Shipped code must never contain `TODO:`
placeholders (enforced by detekt `ForbiddenComment`); anything deferred is tracked here instead.

## Phase plan

| Phase | Scope | Status |
|---|---|---|
| P0 | Foundation: build-logic, catalog, module skeleton, Hilt, design tokens, CI, docs, threat model v1 | **Done** |
| P1 | Domain & engine: models, `BlockingStateCalculator`, `TrustedClock`, rule schema, detectors, session tracker, real-device fixtures | **Done** |
| P2 | Accessibility service, counting, lockout, Blocked overlay, edge cases, device verification | **Done** |
| P3 | Pro UI: components, signature animations, onboarding, settings, screenshot tests | Next |
| P4 | Security hardening: Tink DataStore, Argon2id PIN, biometric, pinning, rule signatures, threat model v2 | — |
| P5 | Schedules, allowance, stats, streaks, notifications, emergency unlock, QS tile, widget | — |
| P6 | Baseline profiles, macrobenchmarks, opt-in telemetry, remote rules, Play compliance, AAB | — |

## Coverage ratchet

The overall Kover threshold (`reels.coverage.overallMin` in `gradle.properties`) never goes down:
**P0 = 30 %**, **P1 onward = 70 %** (brief §8; actual after P1: 80.5 %). `core:domain` enforces 85 % and
`blocker:engine` 90 % (actual: 99.3 % and 98.6 %).

## Deferred items

| Item | Target phase | Notes |
|---|---|---|
| Verify URL-bar ids for Firefox, Samsung Internet, Edge, Opera, DuckDuckGo, Vivaldi | P3 | Install on a test device, capture + scrub fixtures (DETECTION_RULES §3) |
| Look for a stronger in-app Short identity (e.g. a node the service sees that `uiautomator` doesn't) | P3 | Would make revisits in later visits free too (ADR-027a) |
| Non-English and landscape/tablet fixtures; search, channel and subscriptions screens | P3 | Content-description signals aren't used, but layouts may differ |
| Reboot test of lock persistence on a physical device | P3 | Covered by unit tests; not run on the user's phone |
| "Protection is off" notification when the service stops | P5 | F22; health card covers it in-app today |
| Emergency unlock button on the Blocked overlay | P5 | F23, uses `EmergencyUnlockUseCase` + `feature:blocked` friction screen |
| Recompute `UsageCounter.periodEnds` when the daily reset time changes | P5 | ADR-012b |
| "Tightening" settings (stricter limit, longer lock) shouldn't need authentication | P5 | `ProtectionGuard.canRelax` treats every change while on as relaxing today |
| Bundle brand font (Plus Jakarta Sans, OFL) | P3 | `Type.kt` uses the system sans-serif until then; scale is final |
| Animated-vector splash shield | P3 | Static vector in P0 |
| Roborazzi screenshot tests + convention plugin | P3 | Plugin version already pinned in the catalog |
| `:benchmark` module (Macrobenchmark + Baseline Profiles) | P6 | |
| Gradle dependency-analysis plugin | P3 | Still deferred: P2 time went to device-found issues (ADR-025) |
| Certificate pins for `<<RULES_ENDPOINT>>` | P4 | Needs the real host |
| Signed bundled rules (Ed25519) | P4 | `BundledRules` loads unsigned JSON from the engine's resources until then |
| Firebase Crashlytics (opt-in) | P6 | No-op bindings until then (ADR-009) |
| Store listing copy & screenshots | P6 | |

## Future (non-goals for v1)

iOS, desktop web, Android TV; Play Billing (designed behind a feature-flag interface only, F16).
