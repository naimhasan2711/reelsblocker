# Contributing

## Code style

- Kotlin, formatted by **ktlint** (android_studio style, `.editorconfig`). Run `./gradlew ktlintFormat`.
- **detekt** must pass with zero issues. Don't add baselines; fix the code or justify a config change in a PR.
- No `TODO:`/`FIXME:` in shipped code — add an entry to `docs/BACKLOG.md` instead.
- Never log screen content, URLs, titles or user input. Use `AppLogger` (no-op in release).
- Respect module boundaries (`./gradlew checkModuleGraph`). Features never depend on each other.

## Commits

[Conventional Commits](https://www.conventionalcommits.org/): `feat(engine): …`, `fix(service): …`,
`docs: …`, `build: …`, `test: …`, `chore(deps): …`. Signed commits are recommended.

## Dependencies

- Add versions only to `gradle/libs.versions.toml`; no dynamic versions.
- After changing dependencies, regenerate verification metadata in the same PR:
  `./gradlew --write-verification-metadata sha256 help assembleDebug assembleRelease test lint`
- Prefer stable, widely used libraries; justify new ones in the PR (and an ADR if security-relevant).

## Pull request checklist

- [ ] Gates pass locally: `./gradlew ktlintCheck detekt checkModuleGraph test koverVerify lint` and `./gradlew -p build-logic test`
- [ ] Tests added/updated (engine/domain coverage ≥ 85 %)
- [ ] Docs updated (ARCHITECTURE / ADR / THREAT_MODEL / DETECTION_RULES / BLOCKING as relevant)
- [ ] No new permissions, exported components or network calls without an ADR
- [ ] UI changes include previews (light/dark, font 2.0, RTL) and screenshot tests (from P3)

## Pre-commit hooks

`pip install pre-commit && pre-commit install` runs gitleaks and ktlint before each commit.

## Screenshot tests

UI changes must keep the screenshot goldens in `app/src/test/screenshots` current (ADR-044):

```bash
./gradlew recordRoborazziDebug   # re-render after an intended UI change, commit the PNGs
./gradlew verifyRoborazziDebug   # compare against the committed PNGs before opening a PR
```

CI renders the screens on every `test` run but doesn't compare pixels, because font antialiasing
differs between operating systems. Reviewers check the PNG diffs in the pull request.
