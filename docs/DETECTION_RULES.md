# Detection rules

Status: skeleton (P0). Filled in during P1 (schema, matchers, fixtures) and P4 (signing).

## 1. How a Short is recognized

No public `isShorts` flag exists. Shorts and normal videos are rendered by different YouTube screens
with different internal view IDs (Shorts use a `reel_` prefix). The engine scores several weighted
signals and treats the screen as a Short when the score reaches the target's threshold. Browsers are
matched on the normalized address-bar URL (`youtube.com/shorts/…`).

## 2. Rule schema

Defined in P1 (`blocker:engine`, `DetectionRuleSet`). See the example in the product brief §3.2 and
ADR-011 for the structured URL matcher and regex guard.

## 3. Verifying view IDs on a real device

1. Connect a device with USB debugging enabled.
2. Open a **normal video**: `adb shell uiautomator dump /sdcard/video.xml && adb pull /sdcard/video.xml`
3. Open a **Short**: `adb shell uiautomator dump /sdcard/short.xml && adb pull /sdcard/short.xml`
4. Diff resource IDs:
   ```bash
   grep -o 'resource-id="[^"]*"' short.xml | sort -u > s.txt
   grep -o 'resource-id="[^"]*"' video.xml | sort -u > v.txt
   comm -23 s.txt v.txt
   ```
5. Save both XMLs as fixtures in `core/testing` with the YouTube `versionName` in the file name, then
   update the rule set and run the fixture tests.

## 4. Counting logic

Documented in P1/P2 alongside `ShortsSessionTracker` (brief §5.5).

## 5. Signing & publishing rules

Documented in P4 (Ed25519 via Tink, offline private key, monotonic version, `minAppVersion`).
