# Blocking mechanism

Status: skeleton (P0). Kept in sync with the implementation from P2 onward.

The app cannot modify YouTube or hide its UI. The accessibility service only **observes** (window
events, view IDs, address-bar text) and **acts** (global BACK/HOME, accessibility overlay, launching
our own Blocked screen). This is explained honestly in onboarding and the store listing.

## Flows (to be implemented in P2)

- **Block all Shorts (YouTube app):** detect → BACK → if still on Shorts after ~400 ms, HOME → toast.
- **Browsers:** URL matches `youtube.com/shorts/` → BACK → escalate to HOME if needed.
- **Shorts limit reached, "Lock all of YouTube":** pause media → HOME → Blocked screen (ADR-010),
  repeated (debounced) until the lock ends.

## State machine

See `docs/ARCHITECTURE.md` §4.

## Edge cases

Table from the product brief §5A.4 will be copied here with the implemented behavior and test links.

## Implemented in Phase 1 (engine side)

- **State precedence** (`BlockingStateCalculator`): Off → Pending → LockedOut → OutsideSchedule → mode.
  A limit lock overrides schedules (ADR-030).
- **Decisions** (`ActionDecider`, ADR-028):

  | State | Screen | Action |
  |---|---|---|
  | `Active.AllShorts` | Short | BACK → (400 ms) BACK → (400 ms) HOME → stop + `EscalationExhausted` |
  | `Active.Counting`, unseen Short at the limit | Short | `LockApp` (lock all) or BACK escalation (Shorts only) |
  | `LockedOut(LockAllYouTube)` | any YouTube surface (app, or YouTube page in a browser) | `LockApp`, up to 3× per episode |
  | `LockedOut(BlockShortsOnly)` | Short | BACK escalation |
  | Off / Pending / OutsideSchedule | anything | nothing — no screen lookups at all |

- Episodes end when the screen stops matching or after 5 s without action; a new episode waits for the
  800 ms debounce, a stronger action (lock) starts immediately.
- The service performs the action, persists `usageEvents`, reports `health`, and calls the engine again
  with a `RECHECK` event after `recheckIn` (escalation re-check or dwell timer).
