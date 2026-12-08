# DESIGN.md — visual direction

_Principles are set. Specifics get decided while building and recorded in `DECISIONS.md`._

## Feel
A private notebook, not a social feed. Calm, editorial, tactile. It should look like someone designed it on purpose: considered type, real imagery, restrained colour, careful spacing. Think printed film programme or a well-made book cover, not a dashboard.

## Anti-goals ("AI slop" checklist)
Reject a screen if it has any of these:
- Stock Material 3 look: default purple/tonal palette, default shapes, unstyled FABs/cards.
- Generic gradients (purple→blue), glassmorphism everywhere, random glow/blur.
- Emoji as icons, mixed icon styles, clip-art illustrations.
- Generic placeholder imagery for default covers (grey boxes, stock icons, random gradients). Default covers are designed: curated palettes, texture and title typography (see Key screens).
- Everything in rounded cards with identical shadows.
- Centred-everything layouts, uniform 16dp spacing with no rhythm.
- Filler copy ("Unleash your creativity!"), exclamation marks, hype.

## Principles
1. **Image-led.** Covers carry the visual identity. The UI frames them; it doesn't compete.
2. **Typography does the work.** A strong pairing: a characterful serif (or display face) for titles/quotes, a clean sans for UI and body. Generous line height for reading. Bundled fonts only (no downloadable fonts, no network).
3. **Restrained palette.** Mostly neutrals; colour comes from images and a single accent. Dark theme is first-class, not an inverted afterthought.
4. **Rhythm over uniformity.** A spacing scale (e.g. 4/8/12/16/24/32/48) used deliberately; varied tile sizes on the storyboard are allowed if they read as intentional.
5. **Quiet motion.** Shared-element transition from tile to entry view; subtle, short, purposeful. Respect "remove animations" accessibility settings.
6. **Minimal chrome.** Few borders and dividers. Bottom bar (Home · Search · (+) · Archive · Profile) is light; the (+) is the one strong element.
7. **Accessible.** Contrast meets WCAG AA for text, touch targets ≥ 48dp, TalkBack labels, dynamic type up to 200% without broken layouts.

## Key screens (direction only)
- **Home** (decided layout, sorted by "experienced on", newest first), top to bottom:
  1. Header: the wide logo centred (see Logo), profile avatar on the right (opens Profile).
  2. **Recent:** horizontal row of large cards, about 35–40% of screen height, the last 10 entries, ending in a "See all" card that opens the full list.
  3. **Pinned:** small horizontal row; the section is absent (not empty) when nothing is pinned.
  4. **All entries:** horizontally scrollable strip of tiny cover thumbnails; tap opens the entry.
  5. **Keep writing:** small pop-up anchored near the bottom, above the bar, shown only when a draft exists; tap resumes the most recent draft.
  Card title/date treatment is decided while building (provisional, logged in `DECISIONS.md`).
- **Archive:** sections Pinned, Folders, On this day (entries experienced on today's month/day in past months and years).
- **Profile:** profile header plus Settings (Settings has no tab of its own).
- **Default cover:** generated at draw time, never a stock placeholder: one of a small set of curated palettes (chosen deterministically per entry, stored in `defaultCoverKey`), a soft multi-stop gradient with a fine grain texture, and the entry title set in the display serif. Works in light and dark.
- **Editor:** blank-page feel; formatting controls appear only when needed. Date chip for "experienced on". Autosaves a draft as you type; leaving without saving keeps the draft.
- **Save → image choice:** a bottom sheet: device photo, in-app image, search online (only if enabled in Settings), or skip (default cover).
- **Entry view:** tall header with the image centred at its original aspect ratio, surrounded by a gradient/quote/visual; text below in a readable column.
- **Long press:** a sheet or menu with Pin, Add to folder, Delete.
- **Search:** search field first, filter chips below, results as compact rows or small tiles.

## Logo
The owner's hand-drawn "communis" (white C, i and S; purple o; orange, green m's; red u; blue n) inside a clean white ring on black. Source: `design/logo/sketch.png` (the owner's drawing, kept unchanged). Everything is generated from it by `design/logo/make_logo.py` (Pillow + numpy on the dev machine; not an app dependency; ≈ 3 min):
1. **Ring out:** the sketch's own wobbly ring is removed; the letters stay.
2. **Letters thick and clean:** each stroke keeps its exact path from the sketch and its pen hue, brightened (brightest channel 236), and is redrawn ≈ 17 px wide on the 971 px sketch (the pen was ≈ 4–5 px) with round ends, at 4× and downsampled, so edges are smooth, not pixelated.
3. **Round logo** (launcher icon): letters in their two-line layout inside a white oval, 7% wider than tall and tilted 130° like the sketch's ring, on a #111111 disc.
4. **Wide logo** (in the app): the same strokes with "com" and "munis" on one line, inside a white pill.

Use:
- **Launcher icon:** adaptive icon, #111111 background, round logo as the foreground (disc = 72/108 of the layer, ring inside the 66 dp safe zone), a monochrome layer for themed icons. Also the splash screen icon.
- **In the app:** the wide logo replaces any text wordmark. Home header: centred, up to 96 dp tall, filling the width between the side controls.
- **Contrast in both themes, naturally:** the logo must always stand apart from the background without glowing or neon. Light theme: the pill is the logo black on paper. Dark theme: the pill is a lifted warm grey (#262421), a step above Night, so it separates softly (`drawable-night-nodpi`).
- Don't hand-edit the generated images; change the script and rerun it.

## Design tokens (to be defined in Phase 0)
`core/designsystem` holds: colour roles (light/dark), type scale, spacing scale, shapes, elevation, motion durations. Composables use tokens only.

## Open questions
- Typefaces (licence must allow bundling; OFL fonts preferred).
- Accent colour and overall palette; dynamic colour (Material You) on or off? (On risks the generic look.)
- Card content on Home: image only, or image + title/date (overlay or below)?
- Entry view surround: auto-extracted gradient, user-chosen colour, quote, texture, or a mix? Where do quotes come from (user's own highlights from the entry)?
- Default covers: exact palettes and texture (style decided: palette-based textured gradient + title type).
- In-app image library: source and licence.
- Formatting controls: visible toolbar vs selection menu vs keyboard-attached bar (set is provisional: bold, italic, quote, list).
- Icon set (Material Symbols customised vs a different family).
- Profile avatar: what it shows before profile contents are decided (initial/monogram vs a plain mark).
- Light, dark, or both at launch; default theme.
