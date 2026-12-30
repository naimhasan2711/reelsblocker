# Release process

## Versioning

- `versionName`: SemVer `MAJOR.MINOR.PATCH`.
- `versionCode`: `MAJOR * 1_000_000 + MINOR * 10_000 + PATCH * 100 + BUILD` (BUILD 0–99 for
  re-uploads of the same version). Pre-1.0 builds use small codes starting at 1000.

## Signing

- **Play App Signing** holds the app signing key. We only hold the **upload key**.
- The upload keystore lives only in the protected `play-release` GitHub environment as
  `UPLOAD_KEYSTORE_B64` plus password/alias secrets. It is never committed (`.gitignore`, gitleaks).
- A release build without the key (`REELS_UPLOAD_STORE_FILE` and its passwords) fails instead of
  producing an unsigned APK/AAB. For an unsigned local release pass `-Preels.allowUnsigned=true`.

## Pipeline

Every push and pull request runs `.github/workflows/ci.yml` (ktlint, detekt, debug build, unit tests,
informational screenshot comparison). The release workflow below is planned, not written yet.

Not set up yet. Planned as its own workflow, separate from the GitHub release below:
placeholder check → full verification → signed AAB → Play **internal** track → artifacts
(AAB, R8 mapping, CycloneDX SBOM).

## Staged rollout

Internal → closed testing → production at **1 % → 5 % → 20 % → 50 % → 100 %**, holding each step
≥ 24 h and advancing only if crash-free users ≥ 99.8 % and ANR-free sessions ≥ 99.9 %
(opt-in data, brief §7).

## Rollback

1. Halt the rollout in Play Console.
2. If the problem is detection-related, ship a fixed signed rule set first (no app release needed).
3. Otherwise release a fixed build with a higher `versionCode` (Play can't downgrade).

## GitHub release

1. Copy the build to `apk/ReelsBlocker.apk`, write `.github/release-notes/v<version>.md`, commit and push.
2. When CI is green: `git tag -a v<version> -m "Reels Blocker <version>"`, then `git push origin v<version>`.
   `.github/workflows/release.yml` publishes the release with that APK.
