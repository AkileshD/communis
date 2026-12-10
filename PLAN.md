# PLAN.md — vision, principles, features, roadmap

_Rarely changes. Edit only with the user's agreement._

## Vision
A private journal for what you watch, read, hear and experience: movies, episodes, songs, anime, manga, books, or any analysis you want to keep. It's a place to write, not to rate. Everything stays on the phone.

## Principles
1. **Private by default.** All data on device, encrypted. No accounts, no cloud, no tracking.
2. **Writing first.** Free text is the core. No scores, stars, reviews or public profiles.
3. **No forced structure.** No mandatory media categories. Organisation comes from pins, folders and search.
4. **Crafted, not generic.** The app should feel handmade and calm (see `DESIGN.md`).
5. **Small and lean.** Few dependencies, small APK, fast start.
6. **Secure by construction.** Security is a requirement, not a later pass.

## Features
### Core (v1)
- **Bottom bar:** Home · Search · (+) · Archive · Profile. The (+) create button is the prominent one. Settings live inside Profile.
- **Home:** top to bottom: the logo, centred + profile avatar (right); **Recent**, a horizontal row of large cards (about 35–40% of screen height) with the last 10 entries, ending in a "See all" card; **Pinned**, a small row shown only when something is pinned; **All entries**, a scrollable strip of tiny thumbnails (tap opens the entry); **Keep writing**, a small pop-up near the bottom, shown only when a draft exists (tap resumes it). Sorted by "experienced on", newest first.
- **Archive:** Pinned, Folders, and On this day (entries experienced on the same date in past months and years).
- **Pinned:** the one "favourite" concept. There is no separate favourite flag.
- **Create / edit:** minimal editor with lightweight formatting (provisional: bold, italic, quote, list). Optional title + body + editable "experienced on" date. Unfinished entries are autosaved as drafts.
- **Cover image on save:** the app asks for an image from the device (Photo Picker), a pasted image (when the clipboard holds one), or the web via the user's own browser ("Find on the web", then share the image back). Any app can also **share an image into communis** (Android share sheet), which opens a new entry with it as the cover; pasting or inserting an image from the keyboard into the editor works too. Skipping is allowed; the entry then gets a designed default cover: a palette-based textured gradient with the title set in the display type. Imported images are downscaled to 2560 px on the long edge, re-encoded, and stripped of metadata.
- **Entry view:** elongated top section with the image centred in its original aspect ratio; surrounding space filled with a gradient, quote or other visual; text below.
- **Long press on an entry:** delete, pin/unpin, add to folder.
- **Folders:** user-created; an entry can be in several folders.
- **Search:** full-text search with four filters: date range ("experienced on"), folder, pinned only, has photo. No search history.
- **Backup:** export a password-encrypted backup file to the phone; import it on any device with the password. A lost password means the backup can't be opened (user accepted this).
- **Image search (opt-in) — parked, undecided (owner leaning no; DECISIONS.md #109):** search online for a cover image. Off by default, enabled in Settings; only the query leaves the device. The rest of the app never uses the network.
- **App lock (optional):** biometric or PIN, off by default.

### Later / undecided
- Curated in-app image library.
- Categories or tags.
- Inline images inside the entry body.
- Profile contents beyond Settings (stats? name/avatar?).
- Widgets, themes, reminders.

## Roadmap
| Phase | Goal | Contents |
|---|---|---|
| 0 | Scaffold | Gradle project, version catalog, theme skeleton, navigation shell, manifest hardening, R8 config, CI-less local checks |
| 1 | Storage core | Encrypted Room DB with Keystore-wrapped key, Entry/Folder model, repositories, migrations setup, tests |
| 2 | Write & read | Five-item bottom bar (Archive and Profile as shells), editor with autosaved drafts, save flow with image pick (downscale/re-encode) + default cover, entry view, Home (Recent, Pinned, All entries, Keep writing), See all list, key-loss screen |
| 3 | Organise | Pin, folders, long-press menu, delete (with undo?), Archive contents (Pinned, Folders, On this day) |
| 4 | Find | FTS search + filters (date range, folder, pinned, has photo); share into communis + paste image |
| 5 | Protect | App lock, FLAG_SECURE, encrypted backup export/import with validation |
| 6 | Polish | Design pass, motion, empty states, accessibility, performance, APK size |
| 7 | Image search (parked, owner leaning no) | ~~Isolated network package, provider integration, settings toggle, browser/share import as extra~~ Parked (#109); browser/share import moved to Phase 4 |
| 8+ | Extras | In-app images, categories, inline images (each needs a decision first) |

Distribution: the owner's phone via USB, plus signed APKs on GitHub Releases. No Play Store for now.

## Open questions
- What goes on the profile screen besides Settings (name/avatar, stats)?
- See `DECISIONS.md` for the full list.
