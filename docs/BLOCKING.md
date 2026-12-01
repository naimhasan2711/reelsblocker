# Blocking mechanism

Status: **Phase 2** — service, counting, lockout and edge cases implemented. Code:
`blocker/service` (`BlockerAccessibilityService`, `BlockerController`), `blocker/engine` (decisions).

The app cannot modify YouTube or hide its UI. The accessibility service only **observes** (window
events, view IDs, address-bar text) and **acts** (global BACK/HOME, launching our own Blocked screen).
This is explained honestly in the disclosure dialog and the store listing.

## Event path

1. `onAccessibilityEvent` (main thread): map the event type, read scroll indices. Then
   `BlockerController.onEvent` returns immediately when the cached state is Off / Pending /
   OutsideSchedule (acceptance criterion 4), when the package isn't a rule target, when a scroll
   doesn't come from a feed container, or when a content-change event is throttled (≥ 250 ms per package).
2. Evaluator thread (single-threaded dispatcher): open the target window (`rootInActiveWindow`, or the
   matching window from `getWindows()` in split screen), run `BlockerEngine.onEvent` with the cached
   `BlockingState`, release nodes, record evaluation latency.
3. Act on the `EngineOutput`: perform the decision on the main thread, queue usage events for ordered
   persistence, report health, and schedule a `RECHECK` when asked (escalation or dwell timer).

## Flows

- **Block all Shorts (YouTube app or browser):** Short detected → BACK → (400 ms) still a Short → BACK
  → (400 ms) HOME → stop and raise "detection may need update" (ADR-028). A short "Shorts blocked" toast
  (at most every 3 s).
- **Shorts limit:** each Short that meets the dwell rule is persisted at once. The (N+1)th unseen Short
  triggers the lock and the configured action right away.
- **Locked, "Lock all of YouTube":** any focused YouTube window (app, or a YouTube page in a browser)
  → pause media (`KEYCODE_MEDIA_PAUSE`) → HOME → full-screen Blocked overlay (`TYPE_ACCESSIBILITY_OVERLAY`,
  ADR-010b) with a live countdown. It closes itself when the lock ends and always has an "OK, got it"
  button. Repeated (debounced, ≤ 3 per episode) on every new attempt.
- **Locked, "Block only Shorts":** behaves like block-all until the lock ends.

## State precedence

Off → Pending → LockedOut → OutsideSchedule → mode (ADR-030). See `docs/ARCHITECTURE.md` §4.

## Edge cases (brief §5A.4)

| Case | Behavior | Where |
|---|---|---|
| Short opened from a shared link | Detected on the link-opened Shorts screen → BACK → BACK → HOME | fixture `shorts-shared-link`, `BlockerControllerTest` |
| Silent Short previews in the home feed | Not the Shorts player (no `reel_*` ids) → not counted, not blocked | fixture `home-with-miniplayer` |
| Split screen / freeform | YouTube window found via `getWindows()`; if it isn't focused, pause + Blocked overlay instead of a global BACK that would hit the other app (ADR-035) | `BlockerAccessibilityService.perform` |
| Picture-in-picture | Not blocked in "Block all Shorts". When locked out: the PiP is paused but never covered (ADR-035a, device-verified); expanding it applies the lock. Another app can't close a PiP window | `BlockerAccessibilityService.perform` |
| YouTube Music / Kids / Studio | Separate packages, not targeted by default; can be added in rules (APP targets must be YouTube clients) | rules |
| Custom Tabs (Gmail, Instagram …) | Run in the browser's package → covered when that browser is a target | rules |
| Embedded WebViews in other apps | Not covered (known limitation) | THREAT_MODEL residual 4 |
| Device language change | Only view ids are used as signals (not localized); the time-bar fingerprint is digits only | DETECTION_RULES |
| YouTube renames ids | Multi-signal scoring, escalation health signal, rules update | DETECTION_RULES §5 |
| Device clock changed | Locks, delays and periods use trusted deadlines; deadlines re-checkpointed on clock change broadcasts | ADR-012a/b, `BlockerControllerTest` |
| Service killed by the OEM | Home banner with a Fix button; "Shorts aren't being blocked" notification from the service (on unbind) and a 15-minute watchdog (ADR-039); OEM battery guidance in onboarding and Settings | `ProtectionAlerts.kt`, `ProtectionWatchdogWorker` |
| Rapid repeated events | Main-thread throttle, single evaluator thread, ≤ 1 action per 400 ms within an episode, 800 ms between episodes | ADR-028 |
| Storage failure while recording usage | Logged (debug only) and retried on the next event; blocking continues | `BlockerController.safely` |

## Device verification (Phase 2)

Vivo V2405A, Android 17, YouTube 21.47.483, Chrome, Brave — debug build, 2026-12-01:

| Criterion | Result |
|---|---|
| 1 — Short closed ≤ 500 ms (YouTube app) | Short visible ~0.3 s from the Shorts tab (10 fps recording); shared link → back to the previous screen |
| 3 — browsers block Shorts, not videos | Chrome and Brave `m.youtube.com/shorts/…` left within 0.5 s; `watch?v=` and YouTube home untouched; normal video with a Shorts shelf untouched |
| 4 — off means nothing is blocked | Switch off → Short plays |
| 9 — exact count, revisits free | Limit 3 in the YouTube app: forward ×2, back ×1, forward ×1 → 3/3, no lock; next new Short locks. Limit 2 in Chrome: third Short locks |
| 10 — lock all of YouTube ≤ 500 ms | Overlay covers YouTube 0.1–0.15 s after it appears (20 fps recording); media STOPPED; engine latency 69–81 ms |
| 11 — survives restart | Lock and count survived three app updates (process restarts). Reboot covered by unit tests (`TrustedClockTest`, `RepositoriesTest`), not run on the user's phone |
