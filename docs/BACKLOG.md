# Backlog

Work that is out of scope for the current phase. Shipped code must never contain `TODO:`
placeholders (enforced by detekt `ForbiddenComment`); anything deferred is tracked here instead.

## Phase plan

| Phase | Scope | Status |
|---|---|---|
| P0 | Foundation: build-logic, catalog, module skeleton, Hilt, design tokens, CI, docs, threat model v1 | **Done** |
| P1 | Domain & engine: models, `BlockingStateCalculator`, `TrustedClock`, rule schema, detectors, session tracker, real-device fixtures | **Done** |
| P2 | Accessibility service, counting, lockout, Blocked overlay, edge cases, device verification | **Done** |
| P3 | Pro UI: components, signature animations, onboarding, settings; pulled in from P5: schedules, stats, PIN, commitment, emergency unlock, protection alerts | **Done** (device check of Chrome/YouTube on a second phone pending) |
| P4 | Security hardening: Tink DataStore, Argon2id PIN, biometric, pinning, rule signatures, threat model v2 | — |
| P5 | QS tile, widget, streak celebrations, allowance warnings as notifications | — |
| P6 | Baseline profiles, macrobenchmarks, opt-in telemetry, remote rules, Play compliance, AAB | — |

## Coverage ratchet

The overall Kover threshold (`reels.coverage.overallMin` in `gradle.properties`) never goes down:
**P0 = 30 %**, **P1 onward = 70 %** (brief §8; actual after P1: 80.5 %). `core:domain` enforces 85 % and
`blocker:engine` 90 % (actual: 99.3 % and 98.6 %).

## Deferred items

| Item | Target phase | Notes |
|---|---|---|
| Verify Opera, DuckDuckGo, Vivaldi, Kiwi, Firefox Focus, Opera Mini, Mi Browser on a device | P4 | Firefox, Edge, Chrome, Brave verified; Samsung Browser unsupported (ADR-046) |
| Samsung Browser support | — | Needs Samsung to expose the full address or web content to accessibility services |
| Look for a stronger in-app Short identity (e.g. a node the service sees that `uiautomator` doesn't) | P4 | Would make revisits in later visits free too (ADR-027a) |
| Non-English and landscape/tablet fixtures; search, channel and subscriptions screens | P4 | Content-description signals aren't used, but layouts may differ |
| Reboot test of lock persistence on a physical device | P4 | Covered by unit tests; not run on the user's phone |
| Emergency unlock button on the Blocked overlay | P5 | Available on Home (wait + typed phrase); the overlay links there in P5 |
| Recompute `UsageCounter.periodEnds` when the daily reset time changes | P5 | ADR-012b |
| "Tightening" settings (stricter limit, longer lock) shouldn't need authentication | P5 | `ProtectionGuard.canRelax` treats every change while on as relaxing today |
| Animated-vector splash shield | P4 | Static vector in P0 |
| Enforce screenshot comparison in CI with a Linux-recorded golden set | P4 | Recorded and verified locally today (ADR-044) |
| TalkBack walkthrough and RTL review on a device | P4 | |
| `:benchmark` module (Macrobenchmark + Baseline Profiles) | P6 | |
| Gradle dependency-analysis plugin | P4 | |
| Certificate pins for the rules host | — | Decided against (ADR-049): the Ed25519 signature provides integrity; pins would risk outages when GitHub rotates certificates |
| Signed bundled rules (Ed25519) | P4 | `BundledRules` loads unsigned JSON from the engine's resources until then |
| Firebase Crashlytics (opt-in) | P6 | No-op bindings until then (ADR-009) |
| Store listing copy & screenshots | P6 | |
| Battery-saver behaviour on an aggressive OEM phone (vivo) | P3 follow-up | Needs the vivo connected; watchdog + alert + OEM guidance are in place |
| Remote signed rule updates | **Done** | ADR-049: daily signed download from GitHub, verified with Ed25519 |
| Compose test idling with the emergency dialog inside `HomeScreen` at w411dp | P4 | Dialog is tested standalone; investigate the harness interaction |

## Future (non-goals for v1)

iOS, desktop web, Android TV; Play Billing (designed behind a feature-flag interface only, F16).
