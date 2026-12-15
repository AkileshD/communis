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
  1. Header: the wide logo on the left (see Logo), light/dark switch on the right (sun in dark, moon in light; DECISIONS #103). Profile is reached from the bottom bar.
  2. **Recent:** horizontal row of large cards, about ~~50%~~ 55% of screen height (#181), the last 5 entries, ending in a "See all" card that opens the full list (#118). A centred carousel (#178): each cover snaps to the middle, one per swipe, 16 dp apart, and the neighbours peek in at 90% scale, shrinking towards the centre card so at least 8 dp of the next one shows (#181).
  2a. **Open a memory (#182):** under the carousel, a full-width row in the content margins: Raised, 1 dp Chip stroke, `shapes.large` corners, 56 dp tall; the Shuffle icon (Muted), "Open a memory" in Inter Tight 500 Ink, a quiet Arrow (Faint) at the end. Tap opens a random entry at least 30 days old in the entry view. Absent when there is none. TalkBack: "Open a memory, button".
  3. **Pinned:** horizontal row of the larger chips (as in Archive); the section is absent (not empty) when nothing is pinned.
  4. ~~All entries~~ removed from Home (#118); every entry is in See all.
  5. **Keep writing:** small pop-up anchored near the bottom, above the bar, shown only when a draft exists; tap resumes the most recent draft.
  Card treatment: see Visual system → Cards.
- **Archive:** sections Pinned, Folders, On this day (entries experienced on today's month/day in past months and years). On this day appears only when something matches; pinned chips and folder rows are a size up from Home's (DECISIONS #104). **Folders → Comfort pile (#171):** always the first row, with the Comfort icon instead of the Folder icon; its folder screen has no Rename or Delete. The same holds in the Add to folder sheet and the Search folder sheet.
  **Looking back (Round 3, #156–160):** after On this day, a **Looking back** section of rows in the folder-row style (icon, name, arrow): Year in covers, Shuffle a memory, Then and now; then **Letters** with a "Write a letter" link and one quiet line ("1 letter waiting. It opens on 12 Dec 2027."). A letter whose date has come sits at the very top under "A letter from you", as a thumbnail row ("Written 12 Dec 2026").
  - **Year in covers:** Back; the year in the display style with ‹ and › (48 dp) beside it; month headings as section labels with the count; covers at the card ratio, 6 dp corners, at least 72 dp wide, the day number under each in Meta.
  - **Shuffle a memory:** the cover as on a Recent card, title, "2 years ago · 12 Mar 2024", the first lines in the reading style, then **Another** (outlined) under it. A 120 ms crossfade between memories; none with animations off.
  - **Then and now:** per pair a section label (the title, or the folder's name), two columns headed Then and Now with cover, title (folder pairs), date and the first lines; stacked from 130% font.
  - **Letter in the editor:** a second chip after the date chip: "Opens 12 Dec 2027" (Calendar icon); the title hint is "A letter to later".
- **Entry view → More → Save as PDF (#161):** a dialog: "This file isn't encrypted. Anyone who can open it can read it." · Cancel · Choose where to save; then "Saving…", "Saved." or one line if it failed.
- **Profile:** profile header plus Settings (Settings has no tab of its own). Settings holds the **Voice notes** switch: "Shows the mic in the editor. Turning it off removes the microphone permission."
- **Default cover:** generated at draw time, never a stock placeholder: one of a small set of curated palettes (chosen deterministically per entry, stored in `defaultCoverKey`), a soft multi-stop gradient with a fine grain texture (softer on small covers, #119), and the entry title set in the display serif. Works in light and dark.
- **Editor:** blank-page feel; formatting controls appear only when needed. Date chip for "experienced on". Autosaves a draft as you type; leaving without saving keeps the draft. A **Mic** icon sits at the end of the formatting row (hidden when Settings → Voice notes is off); tap → the permission (first time only) → the recording sheet; on Done the voice note is placed at the cursor on its own line and shows as a voice block in the text. Long-press a voice block to delete it (asks first). An **Image** icon sits before the Mic (#136–143): tap → the **add sheet** (title "Add an image", a quiet "3 of 12" count): From your photos (Photo Picker, multi-select up to what's left) · Camera (hidden when no camera app) · Paste image (only when the clipboard holds one) · Draw on a blank page. At 12 the options are disabled and the count reads "12 of 12". Images land at the cursor, each on its own line, and show in the editor as they will read. **Tap an image** → it gets a 2 dp Marigold outline and, under it, a **chip row** in the Search chip style (hairline stroke; active = Marigold stroke and text): Auto · Full · Pair · Wrap ◀ · Wrap ▶ · Inset · Scrapbook (Auto shows what it chose, e.g. "Auto · Wrap"), then a row of quiet text actions: Caption · Draw on it (Edit drawing / Remove drawing for a drawing) · Move up · Move down · Remove (asks first). The chosen layout previews at once. Captions are typed in a small dialog (≤ 140 characters, counter).
- **Details row in the editor (Round 4, #172):** one line under the date chip (and the letter chip): Details icon · "Details" · the summary in Faint ("2 stamps · Again · 1:12:40"; nothing after "Details" when nothing is set), a 48 dp target. Collapsed every time the editor opens; tap expands it in place, under it, in this order, each with a section label:
  1. **Stamps:** the 8 fixed stamps as a wrap (tap toggles; selected = Marigold stroke and text, the Search chip's active treatment); a 6th is refused with one calm line, "Up to 5 stamps". The user's own words already chosen follow as stamps (tap removes). Then a "Your own word…" field (24 characters, Add on the keyboard's Done) and earlier words as suggestion chips.
  2. **First time / again:** a three-part segmented choice, Not set · First time · Again, in the chip style (hairline stroke, active = Marigold).
  3. **Unfinished:** a switch with the label.
  4. **Favourite moment:** a time field ("1:12:40") with the parser's error inline under it in the error colour, then a note field (80 characters).
  5. **Linked entry:** the linked entry as a 40×56 cover + title + "Thread · 3 entries" in Meta, with an **Unlink** text button; or a "Link to an entry" link (Link icon) when there is none.
  6. **In Comfort pile:** a switch with the Comfort icon.
  Switches are the theme's switch restyled: Marigold track when on, Chip stroke when off, no tonal colour.
- **Link sheet (#167):** a bottom sheet on Raised: title "Link to an entry", a search field in the Search style ("Search titles"), then rows like Search results (40×56 cover, title, date). With an empty field the 10 most recent entries show under a "Recent" section label. Empty: "No other entries yet". Tap links and closes.
- **Save → image choice:** a bottom sheet: Keep this image (when one is already set) · Draw on it (when one is set, #143) · From your photos · Take a photo (#141; hidden when no camera app) · Paste image (only when the clipboard holds an image) · Find on the web (opens the user's own browser; one line says so) · Designed cover. ~~in-app image~~ dropped for now (open #10 stays open); ~~search online~~ parked (DECISIONS.md #109). A cover that arrived before saving (shared in, pasted, found on the web) shows as a 40×56 thumbnail beside the date chip.
- **Entry view → Details (Round 4, #166–170):** a meta block under the meta line, before the hairline, only when something is set: the stamps row (wraps), then one Meta line in Muted joining First time / Again · Unfinished · Favourite moment 1:12:40 · ‹note›. **Thread (#167):** after the body, a section label "Thread · 4 entries", then a horizontal row of 30×42 covers (6 dp corners) with the day and month under each in Meta; the current entry is marked with the 12×2 dp Marigold tick under its date and isn't tappable; the others open on tap.
- **Entry view:** voice notes show inline as voice blocks where they were inserted; Mark while playing adds a marker. Tall header: a flat field in the entry's own colour, the image centred at its original aspect ratio, the user's highlight under it; text below in a readable column. See Visual system → Entry view.
- **Inline images in the entry view (#135–137, #145):** six layouts, all in the reading column's rhythm. **Full**: breaks out to the screen edges, no corners. **Pair / strip**: 2–3 pictures side by side at one height (widths follow their shapes), `thumbGap` apart, 6 dp corners. **Wrap ◀ / ▶**: a portrait picture at 45% of the column, the following paragraph flows beside it (`TextMeasurer` split after the last line above the picture's bottom), the rest runs full width; under 16 characters a line it falls back to the picture above the text. **Inset**: 62% wide with the caption beside it as a margin note (under it from 130% font). **Scrapbook**: a print on Raised with a hairline and a small paper edge, turned −2.5° to +2.5° (fixed per image), soft shadow. **Captions**: Meta in Faint, roman (no italics, #80), after a 12×2 dp Marigold tick (the tab tick). Tap any picture → the **viewer**: Night, the image fit to the screen, pinch-zoom and pan, double-tap to reset, the caption below, Close at the top. Layouts must hold at 200% font.
- **Drawing screen (#142, #143):** full screen on Night. Top: Close (asks before discarding) · Undo · Redo · Done (Marigold). The page centred: 3:4 Paper (Night in dark) or the base image at its ratio, 6 dp corners, hairline. Bottom tool row in 48 dp targets: Brush (three widths as dots), Eraser, then colour swatches on a second row (Ink, Paper, Marigold and the cover palettes' Rust, Sea, Moss, Plum, #151): 28 dp circles, the active one ringed in Ink. Leaving the app commits the drawing as it is.
- **Quote card (#144):** entry view More → Quote card (only with a highlight). Full screen, three variants swiped sideways with a small dot indicator: (1) **Cover**: the cover full-bleed under a Night scrim strong enough for ≥ 4.5:1, the highlight in Literata 500 28/38 (scales down for long quotes), title and date small in Inter Tight; (2) **Colour field**: the entry's field colour with a small cover above the quote; (3) **Paper**: Paper with Ink text and a Marigold rule. No share or save buttons. Back closes it. With animations off, pages switch without sliding.
- **Long press:** a sheet or menu with Pin, Add to folder, Delete.
- **Moments** (DECISIONS.md #121): Home is unchanged by the rounds (the owner later changed it directly: #178, #181, #182). Round 3's looking-back features live in **Archive**. Round 4's per-entry marks are **one collapsed Details row** in the editor. Comfort pile is a special folder.
- **Search → Round 4 (#170):** a result's meta line gains "Unfinished" (date · pin mark · Unfinished). Nothing else changes.
- **Search** (DECISIONS.md #107): the search field at the top (Search icon, clear button), focused when the tab is opened from the bar. Below it a chip row: **Date** (styled M3 date range picker; the chip then shows the range), **Folder** (sheet: "Any" + folders, single choice), **Pinned**, **Has photo** (toggles). Active chips use the accent treatment (Marigold stroke and text); a **Clear** chip appears when any filter is on. Results: the count above the list, then compact rows: a 40×56 thumbnail (designed covers render small, as on Home), the title (or the body fallback), a meta line (date · pin mark), and a one-line excerpt with matched terms in the stronger weight. Tap opens the entry; back returns with query, filters and scroll kept. States: idle = one quiet hint line; no results = "Nothing matches" (+ "Clear filters" when filters are on); loading shows nothing for the first 300 ms (no spinner flash). Active filter chips come first, then Clear, then the rest; at font sizes of 130% and up the chip row wraps instead of scrolling (#117); reopening Search from the bar starts fresh (#116).

## Logo
The owner's hand-drawn "communis" (white C, i and S; purple o; orange, green m's; red u; blue n) inside a clean white ring on black. Source: `design/logo/sketch.png` (the owner's drawing, kept unchanged). Everything is generated from it by `design/logo/make_logo.py` (Pillow + numpy on the dev machine; not an app dependency; ≈ 3 min):
1. **Ring out:** the sketch's own wobbly ring is removed; the letters stay.
2. **Letters thick and clean:** each stroke keeps its exact path from the sketch and its pen hue, brightened (brightest channel 236), and is redrawn ≈ 17 px wide on the 971 px sketch (the pen was ≈ 4–5 px) with round ends, at 4× and downsampled, so edges are smooth, not pixelated.
3. **Round logo** (launcher icon): letters in their two-line layout inside a white oval, 7% wider than tall and tilted 130° like the sketch's ring, on a #111111 disc.
4. **Wide logo** (in the app): the same strokes with "com" and "munis" on one line, inside a white pill.

Use:
- **Launcher icon:** adaptive icon, #111111 background, round logo as the foreground (disc = 72/108 of the layer, ring inside the 66 dp safe zone), a monochrome layer for themed icons. Also the splash screen icon.
- **In the app:** the wide logo replaces any text wordmark. Home header: left-aligned at 20 dp from the edge, up to 96 dp tall (never taller than the header allows), the light/dark switch on the right; it never overlaps the switch's 48 dp target.
- **Contrast in both themes, naturally:** the logo must always stand apart from the background without glowing or neon. Light theme: the pill is the logo black on paper. Dark theme: the pill is a lifted warm grey (#262421), a step above Night, so it separates softly (`drawable-night-nodpi`).
- Don't hand-edit the generated images; change the script and rerun it.

## Visual system ("Projector" Home with a gentler entry view; `DECISIONS.md` #79–86)
Dark is the reference theme; light follows the same roles (provisional). Dynamic colour stays off.

**Palette (dark):** Night `#0B0D10` (background) · Raised `#15181E` (chips, sheets, header switch) · Hairline `#1C2027` (rules, bar edge) · Chip stroke `#232831` · Ink `#F2F4F7` (titles, 17.7:1) · Reading `#DADDE2` (entry body, 14.3:1) · Muted `#A3ABB7` (section labels, 8.4:1) · Faint `#7F8794` (meta; the lowest colour allowed for text, 5.4:1) · Marigold `#F4C34F` (the only accent, 11.8:1) · On-accent `#0B0D10`.
**Palette (light, provisional):** Paper `#F6F5F2` · Raised `#FFFFFF` · Hairline `#E4E2DC` · Chip stroke `#D9D6CF` · Ink `#0B0D10` · Reading `#1F242B` · Muted `#4A515C` · Faint `#5E6672` · accent as text `#7A5800`; the (+) button and the tab tick stay Marigold `#F4C34F` with `#0B0D10`. Keep writing uses Ink as its surface in both themes.
Marigold is used for: the (+), the active tab tick, "See all", dates on the entry view, a pinned Pin. Everything else is greyscale so covers carry the colour. Hairlines replace shadows. Every text/background pair is checked ≥ 4.5:1 by a unit test.

**Type:** Inter Tight (400/500/600/700) for all UI; Literata (400/500) for the entry title, body and highlight. Both SIL OFL 1.1, bundled in `res/font`; no downloadable fonts. **Roman only**: no italic styles anywhere in the UI (italic only where the user wrote `_italic_`).
| Role | Face | Size/line | Colour |
|---|---|---|---|
| Section label | Inter Tight 600, caps, +12% tracking | 11/16 | Muted |
| Card title | Inter Tight 600 | 15/20 | Ink |
| Meta | Inter Tight 500 | 12–13 | Faint |
| Entry date | Inter Tight 600, caps | 11/16 | Marigold |
| Entry title | Literata 500, −1% | 32/38 | Ink |
| Body | Literata 400 | 17/29 | Reading |
| Highlight | Literata 400, centred | 18/28 | Ink |
Layouts must hold at 200% font scale.

**Icons:** one custom set (`core/designsystem/icon`), 24 viewport, 20 live area, 1.5 stroke, square caps, miter joins, no fills (except the "more" dots). Drawn at 22 dp in 48 dp targets, labels from `strings.xml`. Set: Home, Search, Archive, Profile, Plus (2.25 stroke in the (+)), Back, Pin, More, Pencil, Calendar, plus Close and Arrow in the same style; Check, Folder, Trash, Sun, Moon (#102, #103); Mic, Play, Pause, Marker (Round 1); Image, Camera, Brush, Eraser, Undo, Redo, Quote (Round 2); Grid, Shuffle, ThenNow, Letter, Page (Round 3); Details, Stamp, Link, Moment, Comfort, Again (Round 4). No Material icons.

**Bottom bar:** Night, 1 dp Hairline on top, no labels. Inactive Faint; active Ink with a 12×2 dp Marigold tick 5 dp below the icon (no pill, no ripple blob). The (+) is a 56×40 dp Marigold rounded rectangle (12 dp corners) with an On-accent plus.

**Cards (Home):** image only, 12 dp corners (#115), a 1 dp white hairline inside at 6% (#119) so dark covers still have an edge, no shadows on Home. Title and meta ("Tue 8 Dec · 412 words") sit below the cover, never on it; default covers keep their serif title on the cover. Recent covers 214×272 dp, scaled so the card is ≈ ~~50%~~ 55% of the screen height (#181), ~~24 dp~~ 16 dp apart (#178) (also before See all); the next card peeks in, at least 8 dp (#118, #181). Pinned: Archive's larger chips on Home too: 72 dp Raised chips (8 dp corners, Chip stroke), 46×60 cover (6 dp corners), card-title text, up to 260 dp wide. Every thumbnail of 56 dp or less (Search, On this day, the editor preview) uses 6 dp corners; the See all and folder grids use the cards' 12 dp. Keep writing: 52 dp, 10 dp corners, Ink surface, Night text, pencil + "Keep writing" + "· draft title", relative time right, 16 dp above the bar.

**Entry view:** hero 390 dp with a highlight, ≈ 280 dp without (#178). Scrolling down, the image shrinks to 70%, fades out and drifts at half the scroll speed until the hero has gone, so the text takes over. The hero is a **flat field** in the entry's own colour (no blur, no gradient): the cover accent computed on import (default covers: the palette's darkest stop), darkened in lightness (hue kept) until Ink on it is ≥ 7:1. Back, Pin and More sit on it as 44 dp circles (Night at 35%), 16 dp from the edges. Status bar icons are light while the field is under the status bar and the theme's own once the page is (#180). The image is centred at its original ratio (max width screen − 72 dp, max height ≈ 184 dp, 12 dp corners, 1 dp white hairline at 10%, soft shadow); default covers are drawn at the card ratio. Under it, the highlight: the body's first `>` quote, Literata 18/28 centred, with a caps "YOUR HIGHLIGHT" label in a lighter tint of the field (≥ 4.5:1). No quote → no highlight and the short hero. Below on Night with 24 dp sides: Marigold caps date, Literata title (not repeated under a default cover, #76), meta "1,086 words · edited 11:02 pm" in Faint, a 1 dp Hairline, then the body. Body quotes: roman, Ink, 22 dp indent, no bar.

**Voice block** (editor and entry view, one component; #122–126): a calm block on Raised with a 1 dp Chip stroke, `shapes.large` (10 dp) corners, 12 dp inside. Row: a 40 dp round play/pause button (Ink circle, Night icon) in a 48 dp target · the waveform (2 dp bars, 2 dp gaps, Faint; the played part in the accent: Marigold in dark, accent-as-text in light) with Ink marker ticks above it · elapsed / total in Meta with tabular figures. Under it, markers as quiet rows ("0:42 · the twist": time in Muted, label in Reading, Inter Tight 13), each a 48 dp target: tap seeks, long-press renames or deletes. A Mark button (Marker icon + "Mark", Meta) appears while playing. Drag or tap the waveform to seek. TalkBack reads "Voice note, 2 minutes 14 seconds, 3 markers"; the waveform is a slider; markers are focusable rows.
**Recording sheet:** a bottom sheet on Raised (16 dp top corners). A large timer in the display serif (Literata 500, 48/56, tabular), a quiet "of 5:00" in Faint; the live waveform scrolling in Marigold, Ink ticks where marks were dropped; a gentle "30 seconds left" line at 4:30; then **Mark** (outlined, Chip stroke), **Done** (Marigold, On-accent text) and **Cancel** (text; asks before discarding). The screen stays on while recording. Denied permission: one line ("Voice notes need the microphone.") and an "Open settings" text button, nothing else.
**Icons (Round 1):** Mic, Play, Pause, Marker, drawn in the same 1.5 stroke style (Play/Pause are outlines, no fills).

**Stamp (#166, #176):** a small outlined label: 1 dp Chip stroke, `shapes.small` corners, 8 dp sides, at least 32 dp tall (48 dp target where it can be tapped). The word in Inter Tight 500 at 11 sp, capitals with +8% tracking (Inter Tight has no small-caps glyphs, so this stands in for small caps), in Muted. Fixed stamps put the 14 dp Stamp icon before the word; the user's own words have none. No colour coding, no tilt. Selected in the editor: Marigold stroke and text (accent-as-text in light). TalkBack: "Stamp: Cried, selected".
**Details row:** a 48 dp line, Details icon (22 dp, Muted), "Details" in card-title Inter Tight 600 15 sp Ink, the summary in Meta Faint after a space, ellipsised to one line; expanded content sits 8 dp under it, sections 16 dp apart with section labels. TalkBack reads "Details, 2 stamps, Again, 1:12:40, collapsed".
**Thread strip:** see Entry view → Details. Covers 30×42 (#178), 12 dp apart, 6 dp corners, scrolls sideways; the section label and count above it.

**Motion:** card → entry: shared bounds from cover to hero image, 320 ms emphasized decelerate; the colour field fades in over 180 ms, the highlight 60 ms later. Tab switch: 120 ms crossfade, no slide. Press: scale 0.97 over 90 ms. With animations off (system animator scale 0): crossfades only.

## Design tokens (to be defined in Phase 0)
`core/designsystem` holds: colour roles (light/dark), type scale, spacing scale, shapes, elevation, motion durations. Composables use tokens only.

## Open questions
- ~~Typefaces~~ → Inter Tight + Literata (#80). ~~Accent and palette; dynamic colour~~ → Marigold on Night, dynamic colour off (#81). ~~Card content on Home~~ → image only, title + meta below (#84). ~~Entry view surround~~ → flat field in the entry's colour + the user's first quote as highlight (#85). ~~Icon set~~ → custom (#82).
- Entry view: let the user override the field colour or pick the highlight (still open, `DECISIONS.md` open #14/#15).
- Default covers: exact palettes and texture (style decided: palette-based textured gradient + title type).
- In-app image library: source and licence.
- Formatting controls: visible toolbar vs selection menu vs keyboard-attached bar (set is provisional: bold, italic, quote, list).
- ~~Profile avatar~~ → removed from Home; the header holds the light/dark switch (DECISIONS #103).
- Light, dark, or both at launch; default theme (dark is the reference; light is provisional, #86).
