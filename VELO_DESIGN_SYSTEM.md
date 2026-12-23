# Velo Permanent UI Identity & Design System Standard

> **MANDATORY PERMANENT RULE FOR EVERY SCREEN, COMPONENT, AND FUTURE STAGE:**
> Never ship flat or default Material 3 buttons, actions, tabs, menus, checkboxes, toggles, or interactive cards anywhere in Velo.

## 1. Visual Language: Tactile 3D Mimo / Duolingo Identity
Every interactive element in the app (`Button`, `IconButton`, `Action`, `Tab`, `Navigation item`, `Menu item`, `Chip`, `Card`, `Checkbox`, `Toggle`, `Sheet`, `Dialog`, `Popover`) **MUST** use Velo's shared 3D colorful design-system primitives:

- **Color & Surface**: Clear semantic / section-tinted colored face (never dull generic gray or unstyled transparent blocks for actions).
- **3D Depth & Lip**: Thick darker bottom lip (`veloLipColor`) + crisp rounded corners (`VeloRadii`: cards `20.dp`, buttons `16.dp`, icon actions `12–14.dp`, pills `999.dp`).
- **Top Highlight / Sheen**: Primary filled 3D surfaces carry a subtle top specular highlight (`Color.White.copy(alpha = 0.20f)`) or pure-gold metallic sweep (`veloGoldSweep`) for Premium.
- **Tactile Press Physics**: On touch, the face literally drops down into the bottom lip (`offset(y = pressOffsetY)` + `veloPressScale`) and springs back with `VeloMotion.bouncySpring(reduceMotion)`. Zero default Material blue ripple (`LocalRippleConfiguration provides null`).
- **Gentle Live Idle Motion**: Primary CTAs, active nav droplets, icon wells, and crowns gently breathe/float (`veloIdleBreath`, `veloIdleFloat`) when untouched, automatically honoring `VeloDS.reduceMotion` and `VeloDS.motionLevel == "full"`.

## 2. Typography & Multilingual Polish (RTL / LTR)
- **Brand Fonts**: Readex Pro (`VeloReadexFamily`) for headings/English, IBM Plex Sans Arabic (`VeloArabicFamily`) for Arabic UI/body, and JetBrains Mono (`VeloMonoFamily`) for tabular metrics (`tnum`).
- **Global Inheritance**: `VeloTheme` provides `ProvideTextStyle(veloType.body)` globally so even nested `Text(...)` never reverts to default Roboto.
- **No Clipping**: Always keep generous `lineHeight` (`1.4.em–1.55.em`) for Arabic ascenders/descenders and clean ellipsis/wrapping (`maxLines`), full RTL/LTR mirroring, and zero truncated titles.

## 3. Shared Primitives (Never Copy-Paste One-Off Flat UI)
Always compose from `com.mediaarchiver.ui.designsystem`:
- **Actions & Buttons**: `VeloButton`, `VeloIconButton`, `VeloLayoutToggleButton`, `VeloIconAction`, `VeloChip`, `VeloSegmentedControl`
- **Cards & Bento Tiles**: `VeloGradientTileCard` (shared hero/Home/Tools 3D gradient bento tile), `VeloBentoCard`, `VeloCollapsibleCard`
- **Menus & Forms**: `VeloDropdownField`, `VeloDropdownMenu`, `VeloDropdownMenuItem`, `VeloTextField`, `VeloSearchField`, `VeloToggle`, `VeloCheckbox`
- **Overlays & States**: `VeloBottomSheet`, `VeloDialog`, `VeloConfirmSheet`, `VeloToastHost`, `VeloEmptyState`, `VeloLinearProgress`, `VeloCircularProgress`
- **Premium**: `veloGoldSweep` **on the single unified Premium container/block (`ONE block`)**—never per-row inside a comparison table or feature list.

## 4. Accessibility & Quality Bar
- **Touch Targets**: Minimum `48.dp × 48.dp` on every interactive control (`minimumInteractiveComponentSize()`).
- **Contrast**: WCAG AA foreground/background contrast across Soft Dark, AMOLED Dark, and Warm Light themes.
- **Complete Interactive States**: Explicitly style `default`, `pressed`, `selected`, `disabled`, `loading`, `empty`, and `error` states.
