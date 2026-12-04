# Insight AA Utility — Mobile & Web Cockpit UI Design System

**Document:** `design.md`  
**Version:** 1.2 (adds §19–§27: extended tokens, theme variants, web layout blueprints, state matrices, content patterns)  
**Visual direction:** Premium automotive glass / dark cockpit / precise diagnostic tooling  
**Reference:** Approved rounded-square Insight AA Utility app icon (dark navy glass, silver vehicle and gear, electric blue arc, blue edge lighting).  
**Platform:** Mobile & Web Cockpit (Android app, Node.js desktop/tablet web frontend)  
**Status:** Canonical design system and implementation specification

---

## 1. Design intent

Translate the app icon into a cohesive **premium automotive utility interface**. The app should look like a modern vehicle's digital cockpit: calm, technically credible, high contrast, precise, and responsive. Glass is a *material* used selectively to communicate depth—not a blur effect applied to every surface.

### Design principles

1. **Instrument clarity first.** Technical content, vehicle state, warnings, and primary actions remain legible at a glance.
2. **Dark navy foundation.** Avoid plain black everywhere. Use layered midnight/navy surfaces that relate directly to the icon.
3. **Electric-blue focus.** Cyan/blue light identifies active controls, connected state, and key affordances; it should not compete with critical warnings.
4. **Silver precision.** Cool white and desaturated metallic strokes echo the vehicle/gear illustration, without skeuomorphic chrome everywhere.
5. **Controlled glass depth.** Use restrained blur, translucent fills, bevel-like edge highlights, and soft inner glows on hero surfaces and floating elements.
6. **Authentic automotive utility.** No fake engine telemetry, connectivity claims, or vehicle diagnostics. All states must reflect actual data.
7. **Accessible and performant.** Reduced motion, no-blur fallbacks, touch targets, responsive layouts, and sensible contrast are non-negotiable.

### Desired perception

**Professional > flashy.** The visual language should feel as polished as a premium vehicle display, not like a gaming HUD, cyberpunk dashboard, or overly luminous neon theme.

---

## 2. Visual translation from the icon

| Icon feature | UI design interpretation | Typical placement |
|---|---|---|
| Rounded glass tile | High-radius cards with translucent navy faces | Vehicle summary, primary action cards |
| Midnight-blue glass | Deep layered backgrounds, gentle gradients | App shell, sheets, top app bar |
| Cyan/blue illuminated perimeter | Fine active borders and focus rings | Selected tabs, active controls, connection state |
| Silver car illustration | Cool white typography, restrained silver iconography | Navigation, vehicle details, technical data |
| Gear symbol | Mechanic/diagnostic tool vocabulary | Tools and settings icons |
| Blue swoosh | Directional motion, data activity, progress | Sync/progress, select charts, launch artwork |
| Glossy upper-left reflection | Subtle directional surface highlight | Hero cards and modal sheets |

**Avoid:** full-strength glowing borders on every element, oversized car silhouettes behind body text, constant animated blue pulses, fake 3D gauges, or heavy gradients behind dense diagnostic tables.

---

## 3. Color tokens

Use semantic tokens in code, not scattered hardcoded hex values. Values below are a starting palette; validate against actual device displays and content.

### 3.1 Foundation

| Token | Hex / value | Intended use |
|---|---|---|
| `color.bg.base` | `#060D19` | Root app background |
| `color.bg.deep` | `#040914` | Immersive/low-light sections |
| `color.bg.raised` | `#0C1B2E` | Standard cards and panels |
| `color.bg.elevated` | `#11243B` | Elevated components |
| `color.bg.overlay` | `#071322` | Overlay fallback |
| `color.surface.glass` | `rgba(24, 49, 78, 0.64)` | Glass card fill |
| `color.surface.glassStrong` | `rgba(18, 42, 70, 0.88)` | App bar, sheets, important controls |
| `color.surface.highlight` | `rgba(231, 245, 255, 0.09)` | Upper glass sheen |
| `color.border.subtle` | `rgba(184, 214, 237, 0.13)` | Default panel edge |
| `color.border.glass` | `rgba(198, 228, 250, 0.25)` | Highlighted glass edge |
| `color.border.active` | `#1AA8F4` | Active selection border |

### 3.2 Brand and content

| Token | Hex | Intended use |
|---|---|---|
| `color.brand.primary` | `#139EF2` | Main action, selected state |
| `color.brand.cyan` | `#13D5F5` | Accent and illumination |
| `color.brand.deep` | `#0864BD` | Gradient end / pressed state |
| `color.text.primary` | `#F2F7FC` | Primary headings, key values |
| `color.text.secondary` | `#B0C3D7` | Labels, descriptions |
| `color.text.muted` | `#8198B1` | Low-priority metadata |
| `color.icon.primary` | `#E2EFFA` | Standard icons |
| `color.icon.secondary` | `#9FBAD0` | Secondary icons |
| `color.divider` | `rgba(170, 204, 230, 0.15)` | Separators |

### 3.3 Functional state colors

| Token | Hex | Use |
|---|---|---|
| `color.status.success` | `#47D6A2` | Connected, completed, healthy |
| `color.status.warning` | `#FFCB69` | Attention required |
| `color.status.error` | `#FF7385` | Fault, failure, destructive action |
| `color.status.info` | `#6FC8FF` | Informational state |
| `color.status.offline` | `#A5B1C2` | Disconnected or unavailable |

**Status communication rule:** Always combine status color with a text label and/or shape/icon. Never use blue for an error or red solely as decoration.

### 3.4 Gradients

- **App background:** `linear-gradient(160deg, #0B1A2C 0%, #060D19 52%, #07182B 100%)`.
- **Glass face (subtle):** `linear-gradient(145deg, rgba(198,230,255,.11) 0%, rgba(29,59,94,.08) 28%, rgba(11,29,51,.08) 100%)` layered over `color.surface.glass`.
- **Brand action:** `linear-gradient(115deg, #0864BD 0%, #139EF2 57%, #13D5F5 100%)`.
- **Metallic accent:** `linear-gradient(120deg, #F3F8FD 0%, #AEC3D7 48%, #E6F1FA 100%)` for *decorative* artwork only.

Use non-gradient solid fills for dense forms and tables whenever possible.

### 3.5 Web CSS Custom Property Schema

The web cockpit frontend maps the semantic tokens directly to CSS custom properties:

```css
:root {
  /* Foundation */
  --bg-base: #060D19;
  --bg-deep: #040914;
  --bg-raised: #0C1B2E;
  --bg-elevated: #11243B;
  --bg-overlay: rgba(4, 9, 20, 0.82);

  /* Glass Materials */
  --surface-glass: rgba(24, 49, 78, 0.64);
  --surface-glass-strong: rgba(18, 42, 70, 0.88);
  --surface-glass-subtle: rgba(16, 34, 56, 0.48);
  --surface-highlight: rgba(231, 245, 255, 0.09);
  --surface-sheen: linear-gradient(145deg, rgba(198, 230, 255, 0.11) 0%, rgba(29, 59, 94, 0.08) 28%, rgba(11, 29, 51, 0.08) 100%);
  --surface-sheen-hero: linear-gradient(135deg, rgba(231, 245, 255, 0.14) 0%, rgba(19, 158, 242, 0.06) 35%, rgba(6, 13, 25, 0.02) 100%);

  /* Borders & Focus Rings */
  --border-subtle: rgba(184, 214, 237, 0.13);
  --border-glass: rgba(198, 228, 250, 0.22);
  --border-active: #1AA8F4;
  --border-cyan: #13D5F5;

  /* Brand Accents */
  --brand-primary: #139EF2;
  --brand-cyan: #13D5F5;
  --brand-deep: #0864BD;
  --brand-gradient: linear-gradient(115deg, #0864BD 0%, #139EF2 57%, #13D5F5 100%);
  --brand-glow: 0 0 24px rgba(19, 158, 242, 0.35);

  /* Typography & Content */
  --text-primary: #F2F7FC;
  --text-secondary: #B0C3D7;
  --text-muted: #8198B1;
  --icon-primary: #E2EFFA;
  --icon-secondary: #9FBAD0;
  --divider: rgba(170, 204, 230, 0.15);

  /* Functional Status */
  --status-success: #47D6A2;
  --status-warning: #FFCB69;
  --status-error: #FF7385;
  --status-info: #6FC8FF;
  --status-offline: #A5B1C2;
}
```

---

## 4. Material system: glass, lighting, and depth

### Material levels

| Level | Description | Use | Blur guidance |
|---|---|---|---|
| `material.flat` | Solid deep navy | Text-heavy lists, diagnostics | None |
| `material.soft` | Opaque navy with a light top-edge tint | Standard cards and rows | None |
| `material.glass` | Translucent navy + edge highlight | Dashboard hero, floating controls | 12–20 dp/pt when available |
| `material.glassStrong` | High-opacity glass | Bottom navigation, toolbar, modal | 16–24 dp/pt when available |
| `material.illuminated` | Glass plus a *local* cyan edge/accent | Active vehicle or selected feature | Same as glass |

**Implementation note:** Blur should sample content behind the surface rather than blur the surface's own text. On devices/platforms where real backdrop blur is unsupported or expensive, use the opaque fallback tokens and preserve elevation via borders.

### Recommended glass card recipe

- Background: `color.surface.glass` over the dark app background.
- Corner radius: **24 dp** (large hero cards: **28 dp**).
- Border: **1 dp** in `color.border.glass`, preferably stronger on top/left and weaker on bottom/right.
- Inner top sheen: low-opacity white-to-transparent wash limited to upper 25–35% of card.
- Shadow: navy/black at ~20–28% opacity, vertical offset ~8 dp, blur ~24 dp; tune by platform.
- Optional cyan edge light: thin **1–2 dp** strip or localized gradient at the active edge. **Never outline every card in cyan.**
- Content: fully opaque text/icons on top of the material.

### Lighting rules

Use a consistent light source from **upper-left**. Reflections should not obscure labels. Use bloom on selected hero objects only; keep the app shell and scrolling rows matte. On low-end devices, disable dynamic blur, large shadows, and animated glows before reducing content fidelity.

---

## 5. Typography

Use a modern, technical—but not decorative—type system. Recommended: **Inter** for cross-platform consistency; fallback to native system typeface (Roboto/Android, SF Pro/iOS). Ensure excellent numeral rendering; use tabular numerals where telemetry or comparisons demand alignment.

| Role | Size | Weight | Line height | Usage |
|---|---:|---|---:|---|
| Display | 30–34 sp/pt | 700 | 36–40 | Primary vehicle/overview headline |
| Heading L | 24 | 700 | 30 | Main screen title |
| Heading M | 20 | 650–700 | 26 | Card group title |
| Heading S | 16–18 | 600 | 22–24 | Card heading |
| Body | 15–16 | 400–500 | 22–24 | Descriptions and settings |
| Label | 13–14 | 500–600 | 18–20 | Form labels, tab labels |
| Caption | 12–13 | 500 | 16–18 | Secondary metadata |
| Reading value | 26–34 | 650–700 | 32–40 | Major diagnostic reading |

- Use sentence case for headings and buttons; reserve uppercase for compact tags and abbreviated technical units.
- Avoid italicized brand typography for in-app content; the app icon can remain expressive while the interface stays legible.
- Minimum practical body size: **14 sp/pt**. Support dynamic type / font scaling.
- Present values with explicit units (`12.6 V`, `84 °C`, `2,150 rpm`) and sensible precision.

---

## 6. Layout and geometry

### Design grid

- Base spacing unit: **4 dp**.
- Common spacing scale: `4 / 8 / 12 / 16 / 20 / 24 / 32 / 40`.
- Typical screen horizontal margins: **16 dp** (compact); **20–24 dp** on wider phones.
- Between dashboard cards: **12–16 dp**.
- Within standard cards: **16–20 dp**.
- Minimum tap target: **48 × 48 dp** Android; **44 × 44 pt** iOS, with **48** preferred for shared designs.
- Typical card radius: **20–24 dp**; hero: **28 dp**; buttons: **14–18 dp**; chips: **12 dp or pill**.

### Mobile shell

1. Respect safe areas, cutouts, status bar, navigation bar, and keyboard insets.
2. Background gradient extends edge-to-edge; functional content remains inset.
3. The app bar is compact; logo is never oversized or squeezed.
4. Persistent bottom navigation is reserved for 3–5 top-level destinations if the information architecture justifies them.
5. Detail pages use a back button and contextual actions rather than an overcrowded persistent bottom bar.
6. Avoid horizontal scrolling in diagnostics tables unless columns genuinely require it; prefer responsive key/value rows.

### Suggested navigation architecture (adapt to actual features)

- **Home** — vehicle state, connection, quick actions, recent activity.
- **Diagnostics** — scan, trouble codes, live readings (only where supported).
- **Tools** — available automotive workflows and utilities.
- **History** — saved scans, sessions, exported reports.
- **Settings** — app, appearance, units, device/connection preferences.

Do not create dead-end tabs for nonexistent features; route all destinations to implemented functionality or clearly mark development-only areas outside production builds.

---

## 7. Screen concepts

### 7.1 Launch / splash

- Deep navy background with the approved glossy icon centered.
- Short 250–500 ms brand reveal if platform startup allows it; never delay readiness unnecessarily.
- Avoid animation loops while loading.
- Transition from the icon's blue perimeter into the dashboard's blue accent.

### 7.2 Home / cockpit dashboard

**Visual hierarchy, top to bottom:**

1. Compact top app bar: icon/wordmark at left, contextual settings/profile action at right.
2. Vehicle hero card: selected vehicle name/model (if known), supporting identification, connection label, optional vehicle image/outline.
3. One clearly primary action: **Connect**, **Scan vehicle**, or **Resume session**, determined by actual state.
4. Status strip: battery/connection/last scan data *only if available*; show a clear `Not available` state otherwise.
5. Tool shortcuts: compact matte/soft cards with simple line icons.
6. Recent activity: readable list of sessions/events with timestamps.

**Visual example (conceptual, not asserted data):**

```text
┌──────────────────────────────────────┐
│  [icon] Insight AA Utility       ⚙    │
│                                      │
│  Your vehicle                        │
│  ╭────────────────────────────────╮  │
│  │  Selected vehicle              │  │
│  │  Not connected                 │  │
│  │                                │  │
│  │  [ Connect to vehicle       ]  │  │
│  ╰────────────────────────────────╯  │
│                                      │
│  Quick tools                         │
│  [ Diagnostics ]  [ Vehicle info ]   │
│  [ Reports     ]  [ More tools   ]   │
│                                      │
│  Recent activity                     │
│  No scans yet                        │
│                                      │
│  Home    Diagnostics   Tools  More   │
└──────────────────────────────────────┘
```

### 7.3 Connection / pairing

- Make the workflow step-based: **Choose interface → Grant permission → Connect → Verify** (only steps relevant to platform and device).
- Display actual supported connection types; don't imply Bluetooth, Wi-Fi, or wired capabilities that the app doesn't support.
- Use clear connection states: `Not connected`, `Searching`, `Connecting`, `Connected`, `Failed`, `Permission required`.
- On error, show concrete reason and next action, not generic animated failure graphics.
- Include cancel and retry controls.

### 7.4 Diagnostics / scanning

- Single prominent `Start scan` CTA.
- Progress indicated by determinate progress when progress is known; indeterminate otherwise.
- Diagnostics summary cards use status colors sparingly and display number + category, e.g., `2 stored codes` only when data confirms it.
- Code rows: code identifier, plain-language meaning when available, source/system, status, and detail affordance.
- Avoid alarmist language; distinguish confirmed issues from suggestions and missing sensor data.
- Export/share actions sit behind clear affordances and respect privacy.

### 7.5 Live data / measurements

- Prioritize readability over decorative visualizations.
- Show sensor name, large value, unit, refresh timestamp, and connection state.
- Use minimalist line charts: thin blue trace, low-contrast grid, subdued axes, clear thresholds where grounded.
- Do not interpolate unavailable readings into plausible-looking telemetry.
- Pause/resume and sampling frequency controls should reflect real behavior.
- For dense lists, use opaque surfaces, not heavy glass blur.

### 7.6 Tools catalog

- Group tools by job-to-be-done (e.g., inspect, monitor, report, maintain) based on actual features.
- Each tool card includes icon, clear title, one-line purpose, availability state.
- Prefer a compact list for >8 tools; avoid forcing large two-column tiles for complex descriptions.
- Disabled tools explain why they are unavailable.

### 7.7 History and reports

- Date-grouped records; prominent vehicle, scan type, timestamp, and result state.
- Sort/filter controls use restrained glass dropdowns/sheets.
- Report details use plain, export-friendly layouts—less glow, more legibility.
- Include empty, loading, failed-to-load, and offline states.

### 7.8 Settings

- Conventional grouped settings cards with simple dividers.
- Example groups: Connection, Vehicle, Display & units, Notifications, Data & privacy, About.
- Use native-style switches and clear feedback. Avoid decorative, unrecognizable toggle styles.

---

## 8. Component library

### Buttons

- **Primary:** blue gradient or solid blue fill, white high-contrast label, radius 16, height **52 dp**; optional leading icon. Small soft glow only when emphasized.
- **Secondary:** opaque/soft navy fill, subtle silver edge, primary text; height **48–52 dp**.
- **Tertiary:** text + icon, no glass container unless necessary.
- **Destructive:** error-colored label/fill with confirmation for irreversible operations.
- States: enabled, pressed, disabled, loading, focus, keyboard focus, and error.
- Loading must preserve button width and prevent duplicate submissions.

### Cards

- **Hero card:** glass material, 24–28 radius, primary action and concise summary.
- **Standard card:** soft/opaque material, 20–24 radius, subtle border.
- **Status card:** solid background, left state stripe or icon, no decorative glow.
- **Metric card:** label + actual numeric reading + unit + timestamp/status.

### Navigation

- **Top bar:** translucent strong navy, optional light top sheen; min icon targets 48 dp.
- **Bottom nav:** strong glass over a dark/opaque scrim, restrained blur, active item indicated by cyan icon/short bar *and* clear label. Unselected icons silver-gray.
- **Tabs:** underline or selection capsule; not both concurrently unless strongly justified.

### Forms and selection

- **Input:** opaque elevated background, 1 dp subtle edge, 14–16 radius, 48–56 dp height, persistent label when useful.
- **Focused input:** border changes to blue; never rely on glow alone.
- **Dropdown / selector:** native accessibility semantics; sheet or anchored menu according to platform.
- **Chips:** clear selected vs unselected color and border; no tiny hit targets.
- **Switch:** native or faithful platform behavior; blue on-state, neutral off-state.

### Dialogs and sheets

- Strong-glass or opaque navy background, 24–28 dp upper radius for sheets.
- Visible title, concise body, clearly separated actions.
- Background dim: dark navy scrim 55–70% opacity as needed for legibility.
- Avoid glass-on-glass stacking beyond two perceived layers.

### Feedback and utilities

- **Progress:** slim blue bar or spinner with label; avoid fake completion percentages.
- **Toast/snackbar:** solid/strong glass, readable content, relevant action.
- **Badges:** functional only (e.g., connected, warning). Not decorative.
- **Tooltips:** short, accessible, and dismissible.
- **Skeletons:** matte, non-flashing placeholders with reduced-motion alternative.

---

## 9. Icons and illustration

- Use one consistent 2 dp-stroke rounded line-icon family; align to 24 dp grids.
- Resting icons: silver/soft white. Active icons: brand blue. Warnings: semantic colors.
- Reserve the approved 3D/glossy app icon for launcher, splash, onboarding, and brand identity—not every list item.
- Use abstract car/gear/circuit motifs sparingly as background artwork at low opacity.
- Never use automotive manufacturer logos without authorization.
- For app-launcher delivery: create platform-specific adaptive/icon assets from the approved concept; avoid depending on text within small launcher icon sizes (wordmark can disappear at small sizes). Keep the visual symbol recognizable.

---

## 10. Interaction and motion

### Motion tokens

| Motion | Duration | Easing / behavior |
|---|---:|---|
| Button feedback | 100–160 ms | Ease-out; subtle scale to 0.98 or tint |
| Tab selection | 160–220 ms | Ease-in-out |
| Card enter | 180–260 ms | Short fade + 6–10 dp translate |
| Sheet open/close | 220–320 ms | Platform-standard easing |
| Connection state | 200–400 ms | One restrained transition; no permanent pulse |
| Chart update | 150–250 ms | Minimal interpolation if data is continuous |

- Avoid parallax and animated neon glows as default behavior.
- Provide reduced-motion variants: remove nonessential scaling/sliding and use simple state changes.
- Haptics for successful important actions may be used lightly, respecting user/device settings.
- Never animate readings to values not yet received from the source.

---

## 11. Accessibility and trust

- Aim for WCAG 2.2 AA contrast: **4.5:1** for normal text; **3:1** for large text and meaningful non-text UI boundaries where applicable.
- Validate all colors in *actual composited glass states*, not just isolated palette swatches.
- Allow font scaling without clipping controls, labels, or diagnostic values.
- Expose labels, roles, states, and ordering to screen readers.
- Offer visible focus indications for keyboards and accessibility switches.
- Keep tap targets generous and separate adjacent destructive controls.
- Avoid communicating diagnostic severity via color alone.
- Clearly distinguish **live**, **cached**, **last known**, **estimated**, and **unavailable** data.
- Respect OS dark mode, high contrast, reduce transparency, battery saving, and reduced-motion preferences where supported.
- If the visual system eventually supports light mode, design it separately—do not simply invert dark colors.

---

## 12. Performance and rendering requirements

1. Use **static gradients** and **opaque cards** as baseline; promote only a small number of surfaces to real backdrop blur.
2. Avoid nested blur across scroll containers and text-heavy panels.
3. Cache lightweight assets; ship vector assets where suitable, raster glossy artwork at correct resolution.
4. Minimize overdraw from translucent layers, huge shadows, and multi-stop animated gradients.
5. Use list virtualization/lazy rendering for long scan histories or diagnostic lists.
6. Keep connection, scan, and data refresh tasks off the UI thread.
7. Respect platform safe areas and keyboard insets; verify on compact and large phones.
8. Test 60 Hz and higher-refresh displays, budget devices, and battery-saver mode.
9. Offer a **reduced effects** rendering mode: opaque navy panels, no backdrop blur, no glow; preserve all functionality and state hierarchy.
10. Target smooth interaction and scroll behavior; profile frame timing rather than assuming visual effects are cheap.

---

## 13. Theme token starter schema

This is an illustrative, framework-neutral JSON representation. Map semantic keys into the app's actual styling and theme architecture rather than directly copying JSON into unrelated files.

```json
{
  "themeName": "Insight AA Glass Dark",
  "colors": {
    "background": "#060D19",
    "backgroundDeep": "#040914",
    "surface": "#0C1B2E",
    "surfaceElevated": "#11243B",
    "glass": "rgba(24,49,78,0.64)",
    "glassStrong": "rgba(18,42,70,0.88)",
    "border": "rgba(184,214,237,0.13)",
    "glassBorder": "rgba(198,228,250,0.25)",
    "primary": "#139EF2",
    "cyan": "#13D5F5",
    "primaryPressed": "#0864BD",
    "text": "#F2F7FC",
    "textSecondary": "#B0C3D7",
    "textMuted": "#8198B1",
    "success": "#47D6A2",
    "warning": "#FFCB69",
    "error": "#FF7385",
    "offline": "#A5B1C2"
  },
  "spacingDp": [4, 8, 12, 16, 20, 24, 32, 40],
  "radiusDp": {
    "input": 14,
    "button": 16,
    "card": 22,
    "hero": 28,
    "sheet": 28
  },
  "controlHeightDp": {
    "minimumTouchTarget": 48,
    "standardButton": 52,
    "textField": 52
  },
  "blurDp": {
    "glass": 16,
    "glassStrong": 20
  },
  "motionMs": {
    "press": 140,
    "selection": 200,
    "entry": 240,
    "sheet": 280
  }
}
```

**Important:** Colors in RGBA and CSS-style gradients are *design notation*. Their concrete implementation varies across Jetpack Compose, Android Views, Flutter, React Native, SwiftUI, etc. The app's existing stack and design primitives should determine the final representation.

---

## 14. Implementation plan for an existing app

### Phase 0 — Baseline and inventory

- Identify actual UI framework, theme system, routing/navigation, current component library, icon pipeline, supported device sizes, and app screens.
- Capture screenshots of all current screens and states: normal, loading, empty, error, disabled, offline.
- Inventory reused cards, buttons, app bars, dialogs, charts, and form controls.
- Record existing accessibility/performance issues.
- Keep application logic and hardware integrations unchanged during visual migration.

**Deliverable:** screen inventory + component mapping + baseline screenshots.

### Phase 1 — Foundations

- Add semantic color, spacing, radius, typography, border, and elevation tokens.
- Implement app background and safe-area handling.
- Implement material primitives: `FlatSurface`, `SoftSurface`, `GlassSurface`, `IlluminatedSurface` (names illustrative).
- Provide solid-color fallbacks and reduced-effects setting.
- Establish screenshot/visual regression checks.

**Acceptance:** no scattered brand-color literals in newly migrated UI; readability passes on both glass and opaque fallbacks.

### Phase 2 — Core components

- Migrate buttons, inputs, cards, status indicators, navigation, toolbars, sheets, loaders, and empty states.
- Define state behavior for every component, not only its default appearance.
- Build reusable icons, dividers, chips, metric rows, and connection indicators.

**Acceptance:** shared components look consistent across screens and support pressed, disabled, error, loading, focus, and accessible states.

### Phase 3 — Screen-by-screen conversion

Suggested order:

1. Splash/onboarding and app shell.
2. Home / vehicle dashboard.
3. Connection flow.
4. Diagnostics and result details.
5. Live-data visualizations, if implemented.
6. Tools.
7. History and reports.
8. Settings and all overlays.

Migrate each feature without removing functionality; verify navigation and real data-bound states after every screen.

### Phase 4 — Polish and validation

- Tune reflection/glow strength using screenshots from actual devices.
- Test portrait/landscape, font scaling, smallest supported screen, system accessibility modes.
- Profile scrolling, transitions, blur, startup time, and memory overhead.
- Check both disconnected and connected diagnostic flows with realistic but clearly labeled test fixtures.
- Remove inconsistent legacy styling and redundant effects.

**Acceptance:** visual coherence, no functional regressions, reliable state clarity, readable charts and forms, graceful low-effects fallback.

---

## 15. Definition of done

A UI refresh based on this design is complete only if:

- [ ] The app visually resembles the approved glass icon without copying its 3D effects indiscriminately.
- [ ] The whole app uses one semantic dark-navy, cyan, and silver color system.
- [ ] Interactive components share consistent sizing, radii, borders, and visual states.
- [ ] The home screen's primary task and connection state are unambiguous.
- [ ] Every actual feature and route remains reachable and functional.
- [ ] Diagnostic/warning states communicate severity independently of color.
- [ ] No fake readings, status claims, or placeholder functionality appear in production.
- [ ] Glass is limited to appropriate surfaces; dense information remains readable.
- [ ] Accessibility contrast, screen reader behavior, and minimum touch targets are verified.
- [ ] Reduced-motion and reduced-effects fallbacks work.
- [ ] Loading, offline, empty, permission-denied, and error states are fully styled.
- [ ] Scrolling/navigation performance is tested on representative physical devices.
- [ ] Brand asset variants (launcher, splash, header) are appropriately sized and tested.
- [ ] Final screenshots are reviewed for consistency against the app icon.

---

## 16. Designer/developer handoff notes

**Keep the approved icon as the brand reference, not as a flattened screenshot of the entire UI.** The image works because it combines a deep navy base, reflective glass, cool silver, and one strong electric-blue light source. Translate those ingredients into reusable tokens and disciplined surfaces. Functional automotive workflows should remain clear, fast, and trustworthy.

**Priority order:** usability and accuracy → visual consistency → accessible contrast → subtle premium depth → ornamental effects.

**Scope boundary:** This document proposes a target design, not a claim about the current app's screens, components, supported vehicle protocols, or code architecture. Before applying it, reconcile the proposed navigation and components with the actual repository.

---

## 17. Web Cockpit Architecture & Implementation Specification

The web interface acts as the command center for desktop and tablet environments, directly controlling the automotive package preparation engine and ADB phone link.

### 17.1 Layout Grid & Breakpoints

| Breakpoint | Window Width | Layout Structure | Navigation & Controls |
|---|---|---|---|
| Desktop Cockpit | `≥ 1100px` | 2 Columns: 1.25fr (Package Intake & Profile) : 0.95fr (Guidance & Telemetry) | Full sticky glass header with live telemetry pills and effect toggles |
| Tablet Cockpit | `800px – 1099px` | 2 Columns or stacked 1 Column, 2x2 stepper grid | Compact telemetry bar, wrapped controls |
| Mobile Cockpit | `< 800px` | Single column stacked; full-width touch targets (≥ 52 dp) | Vertically stacked header, safe-area padding (`env(safe-area-inset-*)`) |

### 17.2 Web Cockpit Component Inventory

1. **Sticky Glass App Bar (`.app-bar`)**
   - Translucent surface: `rgba(18, 42, 70, 0.88)` with `backdrop-filter: blur(24px)`.
   - Brand lockup: App icon tile with subtle cyan perimeter glow + `Insight AA Utility v1.0.0` wordmark.
   - Live Telemetry:
     - Java/Apktool Engine health pill with animated status dot.
     - Connected Phone ADB status pill (`Phone Linked` with serial number, or `No phone connected`).
   - No effects toggle: glass is always on. The matte fallback applies automatically (see §20).

2. **Cockpit Dashboard Hero (`.cockpit-hero`)**
   - Radius: **28px**; elevation shadow: `0 20px 48px -10px rgba(0,0,0,0.65)`.
   - Upper sheen reflection wash: `linear-gradient(135deg, rgba(231,245,255,.14) 0%, rgba(19,158,242,.06) 35%, transparent 100%)`.
   - Instruments: Target platform (`Android Auto`), Profile (`Parked Game` / `Navigation`), and Engine version (`Apktool 3.0.3`).

3. **Holographic Glass Dropzone (`.dropzone`)**
   - Dashed glass border with 1.5px stroke in `rgba(198, 228, 250, 0.22)`.
   - Hover / dragover state: Illuminates perimeter in `#1AA8F4` and casts soft cyan bloom `0 0 24px rgba(19, 158, 242, 0.2)`.
   - Accepts `.apk` and multi-split `.xapk` bundles.

4. **Installed Apps Phone Drawer (`.app-picker`)**
   - Floating glass sheet modal over `rgba(4, 9, 20, 0.82)` blurred backdrop.
   - Live search input filtering installed packages pulled directly via ADB `pm list packages -3`.
   - One-click selection populates package metadata into the intake card.

5. **Profile Matrix & Modifier Toggles**
   - Segmented glass radio cards with active state cyan focus ring and badge chips (`Recommended` / `Advanced`).
   - Modifier toggles: `Add .patched` (side-by-side installation) and `Gamepad` (steering wheel / USB controller declarations).

6. **4-Stage Multi-DEX Pipeline Stepper (`.steps`)**
   - Stages: **01. Prepare** → **02. Patch** → **03. Build** → **04. Sign**.
   - Markers: Circular glass badges with glowing active pulse and checkmark completion state.
   - Determinate progress bar reflects real extraction and DEX compilation percentages.

7. **Glass Terminal Console (`.log`)**
   - Deep midnight background (`#040914`), monospaced JetBrains Mono / Consolas typography.
   - Syntax-colored log streams, auto-scroll to latest output, and one-click "Copy Log" button.

### 17.3 Performance & Reduced Effects System

To guarantee responsive performance across all hardware:
- There is no manual toggle. Matte mode is driven by `prefers-reduced-transparency: reduce` (and `prefers-contrast: more`).
- Replaces dynamic backdrop blur with opaque navy `#0C1B2E` / `#11243B`.
- Removes heavy box shadows and animated glows.
- Media query `@media (prefers-reduced-motion: reduce)` automatically removes transitions and replaces infinite progress animations with a solid accessible bar.

---

## 18. Android Native Theme Token Alignment

The native Android app in `android/app/src/main/res/values/` directly mirrors the design system tokens:

| Token Name | Android Color (`colors.xml`) | Hex Value | Purpose |
|---|---|---|---|
| `primary` | `@color/primary` | `#139EF2` | Primary automotive brand action |
| `brand_cyan` | `@color/brand_cyan` | `#13D5F5` | Accent illumination and focus highlights |
| `brand_deep` | `@color/brand_deep` | `#0864BD` | Gradient base and pressed state |
| `surface` | `@color/surface` | `#060D19` | Dark cockpit root background |
| `surface_card` | `@color/surface_card` | `#0C1B2E` | Card faces |
| `surface_elevated` | `@color/surface_elevated` | `#11243B` | Floating controls and sheets |
| `on_surface` | `@color/on_surface` | `#F2F7FC` | High-contrast cool white headings and values |
| `on_surface_variant` | `@color/on_surface_variant` | `#B0C3D7` | Secondary text and metadata |
| `outline` | `@color/outline` | `#1AA8F4` | Active selection border |
| `outline_subtle` | `@color/outline_subtle` | `#1D3B5E` | Card boundary dividers |
| `error` | `@color/error` | `#FF7385` | Critical fault state |
| `success` | `@color/success` | `#47D6A2` | Completed and connected state |
| `warning` | `@color/warning` | `#FFCB69` | Attention and prerequisite warning |

The Android theme `Theme.InsightAAUtility` extends `Theme.Material3.Dark.NoActionBar` with these tokens, ensuring a unified visual identity across both the web toolchain and native phone app.

---

## 19. Extended token set (v1.2)

The tokens in §3 and §13 cover color and basic geometry. This section fills in the rest, so every value in `public/styles.css` and the Android resources has a named, documented source. **(live)** means the value already exists in `public/styles.css`. **(new)** means it is a proposed addition.

### 19.1 Token reconciliation

The spec and the shipped code disagree in two places. The code values win, so read the tables above with these corrections:

| Token | Spec (§3 / §13) | Code (`styles.css`) | Resolution |
|---|---|---|---|
| `border.glass` | `rgba(198,228,250,0.25)` | `rgba(198,228,250,0.22)` | Use **0.22**. The lower alpha reads cleaner on 1px hairlines at 1x density. |
| Web breakpoints | 1100 / 800 | 1100 / 900 / 640 | Use the **four-tier** set in §21.1. |

### 19.2 Status tint backgrounds (live)

Low-alpha fills go with the solid status colors for badges, banners and row highlights. Text on a tint always uses the **solid** status color or `text.primary`, never the tint itself.

| Token | Value | Pairs with |
|---|---|---|
| `--status-success-bg` | `rgba(71, 214, 162, 0.12)` | `--status-success` |
| `--status-warning-bg` | `rgba(255, 203, 105, 0.12)` | `--status-warning` |
| `--status-error-bg` | `rgba(255, 115, 133, 0.12)` | `--status-error` |
| `--status-info-bg` | `rgba(111, 200, 255, 0.12)` | `--status-info` |
| `--status-offline-bg` **(new)** | `rgba(165, 177, 194, 0.12)` | `--status-offline` |

### 19.3 Radius scale (live)

| Token | px | Use |
|---|---:|---|
| `--radius-xs` | 6 | Inline code, keyboard hints, tiny tags |
| `--radius-sm` | 10 | Tag badges, list-item icons |
| `--radius-md` | 14 | Inputs, search field, icon buttons |
| `--radius-button` | 16 | All button variants |
| `--radius-card` | 22 | Standard cards, app picker on desktop |
| `--radius-hero` | 28 | Cockpit hero, bottom sheets (top corners only) |
| `--radius-pill` | 9999 | Telemetry pills, chips, toggles |

**Nesting rule:** an inner element's radius equals the outer radius minus the padding between them, with `--radius-xs` as the minimum. A 22px card with 16px padding holds inner tiles at about 6–10px, not another 22px.

### 19.4 Elevation and shadow (live + new)

Elevation comes from **surface lightness, border and shadow together**. Shadow must never be the only depth cue, because reduced-effects mode removes most of it.

| Level | Surface | Border | Shadow token | Example |
|---|---|---|---|---|
| E0 — ground | `--bg-base` + app gradient | none | none | Page background |
| E1 — inset | `--bg-deep` | `--border-subtle` | none | Log console, code blocks |
| E2 — card | `--surface-glass` / `--bg-raised` | `--border-subtle` | `--shadow-card` | `.card` |
| E3 — hero | `--surface-glass` + `--surface-sheen-hero` | `--border-glass` | `--shadow-hero` | `.cockpit-hero` |
| E4 — floating | `--surface-glass-strong` | `--border-glass` | `--shadow-float` **(new)** | App bar, snackbar |
| E5 — modal | `--surface-glass-strong` over `--bg-overlay` | `--border-glass` | `--shadow-modal` **(new)** | `.app-picker-card` |
| Active | any + accent edge | `--border-active` | `--shadow-active` | Selected `.choice` |

```css
/* (live since v1.2 step 1; values taken from the existing app bar / picker / snackbar) */
--shadow-float: 0 8px 24px rgba(4, 9, 20, 0.45);
--shadow-modal: 0 24px 64px rgba(0, 0, 0, 0.75), 0 0 32px rgba(19, 158, 242, 0.15);
--shadow-toast: 0 16px 36px rgba(0, 0, 0, 0.65), 0 0 20px rgba(19, 158, 242, 0.2);
```

### 19.5 Z-index scale (new)

Replace one-off `z-index` numbers with a named ladder:

| Token | Value | Layer |
|---|---:|---|
| `--z-base` | 0 | Normal flow |
| `--z-raised` | 10 | Sticky card headers, dropzone overlay |
| `--z-appbar` | 100 | Sticky `.app-bar` |
| `--z-overlay` | 900 | `.app-picker` scrim |
| `--z-modal` | 1000 | `.app-picker-card`, dialogs |
| `--z-toast` | 1100 | `.snackbar`, which sits above modals so an error raised inside a modal stays visible |

### 19.6 Spacing tokens (new, maps §6)

```css
--space-1: 4px;   --space-2: 8px;   --space-3: 12px;  --space-4: 16px;
--space-5: 20px;  --space-6: 24px;  --space-8: 32px;  --space-10: 40px;
--space-12: 48px; /* section separation on desktop only */
```

| Context | Token |
|---|---|
| Icon ↔ label gap | `--space-2` |
| Inside chips / pills | `--space-1` vertical, `--space-3` horizontal |
| Card padding (mobile / desktop) | `--space-4` / `--space-6` |
| Between cards in a column | `--space-4` (desktop `--space-5`) |
| Between page sections | `--space-8` (desktop `--space-10`) |
| Page gutter | see §21.1 |

### 19.7 Typography tokens (new, maps §5)

Fluid sizes let one stylesheet serve every width from phone to desktop without overrides at each breakpoint.

```css
--font-display:  700 clamp(1.75rem, 1.4rem + 1.2vw, 2.125rem)/1.18 var(--font-sans);
--font-h-l:      700 1.5rem/1.25   var(--font-sans);
--font-h-m:      680 1.25rem/1.3   var(--font-sans);
--font-h-s:      600 1.0625rem/1.35 var(--font-sans);
--font-body:     450 0.9375rem/1.5 var(--font-sans);
--font-label:    560 0.8125rem/1.4 var(--font-sans);
--font-caption:  500 0.75rem/1.35  var(--font-sans);
--font-reading:  680 clamp(1.625rem, 1.3rem + 1vw, 2.125rem)/1.15 var(--font-sans);
--font-mono-sm:  450 0.8125rem/1.55 var(--font-mono);

--tracking-tight: -0.015em; /* display, reading values */
--tracking-caps:   0.06em;  /* uppercase tags only */
```

- Apply `font-variant-numeric: tabular-nums` to `.instrument-value`, `.telemetry-item-value`, `.file-size`, progress percentages and timestamps.
- Package names (`com.example.app`) and serials use `--font-mono-sm` and `overflow-wrap: anywhere`, so a long name wraps instead of widening the layout.

---

## 20. Theme variants

The product ships **one** visual theme, *Insight AA Glass Dark*, in up to five variants. A variant changes materials and contrast, never layout or information.

| Variant | Trigger | What changes |
|---|---|---|
| **Glass** (default) | none | Full §4 materials |
| **Matte / Reduced effects** | automatic only, via `prefers-reduced-transparency: reduce` (the manual toggle was removed) | No blur, no sheens or glows, minimal shadows. Borders, colors, spacing and focus rings stay the same. |
| **Reduced motion** | `prefers-reduced-motion: reduce` | Transitions become instant and pulses static. The indeterminate bar becomes a static bar with a text label. Every state change stays visible. |
| **High contrast** **(new)** | `prefers-contrast: more` or `forced-colors: active` | See §20.1 |

### 20.1 High-contrast overrides (new)

```css
@media (prefers-contrast: more) {
  :root {
    --text-secondary: #D3E0EC;
    --text-muted: #AFC2D6;
    --border-subtle: rgba(198, 228, 250, 0.38);
    --border-glass: rgba(198, 228, 250, 0.55);
    --surface-glass: #0C1B2E;
    --surface-glass-strong: #11243B;
    --surface-sheen: none;
    --surface-sheen-hero: none;
  }
}
@media (forced-colors: active) {
  .status-dot, .marker { forced-color-adjust: none; }  /* keep semantic dots */
  .btn-filled { border: 1px solid ButtonText; }
  :focus-visible { outline: 2px solid Highlight; }
}
@media (prefers-reduced-transparency: reduce) {
  :root { /* reuse the reduced-effects block values */ }
}
```

### 20.2 Light theme policy

There is no light theme. If one is ever needed, design it as a separate palette instead of inverting the dark tokens. A starting point: warm-neutral paper surfaces, `#0864BD` as primary for contrast, and status colors about 25% darker. Until then, set `<meta name="color-scheme" content="dark">` and `color-scheme: dark` on `:root` so native controls such as scrollbars and file pickers match.

---

## 21. Web cockpit layout blueprints

### 21.1 Breakpoints and gutters (supersedes §17.1 table)

| Tier | Width | Columns | Page gutter | Max content width |
|---|---|---|---|---|
| **XL — Desktop** | ≥ 1100px | 2 (`1.25fr 0.95fr`) | 32px | 1280px, centered |
| **L — Laptop / landscape tablet** | 900–1099px | 2 (`1fr 1fr`) | 24px | fluid |
| **M — Portrait tablet** | 640–899px | 1 | 20px | 720px, centered |
| **S — Phone** | < 640px | 1 | 16px + `env(safe-area-inset-*)` | fluid |

Write gutters as `max(16px, env(safe-area-inset-left))` so they never shrink below the base on devices with a notch.

### 21.2 Desktop (XL) composition

```text
┌───────────────────────────────────────────────────────────────────────────────┐
│ [icon] Insight AA Utility  v1.0.0      ● Engine ready   ● Phone linked  [Matte]│  ← app bar (E4, sticky)
├───────────────────────────────────────────────────────────────────────────────┤
│ ╭───────────────────────────────────────────────────────────────────────────╮ │
│ │ Prepare an app for Android Auto                                          │ │  ← cockpit hero (E3)
│ │ [ Target: Android Auto ] [ Profile: Parked game ] [ Engine: Apktool x ]  │ │
│ ╰───────────────────────────────────────────────────────────────────────────╯ │
│                                                                               │
│ ┌─ LEFT 1.25fr ─────────────────────────────┐ ┌─ RIGHT 0.95fr ──────────────┐ │
│ │ 1 · Package intake                         │ │ Before you start           │ │
│ │ ┌ - - - - - - - - - - - - - - - - - - - ┐  │ │ ✓ Engine ready             │ │
│ │ │   Drop .apk / .xapk or choose a file  │  │ │ ! Phone not connected      │ │
│ │ └ - - - - - - - - - - - - - - - - - - - ┘  │ │                            │ │
│ │ [ Choose from phone ]                      │ │ Progress                   │ │
│ │                                            │ │ (01)─(02)─(03)─(04)        │ │
│ │ 2 · Profile                                │ │ ▓▓▓▓▓▓▓░░░░░ 58 %          │ │
│ │ ( ● Parked game  Recommended )             │ │                            │ │
│ │ ( ○ Navigation   Advanced    )             │ │ Log            [Copy]      │ │
│ │ [ ] Add .patched   [ ] Gamepad             │ │ ┌────────────────────────┐ │ │
│ │                                            │ │ │ mono output …          │ │ │
│ │ [ Create Android Auto package ]  (primary) │ │ └────────────────────────┘ │ │
│ └────────────────────────────────────────────┘ └────────────────────────────┘ │
│ footer: version · links                                        support card  │
└───────────────────────────────────────────────────────────────────────────────┘
```

- The **right column is sticky** (`position: sticky; top: calc(appbar + 16px)`), so progress and log stay in view while the user scrolls the intake form.
- The primary CTA sits at the **bottom of the left column**, where the form ends. It never goes in the right column.
- Numbered section labels (`1 ·`, `2 ·`) make the left column read as a sequence without a separate wizard.

### 21.3 Laptop (L)

Same two columns at `1fr 1fr`. Hero instruments wrap to two rows. App-bar telemetry pills shrink to a dot and a short label (`Engine`, `Phone`), with the full text in `title` and `aria-label`.

### 21.4 Tablet portrait (M) and phone (S)

```text
┌──────────────────────────────┐
│ [icon] Insight AA   [◐]    │  ← app bar: brand + effects toggle
│ ● Engine ready ● No phone    │  ← telemetry row wraps under brand
├──────────────────────────────┤
│ ╭──────────────────────────╮ │
│ │ Prepare an app           │ │  hero: instruments become a 3-up
│ │ [AA] [Parked] [Apktool]  │ │  compact strip, values only
│ ╰──────────────────────────╯ │
│ Package intake               │
│ ┌ - - - - - - - - - - - - ┐  │
│ │  Tap to choose a file    │  │  (drag copy hidden on touch)
│ └ - - - - - - - - - - - - ┘  │
│ [ Choose from phone       ]  │
│ Profile                      │
│ ( ● Parked game          )   │
│ ( ○ Navigation           )   │
│ [ ] .patched  [ ] Gamepad    │
│ Before you start  (collapsed)│
│ Progress / Log  (appears     │
│   only once a job starts)    │
├──────────────────────────────┤
│ [ Create Android Auto pkg ]  │  ← sticky bottom action bar (E4)
└──────────────────────────────┘     + safe-area-inset-bottom
```

- **Order on small screens:** intake, then profile, then CTA, then status. Status and log stay hidden until a job exists. When one starts, the page scrolls to the stepper once (instantly under reduced motion).
- **Sticky bottom CTA**, S tier only: full width, 52px, in a glass-strong bar with `padding-bottom: env(safe-area-inset-bottom)`. Hide it while the on-screen keyboard is open (app search) so it doesn't cover inputs.
- The dropzone text depends on the input type: under `@media (hover: none)` it says "Tap to choose a file", otherwise "Drop a file or choose one".
- The app picker becomes a **bottom sheet** (top radius 28, drag handle, max height 90vh) instead of a centered dialog.

### 21.5 Android native app layout

| Region | Spec |
|---|---|
| Top app bar | 64dp, `surface_elevated`, icon 32dp + title `Heading S`; no subtitle |
| Content | `NestedScrollView`, 16dp horizontal padding, cards 12dp apart |
| Primary action | Full-width `MaterialButton`, 52dp, `cornerRadius` 16dp, at the end of content — not a FAB |
| Lists (installed apps) | `RecyclerView`, 72dp rows: 40dp app icon, label (`Body`), package (`Caption`, mono) |
| Dialogs | `MaterialAlertDialog` with `surface_elevated`, 28dp corners |

Add these to `res/values/dimens.xml` **(new)**: `space_xs 4dp`, `space_s 8dp`, `space_m 16dp`, `space_l 24dp`, `radius_input 14dp`, `radius_button 16dp`, `radius_card 22dp`, `radius_hero 28dp`, `touch_min 48dp`, `button_height 52dp`.

---

## 22. Component state matrices

Each interactive component must define every row that applies to it. "—" marks a state that doesn't apply.

### 22.1 Buttons

| State | `.btn-filled` | `.btn-secondary` | `.btn-text` |
|---|---|---|---|
| Rest | `--brand-gradient`, white label | `--bg-elevated`, `--border-glass` | label `--brand-primary` |
| Hover (pointer) | brightness 1.08, `--brand-glow` | border → `--border-active` | `--status-info-bg` fill |
| Pressed | `--brand-deep` solid, scale .98 | `--bg-raised`, scale .98 | darker tint |
| Focus-visible | `--focus-ring` (§25) | same | same |
| Disabled | `--bg-elevated` fill, `--text-muted` label, no glow, `cursor: not-allowed` | 50% opacity border | `--text-muted` |
| Loading | spinner replaces leading icon, label → verb-ing ("Creating…"), width locked, `aria-busy="true"` | same | — |

### 22.2 Dropzone

| State | Visual | Copy |
|---|---|---|
| Empty | dashed `--border-glass` | "Drop an .apk or .xapk, or choose a file" |
| Drag over (valid) | solid `--border-active`, cyan bloom, icon lifts 2px | "Release to add" |
| Drag over (invalid type) | dashed `--status-warning` | "Only .apk and .xapk files are supported" |
| File selected | collapses to `.file-row` (icon, name, size, remove ×) | — |
| Uploading | `.file-row` with slim determinate bar | "Uploading 42 %" |
| Error | `--status-error-bg` row + icon | the specific reason + "Choose another file" |

### 22.3 Pipeline stepper markers

| State | Marker | Connector | Label |
|---|---|---|---|
| Pending | hollow ring `--border-subtle`, number `--text-muted` | `--divider` | muted |
| Active | ring `--border-active`, inner fill `--status-info-bg`; pulses once for 1.2s, then stays static | half-filled gradient | `--text-primary`, `aria-current="step"` |
| Done | solid `--status-success`, ✓ glyph | solid `--status-success` at 60% | secondary |
| Failed | solid `--status-error`, ! glyph | stops | error text + reason below stepper |
| Skipped | dashed ring | dashed | "Skipped" caption |

### 22.4 Telemetry pills

| Data state (§11) | Dot | Label pattern |
|---|---|---|
| Live / healthy | `--status-success`, steady | "Engine ready" |
| Checking | `--status-info`, single fade | "Checking engine…" |
| Attention | `--status-warning` | "Java not found" |
| Fault | `--status-error` | "Engine error" + tap for details |
| Unavailable | `--status-offline`, hollow | "No phone connected" |
| Stale / last known **(new)** | offline color dot + clock glyph | "Phone · last seen 2 min ago" |

---

## 23. Content and microcopy patterns

The README talks to the reader as "you" and stays plain and concrete. The UI should do the same.

| Pattern | Do | Don't |
|---|---|---|
| Primary action | "Create Android Auto package" | "Go", "Process", "Magic patch" |
| Progress | "Building APK — step 3 of 4" | "Hacking the matrix…" |
| Error | "Apktool couldn't decode this file. It may be encrypted. Try another APK." | "Something went wrong" |
| Prerequisite | "Uninstall the original app first. The new copy is signed differently." | "Warning! Signature mismatch!!" |
| Empty | "No phone connected. Plug in with USB debugging on to install directly." | blank panel |
| Success | "Ready. Saved as `app.patched.apk` (24.1 MB)." | "Success! 🎉" |

Rules:
- Say what happened first, then what to do. Two sentences at most in a toast, three in a card.
- Use sentence case. Put a non-breaking space between a number and its unit (`24.1 MB`, `58 %`).
- Don't claim compatibility the tool hasn't checked ("Will work in your car").
- Technical identifiers (package, serial, file names) go in mono, everything else in sans.

---

## 24. Empty, loading, and error state catalogue

| Surface | Empty | Loading | Error | Offline / unavailable |
|---|---|---|---|---|
| Intake card | Dropzone rest state | Upload bar in file row | Error file row (§22.2) | — |
| App picker | "No user apps found on this phone." | 6 matte skeleton rows, no shimmer under reduced motion | "Couldn't list apps: `<adb reason>`" + Retry | "Connect a phone to choose an installed app" + help link; button disabled with reason |
| Status / stepper | Hidden until a job starts | Stepper active | Failed marker + log auto-expands to the first error line | — |
| Log console | "Output appears here once a job starts." (muted) | Streaming. Auto-scroll pauses if the user scrolls up, and a "Jump to latest" chip appears. | Error lines `--status-error`, prefixed `✕` | — |
| Results | — | — | "Install failed: `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Uninstall the original app and try again." | "Install to phone" disabled, "Download APK" stays enabled |

Skeletons are `--bg-elevated` blocks at `--radius-sm`. When motion is allowed, their opacity breathes between 0.55 and 0.8 over 1.6s. Never sweep a moving gradient shimmer across glass.

---

## 25. Focus, keyboard, and pointer specification

- **Focus ring token (new):** `--focus-ring: 0 0 0 2px var(--bg-base), 0 0 0 4px var(--brand-cyan);`. The inner ring in the base color keeps it visible on glass and on cards that already have a cyan active edge.
- Show focus with `:focus-visible` only. Never remove an outline without putting this ring in its place.
- Tab order follows the visual order in §21: app bar, hero, intake, profile, CTA, status, log, footer. On the S tier the sticky CTA still comes right after profile in DOM order.
- Keyboard:
  - `Enter`/`Space` on the dropzone opens the file picker.
  - `Esc` closes the app picker and returns focus to "Choose from phone".
  - Arrow keys move between the profile radios.
  - `/` focuses app search while the picker is open.
- Pointer: put hover effects inside `@media (hover: hover) and (pointer: fine)` only, so touch devices don't get stuck hover states.
- Touch: interactive targets are at least 48×48px. An icon button that looks 36px wide gets the rest of its hit area from padding or `::after`.

---

## 26. Data visualization (progress and telemetry)

The tool has no charts today. These rules apply to any added later, such as build-time history or APK size before and after.

- One series is a 2px `--brand-primary` line. A comparison series is a dashed `--text-secondary` line. Three series at most.
- Grid lines `--divider`; axis labels `--font-caption` in `--text-muted`; values tabular.
- Size comparisons use horizontal bars with the absolute value at the end of each bar, not a pie.
- Show a progress percentage only when the server reports a real fraction. Otherwise show an indeterminate bar and the step label (see §8 "Progress").

---

## 27. Implementation checklist for v1.2

Each step can ship on its own, in `public/styles.css`, `public/index.html` and `android/app/src/main/res/`.

1. [ ] Add the shadow (§19.4), z-index (§19.5), spacing (§19.6), type (§19.7) and focus (§25) tokens to `:root`, and replace the literal values they duplicate.
2. [ ] Add `--status-offline-bg` and use it for the "No phone connected" pill.
3. [ ] Add `color-scheme: dark` and the high-contrast and reduced-transparency media blocks from §20.1.
4. [ ] Redo the media queries for the 1100 / 900 / 640 tiers in §21.1, with gutters that respect safe areas.
5. [ ] Make the right status column sticky on XL/L; add the sticky bottom CTA bar on S.
6. [ ] Turn the app picker into a bottom sheet below 640px.
7. [ ] Add the dropzone's invalid-type state and touch text (§22.2).
8. [ ] Add the stepper's failed and skipped markers and the single pulse on the active step (§22.3).
9. [ ] Add the log's "Jump to latest" behavior and error-line styling (§24).
10. [ ] Create `res/values/dimens.xml` with the §21.5 values and use them from the layouts.
11. [x] Re-check contrast for `--text-muted` on `--surface-glass` layered over the app gradient. **Result (2026-11-23):** passes, so the token stays `#8198B1`.
    - Worst case on glass is 4.54:1, under the top cyan glow. Inside hero tiles it's 4.78:1, and on the app bar 4.86:1.
    - Muted text would drop to 3.02:1 directly on the hero's sheen highlight. No muted text sits there today, so **keep muted text out of the hero's top-left area**, or put it on a tile.
    - A page-wide check of all 49 visible text elements found the lowest at 4.83:1 (the 10px "Recommended" tag).
