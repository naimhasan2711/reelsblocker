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
