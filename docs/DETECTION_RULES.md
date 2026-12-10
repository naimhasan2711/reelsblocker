# Detection rules

Status: **Phase 1** — schema, matchers, counting and real-device fixtures done. Signing lands in Phase 4.
Code: `blocker/engine` (`rules/`, `detect/`, `url/`, `track/`). Bundled rules:
[`blocker/engine/src/main/resources/rules/default-rules.json`](../blocker/engine/src/main/resources/rules/default-rules.json).

## 1. How a Short is recognized

No public `isShorts` flag exists. Shorts and normal videos are rendered by different YouTube screens
with different internal view IDs (YouTube calls Shorts "reels", so the Shorts UI uses a `reel_`
prefix). The engine scores weighted signals and treats the screen as a Short when the score reaches
the target's threshold. Signals are checked strongest first and evaluation stops as soon as the
outcome is decided, so a typical evaluation is one or two `findAccessibilityNodeInfosByViewId` calls.

Browsers are matched on the address-bar text (`youtube.com/shorts/…`) with a structured matcher.

### Verified view IDs — YouTube 21.47.483 (2026-12-01, Vivo V2405A, Android 17)

| Screen | IDs present | Used as |
|---|---|---|
| Shorts (tab, swipe feed, shared link) | `reel_player_page_container`, `reel_watch_player`, `reel_recycler`, `reel_watch_fragment_root`, `reel_time_bar`, `reel_player_overlay_*`, `reel_video_interactions` … | signals 1.0 / 1.0 / 0.8 / 0.8 / 0.3; threshold 0.8 |
| Normal video | `watch_player`, `player_view`, `next_gen_watch_*`, `watch_panel` … — **no `reel_*`** | true negative |
| Home feed (with mini-player) | `pivot_bar`, `home_tabs_bar`, `watch_player` (mini-player) — **no `reel_*`** | true negative |

The pivot-bar "Shorts" tab label appears on *every* screen, so a "content description contains
Shorts" signal is not used: it would be a false-positive generator.

### Browser address bars

| Browser | Package | URL bar id | Status |
|---|---|---|---|
| Chrome | `com.android.chrome` | `url_bar` | **verified** 2026-12-01 and 2026-12-02 (Chrome 158: 73 ms); status text after the URL is ignored |
| Brave | `com.brave.browser` | `url_bar` | **verified** 2026-12-01 |
| Firefox | `org.mozilla.firefox` | Compose tag `ADDRESSBAR_URL_BOX` (description), legacy `mozac_browser_toolbar_url_view` | **verified** 2026-12-02, Firefox 160 on Pixel 4a: Short blocked in 269 ms, video untouched |
| Samsung Browser | `com.sec.android.app.sbrowser` | `location_bar_edit_text` | **not supported** on recent versions (2026-12-02): shows only the host and exposes no web content to accessibility services; the app says so in Settings. Version 29 (Galaxy S9, Android 10) shows the full address and is blocked (ADR-071) |
| Edge | `com.microsoft.emmx` | `url_bar` (host only) + page element ids | **verified** 2026-12-02, Edge 158 on Pixel 4a: Short blocked in 101 ms, video untouched |
| Opera | `com.opera.browser` | `url_field` | unverified guess — verify (P2) |
| DuckDuckGo | `com.duckduckgo.mobile.android` | `omnibarTextInput` | unverified guess — verify (P2) |
| Vivaldi | `com.vivaldi.browser` | `url_bar` | Chromium default — verify (P2) |

| Chrome Beta | `com.chrome.beta` | `url_bar` | Chromium default (P3) |
| Kiwi | `com.kiwibrowser.browser` | `url_bar` | Chromium default (P3) |
| Firefox Focus | `org.mozilla.focus` | `mozac_browser_toolbar_url_view` | Mozilla components default (P3) |
| Opera Mini | `com.opera.mini.native` | `url_field` | guess (P3) |
| Mi Browser | `com.mi.globalbrowser` | `url` | guess (P3) |
| Chrome Dev | `com.chrome.dev` | `url_bar` | Chromium default (ADR-067) |
| Chrome Canary | `com.chrome.canary` | `url_bar` | Chromium default (ADR-067) |
| Brave Beta | `com.brave.browser_beta` | `url_bar` | Chromium default (ADR-067) |
| Brave Nightly | `com.brave.browser_nightly` | `url_bar` | Chromium default (ADR-067) |
| Edge Beta | `com.microsoft.emmx.beta` | `url_bar` | Chromium default (ADR-067) |
| Edge Dev | `com.microsoft.emmx.dev` | `url_bar` | Chromium default (ADR-067) |
| Firefox Beta | `org.mozilla.firefox_beta` | `mozac_browser_toolbar_url_view` | Mozilla components default (ADR-067) |
| Firefox Nightly | `org.mozilla.fenix` | `mozac_browser_toolbar_url_view` | Mozilla components default (ADR-067) |
| Opera Beta | `com.opera.browser.beta` | `url_field` | guess (ADR-067) |

An unverified id simply never matches; it can't cause false positives because only YouTube Shorts
URLs ever match. When no id yields text, the **address-bar fallback** (ADR-040) takes the first editable
native text field containing "youtu" (≤ 200 nodes, never inside a WebView), so unverified browsers
are still covered.

**Host-only address bars** (Edge, Samsung Browser) hide the path. When the address bar shows a bare
YouTube host, the detector checks the page's HTML element ids for Shorts-only ids
(`youtube.webShortsIds`: `player-shorts-container`, `shorts-video`, `shorts-moveable-container`; a normal
video page has none of them). Only ids are compared, never page text (ADR-046). Firefox 160+ draws its
toolbar with Jetpack Compose, so its address bar is found by test tag (`urlBarTags`).

### Instagram Reels (ADR-051) — Instagram 457.0.0.55.73 (2026-12-07, vivo)

| Id | Where | Weight |
|---|---|---|
| `clips_viewer_view_pager` | the vertical Reels pager; also the feed container for swipe counting | 1.0 |
| `root_clips_layout` | Reels screen root | 0.8 |
| `clips_viewer_container` | Reels screen container | 0.8 |
| `clips_video_container` | the playing Reel | 0.4 |

Threshold 0.8. None of these ids exist on the home feed, Stories, DMs or profiles. Stories use
`reel_*` ids inside Instagram, so no `reel` id is used for Instagram. The fingerprint is the author
button's description (`clips_author_username`, WEAK, hashed in memory), so two Reels in a row by the same
author count once unless a pager swipe is seen. In browsers, `instagram.com/reel/ID` and `/reels/` are
Reels (`instagram.shortsPathPrefixes`). Instagram has no `webShortsIds` yet, so Edge and Samsung Browser,
which show only the host, can't block Reels.

## 2. Rule schema

```jsonc
{
  "version": 1,               // monotonic; older or equal versions are rejected (rollback protection)
  "minAppVersion": 1,         // app versionCode needed to understand this document
  "youtube": {
    "hostSuffixes": ["youtube.com", "youtube-nocookie.com"],   // must be in the built-in allowlist
    "shortsPathPrefixes": ["/shorts/", "/shorts"],
    "shortsUrlPatterns": []                                    // optional, validated regexes (ADR-011)
  },
  "targets": [
    { "type": "APP", "package": "com.google.android.youtube",
      "signals": [{ "kind": "VIEW_ID", "value": "reel_player_page_container", "weight": 1.0 }],
      "threshold": 0.8,
      "fingerprint": { "viewId": "reel_time_bar", "source": "CONTENT_DESC",
                       "transform": "TRAILING_NUMBERS", "keepLastNumbers": 2, "strength": "WEAK" },
      "feedViewIds": ["reel_recycler"] },
    { "type": "BROWSER", "package": "com.android.chrome", "urlBarIds": ["url_bar"] }
  ],
  "disabledDetectors": []     // kill switch: "app-screen" and/or "browser-url"
}
```

Signal kinds: `VIEW_ID` (present on screen) and `CONTENT_DESC_CONTAINS` (description of that node or a
close descendant contains `contains`, case-insensitive). Short ids expand to `<package>:id/<id>`.

### Safety limits (THREAT_MODEL T-5, ADR-029)

| Rule | Limit |
|---|---|
| Document size | ≤ 256 KB |
| Targets / signals per target | ≤ 64 / ≤ 16 |
| Signal weight / threshold | (0, 1] / (0, sum of weights] |
| `APP` targets | package must have a `youtube` segment (e.g. `app.revanced.android.youtube`) or be exactly `com.instagram.android` |
| View ids | `[a-zA-Z][a-zA-Z0-9_]*`, or a full id of the target's *own* package |
| YouTube hosts | only `youtube.com`, `youtu.be`, `youtube-nocookie.com` |
| Instagram hosts | only `instagram.com` (optional `instagram` rule) |
| Regex | ≤ 256 chars; no backreferences, lookaround, atomic groups, possessive or nested quantifiers; input capped at 2 KB; only consulted for YouTube hosts |
| Fingerprint `keepLastNumbers` | 1–4 |

Invalid documents are rejected whole; the previous good rules (or the bundled ones) stay active.

## 3. Verifying view IDs and capturing fixtures

1. Connect a device with USB debugging, unlocked, notification shade closed.
2. Open a **normal video**: `adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=<id>" com.google.android.youtube`, then
   `adb shell uiautomator dump /sdcard/video.xml && adb pull /sdcard/video.xml`.
3. Open a **Short** (Shorts tab, or a `/shorts/<id>` link) and dump to `short.xml` the same way.
4. Diff resource IDs:
   ```bash
   grep -o 'resource-id="[^"]*"' short.xml | sort -u > s.txt
   grep -o 'resource-id="[^"]*"' video.xml | sort -u > v.txt
   comm -23 s.txt v.txt
   ```
5. **Scrub before committing** — raw dumps contain titles, channel and account names:
   `python3 scripts/fixtures/scrub_dump.py raw.xml core/testing/src/main/resources/fixtures/<app>-<version>_<screen>.xml`.
   It keeps resource ids and layout, generic UI labels, YouTube URLs with fake video ids, and the
   Shorts time-bar digits; everything else becomes `[text]` / `[desc]`. Grep the result before committing.
6. Add the file to `core/testing/.../fixtures/Fixture.kt` with its expectations, update the rules,
   and run `./gradlew :blocker:engine:test`. `FixtureDetectionTest` runs every rule against every fixture.

Record the YouTube `versionName` in the file name; health signals carry the rules version so breakage
can be tied to a YouTube release.

## 4. Counting Shorts (ADR-027)

`ShortsSessionTracker` turns successive detections into "new Short on screen" and "Short watched":

| Identity source | Example | Meaning of "equal" | De-duplication scope |
|---|---|---|---|
| STRONG fingerprint | hash of `/shorts/<id>` in a browser | same Short | whole service session (LRU of 50 salted hashes) |
| Settled feed index | `TYPE_VIEW_SCROLLED` with `fromIndex == toIndex` (apps that report indices) | same Short | current visit to the Shorts feed |
| WEAK fingerprint + swipe navigation | hash of the Short's duration from `reel_time_bar`, plus feed scroll events | same position in the feed | current visit (ADR-027a) |

- **YouTube 21.47 reports no scroll indices** (`-1`, verified on device). Any scroll from `reel_recycler`
  or `reel_player_underlay` is a swipe signal; a non-null fingerprint change within 2 s after it moves one
  step in the visit's list of fingerprints: back, forward-revisit, or a new Short. Unreadable fingerprints
  (late time bar, ad Shorts) and changes without a swipe are ignored.
- When an app does report indices, the settled index wins and weak fingerprints are ignored.
- The first Short of a visit has no index; when the first swipe settles on index *n*, the previous Short
  is recorded as *n − 1*, so swiping back to it doesn't count twice.
- Dwell rule: a Short counts after `minWatch` (default 2 s; 0 = every Short shown). The engine asks the
  service for a re-check when the dwell time is due.
- Limit (default): exactly N Shorts; the (N+1)th *unseen* Short triggers the lock. Re-watching an
  already counted Short at the limit is allowed. "Lock at N" locks right after the Nth is counted.
- Fallback: if the fingerprint node is missing, a settled scroll still counts as a new Short and one
  `FingerprintUnavailable` health event is raised per visit. Counting failures never block normal videos.
- Watch time (allowance mode) accumulates while Shorts are on screen, with gaps capped at 10 s, flushed
  every ≥ 5 s and on exit.
- Privacy: hashes use a random per-session salt, live only in memory and are cleared when the service
  stops. Only the per-period **count** is persisted.

## 5. Updating after a YouTube change

1. Health signals (escalation exhausted, fingerprint unavailable) spike for a YouTube version.
2. Capture fresh fixtures (§3) on that version; diff ids against the previous fixtures.
3. Update `default-rules.json` for the next app release, and publish the same change as signed remote rules (§6) with a higher `version` so installed apps pick it up within a day.
4. Add the new fixtures — keep the old ones so older YouTube versions stay covered.

## 6. Signing & publishing rules (ADR-049)

Installed apps check `rules/remote-rules.signed.json` on `main` (served from `raw.githubusercontent.com`)
once a day while online, and when you tap **Settings > Detection rules**.

1. Edit [`rules/remote-rules.json`](../rules/remote-rules.json): same schema as `default-rules.json`, with
   `version` **higher** than both the bundled rules and the last published file. Raise `minAppVersion` if
   the rules use a field older apps don't understand.
2. Run the engine tests against it (copy it over `default-rules.json` locally, `./gradlew :blocker:engine:test`).
3. Sign it with the offline key:
   `python scripts/rules/sign_rules.py sign --key ~/.reelsblocker/rules-signing-key.pem`
   (needs `pip install cryptography`). This rewrites `rules/remote-rules.signed.json`.
4. `./gradlew :core:data:testDebugUnitTest` — `publishedRulesFileIsSignedAndValid` fails if the file doesn't
   verify with the key in the app or doesn't pass validation.
5. Commit both files and push to `main`. Phones pick it up on their next check.

What the app accepts: a valid Ed25519 signature from a key in `RulesPublicKeys` over
`"reelsblocker-rules-v1
" + payload`, a payload that passes `RuleSetValidator`, `minAppVersion` ≤ the app's
versionCode, a `version` strictly newer than the active rules, only packages the bundled rules already
list, and an `expiresOn` date that hasn't passed and is at most 400 days away (ADR-068; `sign` sets it,
180 days by default, `--days` to change). Anything else is ignored and the active rules stay. Stored rules
past their date stop applying and the bundled rules take over, so republish before the date. The accepted file is kept in `noBackupFilesDir` and re-verified on every start; a newer bundled
rule set (after an app update) wins over an older stored one.

**The private key** (`~/.reelsblocker/rules-signing-key.pem`) must never be committed. Back it up offline.
`keygen` encrypts new keys with a passphrase; for a key made before ADR-068 run
`python scripts/rules/sign_rules.py protect --key ~/.reelsblocker/rules-signing-key.pem` once (and
re-copy the backup). `REELS_RULES_KEY_PASSPHRASE` skips the prompt.
If it's lost, rules can't be updated until a release ships a new public key. If it leaks, ship a release
that removes its key id from `RulesPublicKeys` and signs with a new one (key ids allow rotation).
