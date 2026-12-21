# Google Play compliance

Status: ready to fill in Play Console (2026-12-21). The answers below match the code at this date;
re-check them when the Accessibility Service, permissions or network use change.

## Trademark rules

- No YouTube, Instagram, Facebook or TikTok logo or brand colours in the app name, launcher icon,
  store icon or feature graphic. The launcher icon is the app's own shield
  (`app/src/main/res/drawable/ic_launcher_foreground.xml`).
- No brand artwork ships in the APK. Home's app cards show each app's **installed** launcher icon,
  read from the phone at run time (`core/ui/.../AppIcon.kt`); an app that isn't installed shows a
  plain glyph.
- Store text mentions the apps only descriptively ("works with YouTube Shorts").
- Disclaimer in the store listing and in Settings › About (`feature_settings_not_affiliated`):
  *"Not affiliated with, endorsed by, or sponsored by Google, YouTube, Meta, Instagram, Facebook or
  TikTok."*

## 1. Accessibility API declaration

Play Console › App content › Accessibility API.

- **Is the app an accessibility tool?** No (`isAccessibilityTool="false"` in
  `blocker/service/src/main/res/xml/`).
- **Core functionality that needs the API:**
  > Reels Blocker blocks short-video feeds (YouTube Shorts, Instagram Reels, Facebook Reels, TikTok)
  > and, optionally, chosen YouTube channels. The Accessibility Service reads the view IDs of the
  > foreground app's screen (and, for Facebook, screen labels; for supported browsers, the address
  > bar; for blocked channels, the channel name on a YouTube video or channel page) to tell a Short or
  > Reel apart from normal content, then performs a Back or Home action or shows a full-screen
  > "Blocked" overlay. No other API can see which screen another app shows or press Back for the user.
- **Data accessed:** view IDs, screen labels, browser address bar, YouTube channel names on screen.
  Processed in memory on the device to decide one action; never stored, logged or transmitted.
- **Capabilities used:** `canRetrieveWindowContent`, `flagReportViewIds`,
  `flagRetrieveInteractiveWindows`, `flagIncludeNotImportantViews`; global actions Back and Home;
  an accessibility overlay window.

## 2. Prominent disclosure

Shown before the app opens Android's Accessibility settings, with explicit **Agree & continue** and
**Not now** buttons; declining leaves the app usable with blocking off.

- Onboarding: `feature_onboarding_disclosure_title` / `_body` (feature/onboarding strings).
- Home (every later attempt): `feature_home_disclosure_title` / `_body` (feature/home strings). The
  body names every kind of data read (screen IDs, Facebook labels, TikTok open, browser address bar,
  YouTube channel names) and says nothing is stored or sent.

Keep the disclosure, this section and the privacy policy in step whenever the service reads
something new.

## 3. Data safety form

- **Does the app collect or share any of the required user data types?** No.
- Rationale: all processing is on the device. The only network request fetches signed detection rules
  from `raw.githubusercontent.com` with no personal data or identifiers. Crash reporting is a no-op
  (`NoOpCrashReporter`); no analytics or ads SDKs.
- Android's own backup includes `stats.db` only (counts per day); that goes to the user's Google
  account under Android backup, which Play does not count as collection by the developer.
- **Is data encrypted in transit?** Yes (HTTPS only for the rules download).
- **Can users request deletion?** No data is held by the developer; uninstalling or clearing app data
  removes everything.

## 4. Foreground service (special use)

Play Console › App content › Foreground service permissions › `FOREGROUND_SERVICE_SPECIAL_USE`.

> The optional "Reels Blocker is on" notification runs the accessibility service in the foreground so
> that phone makers' battery managers (vivo, Xiaomi, OPPO, Huawei) don't close the blocker. It is
> user-visible, silent, can be turned off in Settings, and does no work of its own.

Manifest subtype: `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` in `blocker/service/src/main/AndroidManifest.xml`.

## 5. Demo video (Accessibility review)

About 60–90 s, screen recording of a release build, no voice needed; upload unlisted to YouTube.

1. Fresh install → onboarding → the prominent disclosure → tap **Agree & continue**.
2. Android Accessibility settings open → turn on Reels Blocker → return to the app (Home shows
   "Protection is running").
3. Open YouTube → tap a Short → it closes with "Blocked — stay focused". Open a normal video: it plays.
4. Open Instagram → Reels tab → closed; the home feed and DMs keep working.
5. Home → YouTube card → Blocked channels → add a channel → open its video → closed with "You blocked
   this channel".
6. Settings › About: show the privacy line and the not-affiliated disclaimer.

## 6. Privacy policy

Text: [`docs/PRIVACY_POLICY.md`](PRIVACY_POLICY.md). Publish it at a public URL (for example GitHub
Pages for this repository) and put that URL in Play Console and the store listing:
`<<PRIVACY_URL>>`. Fill in `<<CONTACT_EMAIL>>` first.

## 7. Other Play Console answers

- **Target audience:** 18 and over. Not "designed for families": child mode is a parent's tool on a
  child's phone and collects nothing.
- **Ads:** none. **In-app purchases:** none.
- **Permissions:** `INTERNET` (rules download), `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_SPECIAL_USE`, `BIND_ACCESSIBILITY_SERVICE` (service), package `<queries>` for
  the supported apps and browsers only (no `QUERY_ALL_PACKAGES`).
- **Content rating questionnaire:** utility; no user-generated content, no sharing, no location.
