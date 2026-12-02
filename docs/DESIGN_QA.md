# Design QA

Status: tokens (P0) and the shared component set (P2 UI pass) done. Signature animations and the full QA checklist: P3.

## Tokens (`core:designsystem`)

| Token | Values |
|---|---|
| Palette | Navy base (`#0B0D26` dark bg, `#F6F6FC` light bg), violet primary, teal accent; no red brand color. Every Material role is set in both themes (surface containers, outline variant, error), so nothing falls back to Material's baseline lavender. Tonal roles (`secondaryContainer`) stay in the violet family so chips and tonal buttons match the rest of the UI |
| Semantic | success / warning / danger + containers, per theme |
| Spacing | 4 dp grid: 2, 4, 8, 12, 16, 24, 32, 48; min touch target 48 dp |
| Shapes | 8 / 12 / 16 / 24 / 28 dp corners |
| Elevation | 0 / 1 / 3 / 6 dp (tonal) |
| Motion | 150 / 250 / 400 / 600 ms; emphasized easing; `bouncy()` and `gentle()` springs; `reduced` flag |
| Type | Plus Jakarta Sans variable font (OFL, ADR-041); Material 3 scale in sp; `tabularFigures()` for counters and timers |

## Components (`core:designsystem` → `component/`)

Screens build from these only; no ad-hoc cards, colors or sizes in feature code.

| Component | Use |
|---|---|
| `ReelsCard` | Every card: `shapes.large`, `surfaceContainerLow`, 1 dp `outlineVariant` border; `selected` = 2 dp primary border + primary tint |
| `StatusBanner` / `StatusPill` | Health problems (danger/warning, with optional action) and the "Protection is running" pill (success) |
| `ProgressRing` | Hero status on Home (count / limit, allowance left, lock) and the Blocked overlay; animated unless reduce-motion |
| `ChoiceRow` | Single-choice lists (mode, limit action): whole row is the target, announced as a radio button, inside a `selectableGroup` |
| `ValueStepper` | − value + with tonal icon buttons and content descriptions ("Decrease" / "Increase") |
| `IconBadge`, `SectionHeader` | Leading icons and the brand mark; section titles (announced as headings) |
| `ReelsIcons`, `ReelsSizes` | One Material Symbols icon family as vector drawables; fixed icon, badge and ring sizes |
| `formatCountdown` | The one timer format (`4:07`, `1:05:09`) used by Home and the Blocked overlay |

| `PrimaryButton` | The one main action per screen: full width, 56 dp |
| `SettingsRow`, `SwitchRow` | Settings lists; whole row is the touch target |
| `ReelsTopBar` | Secondary screens: title + mirrored back arrow |
| `StatTile`, `BarChart` | Stats totals and the daily chart (single series, primary hue, 4 dp rounded tops, 2 dp gaps, tap to select, values exposed to TalkBack) |
| `PinPad`, `PinDots`, `PinPromptDialog` | PIN entry everywhere (68 dp keys, haptic + spoken error) |
| `RollingText`, `Modifier.breathing` | Counter roll and the breathing active ring (static with reduce motion) |

## Contrast

`ContrastTest` (JVM) asserts WCAG AA (≥ 4.5:1) for every text/background pair and semantic color in
both themes. Add a pair there whenever a new text color is introduced.

## Glass and adaptive layout

| Piece | Rule |
|---|---|
| Glass (`GlassState.kt`, ADR-042) | Only on bars floating over scrolling content: phone navigation bar, Schedules and Lock top bars. 24 dp blur, 72 % surface tint, 95 % tint fallback below Android 12, solid with "Reduce transparency" |
| Window classes (`Adaptive.kt`, ADR-043) | < 600 dp: bottom glass bar. ≥ 600 dp or height < 480 dp: navigation rail. ≥ 840 dp: two-pane Home, four-up Stats totals |
| Reading width | Single-column screens capped at 640 dp, centred (`Modifier.readableWidth()`) |
| Large text | Values shrink to fit instead of truncating (`StatTile`), paired buttons stack above 130 % font scale |

## Screenshots (ADR-044)

`./gradlew recordRoborazziDebug` re-records `app/src/test/screenshots`; `./gradlew verifyRoborazziDebug`
compares. Review the diff of the PNGs in every UI pull request.

## Checklist

- [x] Spacing and alignment on phone, landscape phone and tablet (screenshot tests)
- [x] Contrast in light/dark (`ContrastTest`; glass never sits behind body text)
- [x] Motion timing per signature animation; reduce-motion fallbacks
- [x] Font scale 200 % (screenshot tests: Home, Stats, Settings, Lock, onboarding, Blocked overlay)
- [x] Haptics use Compose haptic feedback, which follows the system setting
- [ ] TalkBack walkthrough on a device; RTL layout review
