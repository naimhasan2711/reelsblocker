# Backlog

Work that is out of scope for the current phase. Shipped code must never contain `TODO:`
placeholders (enforced by detekt `ForbiddenComment`); anything deferred is tracked here instead.

## Phase plan

| Phase | Scope | Status |
|---|---|---|
| P0 | Foundation: build-logic, catalog, module skeleton, Hilt, design tokens, CI, docs, threat model v1 | **Done** |
| P1 | Domain & engine: models, `BlockingStateCalculator`, `TrustedClock`, rule schema, detectors, session tracker, fixtures | Next |
| P2 | Accessibility service, counting, lockout, Blocked screen launch, edge cases | — |
| P3 | Pro UI: components, signature animations, onboarding, settings, screenshot tests | — |
| P4 | Security hardening: Tink DataStore, Argon2id PIN, biometric, pinning, rule signatures, threat model v2 | — |
| P5 | Schedules, allowance, stats, streaks, notifications, emergency unlock, QS tile, widget | — |
| P6 | Baseline profiles, macrobenchmarks, opt-in telemetry, remote rules, Play compliance, AAB | — |

## Coverage ratchet

The overall Kover threshold (`reels.coverage.overallMin` in `gradle.properties`) rises each phase and
never goes down: **P0 = 30 %**, P1 = 50 %, P3 onward = 70 % (brief §8). `core:domain` and
`blocker:engine` enforce 85 % from day one.

## Deferred items

| Item | Target phase | Notes |
|---|---|---|
| Bundle brand font (Plus Jakarta Sans, OFL) | P3 | `Type.kt` uses the system sans-serif until then; scale is final |
| Animated-vector splash shield | P3 | Static vector in P0 |
| Roborazzi screenshot tests + convention plugin | P3 | Plugin version already pinned in the catalog |
| `:benchmark` module (Macrobenchmark + Baseline Profiles) | P6 | |
| Gradle dependency-analysis plugin | P1 | Deferred until it supports AGP 9.5 cleanly; `checkModuleGraph` enforces architecture meanwhile (ADR-025) |
| Certificate pins for `<<RULES_ENDPOINT>>` | P4 | Needs the real host |
| Firebase Crashlytics (opt-in) | P6 | No-op bindings until then (ADR-009) |
| Store listing copy & screenshots | P6 | |

## Future (non-goals for v1)

iOS, desktop web, Android TV; Play Billing (designed behind a feature-flag interface only, F16).
