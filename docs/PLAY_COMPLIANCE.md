# Google Play compliance

Status: skeleton (P0). Completed in P6 (acceptance criterion 7).

## Trademark rules (apply from day one)

- No YouTube logo, red play-button imagery, or "YouTube" in the app name or icon. The icon is a
  violet→teal shield (see `app/src/main/res/drawable/ic_launcher_foreground.xml`).
- Store text mentions YouTube only descriptively ("works with YouTube Shorts").
- Disclaimer in the store listing and the About screen: *"Not affiliated with, endorsed by, or
  sponsored by Google LLC or YouTube."*

## Sections to complete

1. Accessibility API declaration (core functionality, why `isAccessibilityTool=false`)
2. Prominent disclosure copy (shown before Accessibility settings; explicit "Agree & continue")
3. Data safety form answers (no data collected or shared by default; optional crash reports)
4. Demo video script for the Accessibility review
5. Privacy policy link: `<<PRIVACY_URL>>`
