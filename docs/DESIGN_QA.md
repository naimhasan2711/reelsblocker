# Design QA

Status: tokens defined (P0). Component specs and the QA checklist are completed in P3.

## Tokens (`core:designsystem`)

| Token | Values |
|---|---|
| Palette | Navy base (`#0B0D26` dark bg, `#F6F6FC` light bg), violet primary, teal secondary; no red brand color |
| Semantic | success / warning / danger + containers, per theme |
| Spacing | 4 dp grid: 2, 4, 8, 12, 16, 24, 32, 48; min touch target 48 dp |
| Shapes | 8 / 12 / 16 / 24 / 28 dp corners |
| Elevation | 0 / 1 / 3 / 6 dp (tonal) |
| Motion | 150 / 250 / 400 / 600 ms; emphasized easing; `bouncy()` and `gentle()` springs; `reduced` flag |
| Type | Material 3 scale in sp; `tabularFigures()` for counters and timers |

## Contrast

`ContrastTest` (JVM) asserts WCAG AA (≥ 4.5:1) for every text/background pair and semantic color in
both themes. Add a pair there whenever a new text color is introduced.

## Checklist (P3)

- [ ] Spacing and alignment on 360 dp, large phone, foldable, tablet
- [ ] Contrast in light/dark
- [ ] Motion timing per signature animation; reduce-motion fallbacks
- [ ] Haptics respect the system setting
- [ ] TalkBack order and labels; font scale 200 %; RTL
