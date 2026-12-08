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
- **Home / storyboard:** latest entries as image tiles; pinned favourites; access to folders; profile.
- **Bottom bar:** Home, Search, and a prominent (+) create button.
- **Create / edit:** minimal editor with lightweight formatting (provisional: bold, italic, quote, list). Optional title + body + editable "experienced on" date.
- **Cover image on save:** the app asks for an image from in-app images or the device (Photo Picker). Skipping is allowed; the entry then gets a professional default cover.
- **Entry view:** elongated top section with the image centred in its original aspect ratio; surrounding space filled with a gradient, quote or other visual; text below.
- **Long press on an entry:** delete, pin/unpin, add to folder.
- **Folders:** user-created; an entry can be in several folders.
- **Search:** full-text search with filters (date range, folder, pinned, has image; more to decide).
- **Backup:** export a password-encrypted backup file to the phone; import it on any device with the password. A lost password means the backup can't be opened (user accepted this).
- **Image search (opt-in):** search online for a cover image. Off by default, enabled in Settings; only the query leaves the device. The rest of the app never uses the network.
- **App lock (optional):** biometric or PIN, off by default.

### Later / undecided
- Curated in-app image library.
- Categories or tags.
- Inline images inside the entry body.
- Profile contents (stats? name/avatar? settings only?).
- Widgets, themes, reminders.

## Roadmap
| Phase | Goal | Contents |
|---|---|---|
| 0 | Scaffold | Gradle project, version catalog, theme skeleton, navigation shell, manifest hardening, R8 config, CI-less local checks |
| 1 | Storage core | Encrypted Room DB with Keystore-wrapped key, Entry/Folder model, repositories, migrations setup, tests |
| 2 | Write & read | Editor, save flow with image pick + default cover, entry view, home storyboard |
| 3 | Organise | Pin, folders, long-press menu, delete (with undo?) |
| 4 | Find | FTS search + filters |
| 5 | Protect | App lock, FLAG_SECURE, encrypted backup export/import with validation |
| 6 | Polish | Design pass, motion, empty states, accessibility, performance, APK size |
| 7 | Image search | Isolated network package, provider integration, settings toggle, browser/share import as extra |
| 8+ | Extras | In-app images, categories, inline images (each needs a decision first) |

Distribution: the owner's phone via USB, plus signed APKs on GitHub Releases. No Play Store for now.

## Open questions
- What goes on the profile screen?
- See `DECISIONS.md` for the full list.
