# Reels Blocker — Threat Model

Status: **v1.1 (Phase 1: T-1, T-5, I2, D3 refined to match the implemented engine/domain)** · Method: STRIDE · Baseline: OWASP MASVS v2 / MASTG · Last updated: 2026-12-01
v2 will follow Phase 4 (security hardening) with verified controls and MobSF results.

---

## 1. System summary

An on-device `AccessibilityService` reads **view IDs** of YouTube windows and the **address-bar text**
of supported browsers, decides in memory whether a Short is showing, and performs global BACK/HOME or
launches our Blocked screen. Settings and aggregate counters are stored locally. The only network
traffic is an optional download of signed detection rules (and opt-in crash reports).

Why this matters: the Accessibility permission lets the app see and act on almost every screen. A bug,
a trojanized copy, or a careless log line has outsized impact on user privacy. That is the core risk.

## 2. Assets

| ID | Asset | Sensitivity | Why it matters |
|---|---|---|---|
| A1 | Accessibility capability (event stream + global actions) | **Critical** | Abuse = screen reading / input injection on any app |
| A2 | Transient screen data (view IDs, URL bar text) — memory only | **Critical (privacy)** | Must never be stored, logged or sent |
| A3 | PIN hash, salt, biometric-bound key | High | Protects lock/strict mode |
| A4 | Lock state: commitment lock, `lockedUntil`, counter, backoff state | High (integrity) | Self-control bypass target |
| A5 | Detection rule set (bundled + remote) | High (integrity) | Malicious rules could block everything or match sensitive screens |
| A6 | Rules-signing private key (Ed25519) | Critical | Compromise = arbitrary rules to all users |
| A7 | Upload key, CI secrets, Firebase config | Critical | Compromise = malicious update to millions |
| A8 | Settings, aggregate stats | Low | Personal habit data, still minimized |
| A9 | Brand / Play listing | Medium | Policy violation → removal |

## 3. Trust boundaries

```mermaid
graph LR
    subgraph Device
      subgraph OurSandbox["Our app sandbox (trusted)"]
        UI[Compose UI] --- VM[ViewModels/UseCases]
        SVC[A11y Service] --- ENG[Engine]
        VM --- STORE[(DataStore / Room / Keystore)]
        SVC --- STORE
      end
      YT[YouTube / browsers] -- "TB1: a11y events (untrusted content)" --> SVC
      MAL[Other apps] -- "TB2: intents / overlays" --> OurSandbox
      USER[User] -- "TB3: UI, system settings, clock" --> OurSandbox
    end
    CDN[(Rules endpoint)] -- "TB4: HTTPS + pin + Ed25519 sig" --> VM
    OurSandbox -- "TB5: opt-in crash reports" --> FB[(Crashlytics)]
    CI[CI / signing] -- "TB6: build & release" --> PLAY[(Google Play)] --> OurSandbox
```

## 4. Threat actors

| ID | Actor | Capability | Motivation |
|---|---|---|---|
| T1 | The user (impulsive self) / child under parent lock | Full UI + Settings access, can change clock, clear data, uninstall | Bypass own block |
| T2 | Malicious co-installed app | Send intents, draw overlays, read world-readable files | Abuse our components, steal PIN, tapjack |
| T3 | Network attacker | MITM on hostile Wi-Fi, rogue CA | Push malicious rules |
| T4 | Repackager | Modify & redistribute our APK | Trojanized a11y app |
| T5 | Supply-chain attacker | Malicious dependency, CI secret theft | Mass compromise |
| T6 | Regulator / privacy-conscious user | Audits | Verify data claims |

## 5. STRIDE analysis

| # | STRIDE | Threat | Actor | Controls | MASVS | Residual |
|---|---|---|---|---|---|---|
| S1 | Spoofing | Malicious app sends intent to our activities/receivers to toggle blocking or open lock screens | T2 | All components `exported=false` except launcher, a11y service (`BIND_ACCESSIBILITY_SERVICE`), QS tile (`BIND_QUICK_SETTINGS_TILE`), widget receiver; explicit intents; validate extras; state changes only through use cases, never from intent extras | PLATFORM-1 | Low |
| S2 | Spoofing | Fake PIN prompt overlay / tapjacking over our PIN pad | T2 | `setHideOverlayWindows(true)` (API 31+), `filterTouchesWhenObscured` on PIN/lock screens, `FLAG_SECURE` | PLATFORM-3 | Low (API 26–30 rely on touch filter only) |
| S3 | Spoofing | Repackaged APK impersonates us | T4 | Play App Signing; *planned, not done:* runtime signing-cert digest check as a tamper signal and Play Integrity on sensitive actions (P6); trademark-safe branding & official listing link | RESILIENCE-1/2 | Medium — can't stop sideloaded clones, only detect |
| S4 | Spoofing | MITM serves rules | T3 | HTTPS only, `cleartextTrafficPermitted=false`, no redirects, size cap, **Ed25519 signature** with bundled public key; no cert pinning (ADR-049: signature gives integrity, pins would risk outages) | NETWORK-1/2 | Low |
| T-1 | Tampering | User changes system clock to end a lock, delay, commitment or daily count early | T1 | `TrustedDeadline` for activation, locks, commitment and the counting period. Same boot: only elapsed realtime counts (wall changes ignored both ways). After reboot: wall progress since checkpoint, capped at uptime + 30 min unless network time is on (ADR-012a). Period rollover needs the trusted deadline or a wall-period change within 3 h of it (ADR-012b). Deadlines re-checkpointed on boot / clock change / ≤ 15 min. Tested in `TrustedClockTest`, `UsageCounterReducerTest`, `ProtectionGuardTest` | PLATFORM / RESILIENCE | Low: reboot + manual clock gains ≤ ~45 min on a lock; ≤ 3 h earlier counter reset |
| T-2 | Tampering | User kills service / disables a11y / force-stops | T1 | Health monitor + "protection is off" notification; PIN-gated disable inside our app; optional opt-in strict mode reminder screen on our App-info/a11y screens (time-limited, disclosed) | — | **Accepted**: Android lets the user disable a11y; we never trap the user |
| T-3 | Tampering | Clear app data / uninstall to reset counter & lock | T1 | Lock state excluded from backup so it can't be restored-around; documented | STORAGE | **Accepted** residual risk (brief 5.5 §9) |
| T-4 | Tampering | Rollback to an older, weaker signed rule set | T3 | Monotonic `version` persisted; reject `version ≤ current`; `minAppVersion` check | NETWORK / CODE | Low |
| T-5 | Tampering | Malicious rules: ReDoS regex, match on banking app, block everything | T3/T5 | Rules are data only (`RuleSetValidator`): remote rules may only name packages already in the bundled rules (ADR-068), so they can't reach a banking app; site hosts limited to built-in allowlists (YouTube, Instagram, Facebook, TikTok); browsers can only react to those sites' URLs; view ids must belong to the target package; regex ≤ 256 chars without backrefs/lookaround/atomic/possessive/nested quantifiers, quantified alternation, repeat bounds over 99 or more than 3 unbounded quantifiers, input capped at 2 KB; signed files expire (≤ 400 days, ADR-068), consulted only for YouTube hosts; size limits; per-detector kill switch; invalid documents rejected whole, last-good/bundled rules kept (ADR-029) | CODE-4 | Low: worst case is over-blocking YouTube itself |
| T-6 | Tampering | Hooking (Frida/Xposed) to alter lock state | T1 | Detect signals (debuggable, hook frameworks, signature) → telemetry only, never punish | RESILIENCE-4 | Accepted (rooted user owns the device) |
| R1 | Repudiation | User disputes emergency unlocks / lock events | T1 | Local, non-PII stats log of unlock counts per day | — | Low (no remote audit needed) |
| I1 | Info disclosure | Screen text, titles, URLs leaked via logs/crashes/analytics | dev error | Snapshot adapter extracts only booleans/IDs/hashes; logging facade no-op in release; R8 strips `Log.*`; Crashlytics custom keys whitelisted (`rulesVersion`, service state); detekt rule forbidding `Log`/`println` outside facade; unit test that `ScreenSnapshot` has no String content fields | PRIVACY-1, STORAGE-2 | Low |
| I2 | Info disclosure | Short fingerprint correlates viewing history | — | SHA-256 with a random per-session salt, truncated to 64 bits; memory-only LRU (50); salt rotated and LRU cleared on service stop; never persisted or transmitted. `PrivacyTest` fails if engine outputs or `UsageCounter` gain a String field. Committed test fixtures are scrubbed (`scripts/fixtures/scrub_dump.py`): no titles, channels, account names; fake video ids | PRIVACY-1 | Low |
| I3 | Info disclosure | PIN hash/keys extracted from backup or device transfer | T1/T2 | Backup rules are an allowlist: only `stats.db` is backed up; `secure.pb`, `pin.pb`, `settings.pb` and stored rules never are (ADR-062). PIN hashed with PBKDF2-HMAC-SHA256, 120 000 iterations, 16-byte random salt, constant-time compare (not Argon2id: no dependency, and the lockout cap is the main defence for a 4–8 digit PIN). **Not done:** encryption at rest of `secure.pb` / `pin.pb` (they rely on app sandboxing) | STORAGE-1, CRYPTO-1/2 | Low |
| I4 | Info disclosure | PIN screen captured by screenshots/recents/screen-share | T2 | `FLAG_SECURE` on PIN & lock-management screens | PLATFORM-3 | Low |
| I5 | Info disclosure | "Report a problem" leaks data | — | Fixed schema: app version, rules version, YouTube version, Android version, device model; user previews before send; opt-in | PRIVACY-2/3 | Low |
| D1 | DoS | Event flood degrades device / ANR | YouTube UI | Package filter in `serviceInfo`, ≥ 250 ms throttle per package for content events, single-thread evaluator off main thread, view-ID lookups only, p95 < 5 ms budget, node recycling on API < 33 | CODE | Low |
| D2 | DoS | Action loop fighting the user (BACK/HOME storm) | bug | ≥ 800 ms debounce; max 2 BACK then 1 HOME, then stop + "detection may need update" health signal | — | Low |
| D3 | DoS | False positives block normal videos / non-YouTube screens | rule error | Weighted multi-signal threshold (no signal that appears on every screen, e.g. the "Shorts" tab label); real-device fixtures for YouTube 21.47, Chrome and Brave with zero false positives; remote kill switch; staged rollout of rules | — | Low for YouTube/Chrome/Brave; Medium for the six browsers whose URL-bar ids aren't device-verified yet (they can only miss, never over-block) |
| E1 | Elevation | Our a11y capability abused by another app via our IPC | T2 | Service exposes no binder/IPC; no exported entry point performs actions; PendingIntents `FLAG_IMMUTABLE` | PLATFORM-1/2 | Low |
| E2 | Elevation | Malicious dependency gains a11y-level access through our process | T5 | Pinned versions, Gradle dependency verification (`verification-metadata.xml`), Renovate, osv-scanner, minimal deps, SBOM | CODE-3 | Medium (inherent) |
| E3 | Elevation | Signing/upload or rules key theft | T5 | Upload key only in CI secrets/HSM; Play App Signing; rules private key offline (never in repo/CI) and passphrase-encrypted, signing done by maintainer tool; signed rules expire and can only name known packages (ADR-068); gitleaks pre-commit + CI; branch protection | CODE / RESILIENCE | Medium |

## 6. Controls ↔ MASVS mapping (summary)

| MASVS | Controls | Phase |
|---|---|---|
| STORAGE-1/2 | Allowlist backups (only `stats.db`), no PII in Room, release log stripping. *Planned, not done:* Tink-encrypted `secure.pb` | P0 (rules), P4 |
| CRYPTO-1/2 | PBKDF2-HMAC-SHA256 (120 000 iterations) + per-PIN random salt, constant-time compare, Ed25519 rules signature with expiry; rules key encrypted with a passphrase (ADR-068). *Planned, not done:* Tink AEAD with a Keystore master key | P4 |
| AUTH-1/2/3 | PIN with persisted exponential backoff (5 fails → 30 s, doubling, cap 1 h). *Planned, not done:* `BiometricPrompt` | P4 |
| NETWORK-1/2 | Network security config, cleartext off, rules only; no certificate pinning (ADR-049: the Ed25519 signature gives integrity, pins would risk outages) | P4/P6 |
| PLATFORM-1/2/3 | Export minimization + lint check, explicit/immutable intents, extra validation, anti-tapjacking, `FLAG_SECURE`, no WebView (Custom Tabs) | P0 lint, P2–P4 |
| CODE-1..4 | targetSdk latest, R8 full mode, dependency verification, input validation for rules (ReDoS guard) | P0, P1, P4 |
| RESILIENCE-1..4 | *Planned, not done:* signature/debuggable/hook detection as signals only, Play Integrity fail-soft | P4/P6 |
| PRIVACY-1..4 | On-device detection, memory-only fingerprints, opt-in telemetry default OFF, prominent disclosure, export/delete my data, Data safety form | P2–P6 |

## 7. Privacy design (data inventory)

| Data | Collected? | Stored | Leaves device |
|---|---|---|---|
| View IDs of YouTube windows | Read transiently | No | No |
| Browser URL bar text | Read transiently → boolean | No | No |
| Short identity | Salted hash in memory | No | No |
| Shorts count per period, blocked count, minutes saved, emergency unlocks | Yes | Local | No (export only on user request) |
| Settings and app preferences | Yes | Local (+ Android backup: `settings.pb`, `prefs.pb`) | Android backup if user enabled |
| PIN | PBKDF2 hash + salt only (ADR-036) | Local `pin.pb`, never backed up | No |
| Daily stats (counts, durations; ADR-038) | Yes, 90 days | Local `stats.db` (+ Android backup) | Android backup if user enabled |
| Crash reports | Opt-in, default OFF | — | Crashlytics, scrubbed |
| Problem report | Opt-in per report | — | Fixed 5-field schema |

## 8. Residual risks (accepted)

1. User can always disable accessibility or uninstall — by design; strict mode only adds friction.
2. Clearing app data resets counter and lock (brief 5.5 §9).
3. Sideloaded repackaged clones can't be prevented, only detected.
4. Embedded WebViews in third-party apps (non-Custom-Tab) aren't covered.
5. YouTube UI changes may break detection between rule updates (mitigated by multi-signal + remote rules + health signals).
6. API 26–30 lack `setHideOverlayWindows`; touch filtering is the only tapjacking defense there.
7. Reboot + manual clock change (with network time off) can shorten a lock by up to ~45 min, and a manual clock change can reset the daily counter up to 3 h early (ADR-012a/b).
8. In the YouTube app, a Short revisited in a *later* visit to the Shorts feed counts again (no strong per-Short identity is exposed; ADR-027).
9. A 4–8 digit PIN is low-entropy: the slow hash protects a stolen file only partly; on-device guessing is limited by escalating lockouts (ADR-036).
10. The address-bar fallback reads editable native fields in supported browsers only, never web content (ADR-040).

## 9. Open items for v2 (Phase 4)

- Verify BAL (background activity launch) exemption for a11y-bound service on API 37 (ADR-010).
- MobSF baseline + fix list.
- Rules host is `raw.githubusercontent.com` (ADR-049); pinning decided against.
- Rules-signing ceremony & key custody procedure in `docs/DETECTION_RULES.md`.
