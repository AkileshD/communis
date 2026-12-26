# PLAN.md — vision, principles, features, roadmap

_Rarely changes. Edit only with the user's agreement._

## Vision
A private journal for what you watch, read, hear and experience: movies, episodes, songs, anime, manga, books, or any analysis you want to keep. It's a place to write, not to rate. Everything stays on the phone.

## Principles
1. **Private by default.** All data on device, encrypted. No accounts, no cloud, no tracking. The only network request the app can make is the optional update check (image search is parked).
2. **Writing first.** Free text is the core. No scores, stars, reviews or public profiles.
3. **No forced structure.** No mandatory media categories. Organisation comes from pins, folders and search.
4. **Crafted, not generic.** The app should feel handmade and calm (see `DESIGN.md`).
5. **Small and lean.** Few dependencies, small APK, fast start.
6. **Secure by construction.** Security is a requirement, not a later pass.

## Features
### Core (v1)
- **Bottom bar:** Home · Search · (+) · Archive · Profile. The (+) create button is the prominent one. Settings live inside Profile.
- **Home:** top to bottom: the logo, centred + profile avatar (right); **Recent**, a horizontal row of large cards (about 50% of screen height) with the last 5 entries, ending in a "See all" card (the full list); **Pinned**, a row of chips shown only when something is pinned; **Keep writing**, a small pop-up near the bottom, shown only when a draft exists (tap resumes it). Sorted by "experienced on", newest first.
- **Archive:** Pinned, Folders, and On this day (entries experienced on the same date in past months and years).
- **Pinned:** the one "favourite" concept. There is no separate favourite flag.
- **Create / edit:** minimal editor with lightweight formatting (provisional: bold, italic, quote, list). Optional title + body + editable "experienced on" date. Unfinished entries are autosaved as drafts.
- **Details row** (Round 4, DECISIONS.md #166–176): one optional, collapsed row in the editor under the date, holding five marks: **stamps** (8 designed words plus your own, up to 5, never ratings), **first time / again**, **unfinished**, **favourite moment** (a timestamp with a short note), **linked entries** (a thread, read in date order). Plus an In Comfort pile switch. Stamp words and the moment note are searchable.
- **Cover image on save:** the app asks for an image from the device (Photo Picker), a pasted image (when the clipboard holds one), or the web via the user's own browser ("Find on the web", then share the image back). Any app can also **share an image into communis** (Android share sheet), which opens a new entry with it as the cover; pasting or inserting an image from the keyboard into the editor works too. Skipping is allowed; the entry then gets a designed default cover: a palette-based textured gradient with the title set in the display type. Imported images are downscaled to 2560 px on the long edge, re-encoded, and stripped of metadata.
- **Entry view:** elongated top section with the image centred in its original aspect ratio; surrounding space filled with a gradient, quote or other visual; text below.
- **Long press on an entry:** delete, pin/unpin, add to folder.
- **Folders:** user-created; an entry can be in several folders.
- **Comfort pile** (Round 4, #171): a built-in folder that always exists, always first, can't be renamed or deleted.
- **Diary** (#223–#225, #233–#234): tabs per kind of thing (Anime & Manga, Movies, TV, Books, your own), each a month-by-month diary; an entry with no diary chosen is under **Others**, the last tab (#245); marks instead of ratings.
- **Search:** full-text search with four filters: date range ("experienced on"), folder, pinned only, has photo. No search history.
- **Backup:** export a password-encrypted backup file to the phone; import it on any device with the password. A lost password means the backup can't be opened (user accepted this). Import adds what isn't on the phone; nothing is overwritten (DECISIONS.md #187, #194). Drafts are included (#188).
  - **Automatic backups** (#226–#232, #235–#239): encrypted snapshots in a folder you pick on the phone; three kept; restore replaces the journal.
- **Image search (opt-in) — parked, undecided (owner leaning no; DECISIONS.md #109):** search online for a cover image. Off by default, enabled in Settings; only the query leaves the device. The rest of the app never uses the network, except the optional update check below.
- **Updates** (DECISIONS.md #200–#208): optional daily check for a new version on GitHub; off until you say yes; only the version number is asked for; installing is done by Android. A "What's new" sheet after an update.
- **App lock (optional):** biometric or the phone's PIN/pattern/password, off by default; Lock after Immediately / 1 min / 5 min (DECISIONS.md #183, #184).

### Moments (DECISIONS.md #121–132; built in four rounds before Phase 5)
Rules: Home stays exactly as it is; looking-back features live in Archive; per-entry marks fold into one collapsed **Details** row in the editor; no new libraries expected; review with the owner after each round.
- **Round 1 Voice**
  1. **Voice notes:** record in the editor, up to **5 minutes** each, placed where you insert them in the text. The microphone permission is asked **only on the first tap of record**, and a **Voice notes** switch in Settings hides the mic and gives the permission back. Recording stops and keeps what it has when you leave the app.
  2. **Audio shared in:** share a recording from another app into communis; it is re-encoded (metadata dropped) and opens a new entry.
  3. **Voice markers:** tap Mark while recording or playing to drop a timestamp; give it a short label; labels are searchable.
- **Round 2 Images** (DECISIONS.md #135–145)
  4. **Images inside notes:** separate from the cover, placed where you insert them. ~~the owner picks a layout from mockups first~~ → every image has its own layout: **Auto** (the default: wide → full width, tall → wrap, two together → pair, otherwise inset), Full, Pair (3 make a strip), Wrap left/right, Inset, Scrapbook. Up to **12 per entry** (provisional), each with an optional caption (searchable). Keyboard and pasted images in the body go inline.
  5. **Drawing:** paint on a blank page, over an inline image or over the cover; drawings **stay editable** (strokes kept), with a splitting eraser and undo/redo. The original photo is kept, so "Remove drawing" brings it back.
  6. **Camera button:** take a photo with the phone's own camera app, inline or as the cover; no camera permission.
  7. **Quote card:** your highlight set large over the cover, in three calm variants, inside the app only (nothing saved or shared).
- **Round 3 Looking back** (all in Archive, DECISIONS.md #131, #154–161)
  8. **Year in covers:** a year's covers by month, one year at a time.
  9. **Memories shuffle:** a random entry at least 30 days old, with "Another".
  10. **Then and now:** an entry beside an older one (same title, else the same folder).
  11. **A letter to later:** written now, kept out of the lists until a chosen date, then at the top of Archive as an entry (still findable in search before).  No notification.
  12. **Printable export:** a PDF of **one entry**, saved where you choose, **only when you tap it**; the screen says it isn't encrypted.
- **Round 4 Details row** (per entry, one collapsed row in the editor; DECISIONS.md #166–176)
  13. **Stamps or mood:** 8 designed word stamps plus your own words, up to 5 per entry; never ratings.
  14. **Linked entries:** a rewatch or the next episode, so a series reads as one thread (date order; shown after the body in the entry view).
  15. **Favourite moment:** a timestamp in the film or episode (e.g. 1:12:40), with an optional note.
  16. **First time / again.**
  17. **Unfinished.**
  18. **Comfort pile:** a built-in special folder, not a new screen (first in every folder list; a switch in Details).

### Later / undecided
- Curated in-app image library.
- ~~Categories or tags.~~ → Free tags (kinds are answered by Diary, #223).
- ~~Inline images inside the entry body.~~ → Round 2 (Moments).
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
| R1 | Voice | Voice notes (5 min, mic permission on first record, Settings switch), audio shared in (transcoded), voice markers; schema v4 |
| R2 | Images (done 2026-12-12; owner's hands-on checks open) | Inline images with a per-image layout (Auto default, 12 per entry, captions), drawing (editable strokes, erase, undo), camera button (no permission), quote card (in-app only); schema v5 |
| R3 | Looking back (done 2026-12-12) | In Archive: Year in covers, Memories shuffle, Then and now, A letter to later, printable PDF export (on tap only) |
| R4 | Details row | One collapsed editor row: stamps, linked entries (threads), favourite moment, first time / again, unfinished; Comfort pile folder; entry view meta block and thread section; schema v7 |
| 5 | Protect (done 2026-12-15) | App lock (the phone's own screen lock, Lock after), FLAG_SECURE + hidden in recents while it is on, encrypted backup v1 (chunked AES-GCM, PBKDF2) export, import with validation that merges, restore from the key-loss screen; backup includes audio, markers, inline images, drawings, drafts, the v7 details columns and the Comfort pile (#183–#198) |
| 6 | Polish and release (this phase, 2026-12-15) | **A** design pass, motion tokens and animations off, empty states, accessibility (TalkBack, contrast table, touch targets, 200% font), performance on a large journal, APK size, API 26 check; **B** release keystore and signing, version numbers, opt-in update check, update prompt, What's new, About and licences; **C** README, LICENSE (GPL-3.0-or-later), PRIVACY, SECURITY, CHANGELOG, screenshots, `scripts/release.sh`, history audit, v1.0.0 cut in dry run (the owner publishes) |
| 1.1 | Diary and automatic backups (this round, 2026-12-17) | **A** Diary: schema v8 (`diaries`, `entries/drafts.diaryId`), Diary screen with tabs and month-by-month rows of marks, Details → Diary, long press → Add to diary, Home and Archive entry points, file backup carries diaries; **B** automatic backups: password-wrapped data key kept in the Keystore, snapshots + blobs stored once in a picked folder, three kept, 1 GB ceiling, runs on leaving the app, pre-update database copy, replace-restore with a safety snapshot; version 1.1.0 |
| 7 | Image search (parked, owner leaning no) | ~~Isolated network package, provider integration, settings toggle, browser/share import as extra~~ Parked (#109); browser/share import moved to Phase 4 |
| 8+ | Extras | In-app images, categories, ~~inline images~~ (→ R2) (each needs a decision first) |

Distribution: the owner's phone via USB, plus signed APKs on GitHub Releases. No Play Store for now. Updates in place: every release is signed with the same key and has a higher version, so installing it over the old one keeps everything (#200).

## Open questions
- What goes on the profile screen besides Settings (name/avatar, stats)?
- See `DECISIONS.md` for the full list.
