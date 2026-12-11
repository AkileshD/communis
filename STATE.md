# STATE.md — current status

_Update at the end of every session. Newest information at the top of each section._

**Last updated:** 2026-12-11 · **Phase:** Round 1 Voice (Moments, DECISIONS.md #121–132; four rounds before Phase 5). Phase 4 and UI polish done; owner's hands-on share checks still open

## Done
- **Home revamp and smoother covers** (`DECISIONS.md` #118–120; owner picked from on-device trials):
  - **All entries removed from Home**; See all keeps every entry. Recent shows the **last 5** (was 10) then See all, cover + text ≈ **50%** of the screen height (was 38%), **24 dp** apart. Home's Pinned row uses Archive's larger chips (72 dp, 46×60 cover). Unused `home_all` string and `CoverSection.ALL` removed; `thumbGap` stays 6 dp (now only On this day).
  - **Smoother covers:** designed-cover grain at 60% on cards, 35% on small covers; card hairline 9% → 6%.
  - **Fixes:** the Search date range headline is our own text that keeps each date on one line and wraps at the dash (was one letter per line at 200% font); Home and Archive Pinned rows scroll back to the start when a new pin arrives.
  - Checks: `clean check assembleDebug assembleRelease assembleDebugAndroidTest` green, 186 unit + 75 instrumented on the S25 (app kept installed with `leaveApksInstalledAfterRun`, so test entries survived; a test-made empty draft was discarded). Screenshots in `~/communis-shots/ui-polish/` (`r2-*`, `mock-home-*`).
- **UI polish** (`DECISIONS.md` #115–117; owner-approved; no schema, route, size, colour or type changes; logo assets untouched):
  - **Picture corners:** new tokens `shapeTokens.coverLarge` (12 dp: Recent and See all cards, See all / folder grid covers, entry view image incl. its shadow) and `coverSmall` (6 dp: pinned chip covers, All entries / On this day / Search thumbnails, editor 40×56 preview); old `cover`/`chipCover`/`thumb` removed. Clip, hairline, designed-cover gradient/grain/title and the photo placeholder all share one shape.
  - **Recent gap** 12 → 16 dp (`spacing.sm` → `spacing.md`), also before See all.
  - **Search #38:** reopening Search from the bar (from another tab) now starts fresh: the code used to restore the old search; the bar now drops Search's saved stack (`openTabFromBar`). Back from a result and re-tapping Search keep it.
  - **Search #39:** active chips first (`FilterChipOrder`, pure, on `SearchUiState.chips`), then Clear, then the rest; the row scrolls back to its start when a filter changes (jump with animations off); at font scale ≥ 130% it **wraps** instead (owner's choice after the 200% check).
  - **Tests:** 186 unit (+ chip order, tap order) and 75 instrumented (+ `TabNavigationTest`: a real `NavHostController` with the bar logic; proven to fail without the fix) — all passing on the Galaxy S25. `./gradlew clean check assembleDebug assembleRelease assembleDebugAndroidTest` ✅, lint clean, no dependency change. Release APK 5,687,022 → 5,687,022 bytes unsigned (no change: page-aligned entries absorbed the small dex change).
  - **Checked on the S25** (debug build, 8 re-seeded test entries: the debug app had been uninstalled by an earlier test run): Home, See all, Archive, Books, entry view, Search, editor preview and cover sheet in dark and light; corners clean at full resolution, hairline follows the curve, Recent gap measured 45 px = 16 dp, second card peeks; card → entry transition at 10× slow-motion and with animations off keeps round corners; 200% font: Has photo, then Date + Pinned, active chips and Clear visible without scrolling; Search empty after leaving it with filters and reopening from the bar; back from a result keeps query + filters. Phone left in dark, font 1.0, animations 1.0. Screenshots in `~/communis-shots/ui-polish/` (not in the repo).
- **Phase 4 Find + share into communis** (`DECISIONS.md` #107–114):
  - **Search:** field (focused when opened from the bar), chips Date (range picker, inclusive) · Folder (one) · Pinned · Has photo, Clear; results with count, 40×56 thumbs, date · pin, one-line excerpt with matches in the stronger weight; FTS4 + `snippet()`, newest experienced first; debounce 200 ms, nothing shown for the first 300 ms; no search history.
  - **Share into communis:** `ShareReceiverActivity` (only new exported component; SEND · DEFAULT · `image/*`), content:// only, ≤ 50 MB copy to `cacheDir/import`, hand-off through the in-memory `PendingShareHolder`; `MainActivity` reads no extras; routing only after the gate; the editor imports via the image pipeline and deletes the pending file in every outcome; cold-start sweep of `cacheDir/import`.
  - **Editor covers:** drafts keep a cover (schema v3, `MIGRATION_2_3`); cover sheet adds Paste image (only when the clipboard has an image; clip read on tap) and Find on the web (`ACTION_WEB_SEARCH`, hidden if nothing handles it; the waiting editor gets the shared-back image); keyboard/drag images into the body become the cover (asks before replacing).
  - **Build check:** merged manifest must export exactly launcher + share activity, each with its one exact filter, and no `INTERNET` (incl. `uses-permission-sdk-23`). Proven by planting violations (second exported activity, VIEW filter, `*/*`, INTERNET) and reverting.
  - **Tests:** 178 unit (+ intent rules, holder, editor incoming image, query/date mapping, excerpt parser, marker strip, SearchViewModel) and 72 instrumented — **all passing on the Galaxy S25** — incl. Search DAO on SQLCipher, migration 2→3 (data kept, cover FK SET NULL, entry cascade), and share end to end (`ShareEndToEndTest`: valid JPEG → editor shows the cover; `file://`, `text/plain`, no stream, VIEW refused without starting MainActivity; non-image bytes and a 40000² pixel bomb refused with the right message; pending file always deleted). `./gradlew clean check assembleDebug assembleRelease assembleDebugAndroidTest` ✅, lint clean. No new dependencies.
  - **Checked on the S25 (debug build):** seeded 8 entries (mixed dates Jan–Dec, 3 pinned, 3 in Books, 3 image covers via share); every filter alone and combined incl. Nothing matches → Clear filters; open result → back keeps query + filters; date chip label; 200 % font in dark and light (font scale restored to 1.0). Hostile adb: `file://`, `text/plain`, no extra, own authority → refused, launcher stays on top, no crash; `MainActivity` with deep-link ids / data URI / stream / route extras → plain Home. `dumpsys`: SEND `image/*` resolves only to our share activity among communis components; no INTERNET. Release manifest (aapt2; `apkanalyzer` isn't installed): exported = `MainActivity` (MAIN/LAUNCHER) + `ShareReceiverActivity` (SEND/DEFAULT/`image/*`), all else `exported=false`, `allowBackup=false`, backup rules set, not debuggable.
  - **Release APK:** 5,575,418 → 5,687,022 bytes unsigned (+109 KiB).
- **Undo bar** (#106): undo time follows accessibility settings (longer for TalkBack / "Time to take action"); close (X) button deletes at once. 118 unit tests, `check assembleDebug assembleRelease` ✅. Checked on the S25: bar shows Deleted ‹title› · Undo · X; tapping X removes the entry at once; no crashes.
- **Owner tweaks after Phase 3** (`DECISIONS.md` #103–104): Home avatar replaced by a light/dark switch (saved in DataStore, follows the system until first used, bar icons follow); Archive hides On this day when empty; bigger pinned chips and folder rows in Archive. 116 unit tests, `check assembleDebug assembleRelease` ✅; checked on the S25 in both themes (switch, restart keeps the choice, Archive); test data removed, phone left in dark.
- **Phase 3 Organise** (`DECISIONS.md` #93–102; owner answers #2, #32, #33, #69 logged first):
  - Long press on any card → sheet: Pin/Unpin · Add to folder · Remove from ‹folder› (inside a folder) · Delete. Add-to-folder sheet: multi-select ticks + inline New folder. Entry view More: Edit · Add to folder · Delete.
  - Delete = immediate + undo snackbar, no trash (`EntryDeletion`, 8 s window on the app scope, lists hide the entry at once; snackbar tied to the window; DB failure brings it back with a message).
  - Archive tab: Pinned chips, Folders with counts + New folder, On this day (same day of month, earlier months/years, 29th–31st skipped in shorter months). Folder screen with grid, Rename, Delete folder (entries stay).
  - Startup orphan sweep for image refs/files and stale import temp files (1 h grace). New DAO queries only, **no schema change**.
  - New: `CommunisIcons` Check/Folder/Trash, `inverseAccentText` role, shared `CommunisMenu`, `SectionRow`.
  - Tests: 115 unit (On this day, delete/undo/failure, orphan sweep, palette contrast incl. the new role) + 50 instrumented (folder counts/observe, orphan-ref query) — **all passing on the Galaxy S25**. `./gradlew clean check assembleDebug assembleRelease assembleDebugAndroidTest` ✅. OSV-Scanner: same 10 build-tool-only findings as #75, no dependency changes this session.
  - On the S25 (debug build installed): created a folder in Archive, long-pressed a card, added it to the folder (count updated), folder screen shows "Remove from Anime", pin, delete → snackbar → Undo restores it; snackbar leaves when the delete commits; folder delete with confirmation; no crashes. Test data removed afterwards.
- **Release build on the S25** (#97): R8 release APK test-signed with the debug key opens the encrypted DB via the real StrongBox path, saves, survives cold restart (126–139 ms), no crashes. It is installed as `io.github.akileshd.communis` (holds one test entry): **uninstall it before installing a properly signed release.**
- **Part A: visual restyle** (`DECISIONS.md` #79–92, DESIGN.md → Visual system; owner-approved mockup). No data model, schema or route changes.
  - Tokens: Projector palette (dark reference, light provisional) as `CommunisTheme.palette`, named type roles `CommunisTheme.type`, shape tokens; Material scheme mapped onto them. `ColorMath` (WCAG, OKLCh, entry field colour, label tint).
  - Fonts: Inter Tight 400–700 + Literata 400/500 static TTFs (OFL, `third_party/fonts/`), roman only. Release APK +1.05 MiB (≈ 5.4 MB).
  - Icons: custom `CommunisIcons` (12 icons), every vector-drawable icon removed. Bottom bar: hairline, no labels, Marigold tick, 56×40 (+).
  - Home: logo left (48 dp, #91) + avatar; section rows with See all / count; Recent covers with title + "date · words" below; pinned chips; 40×56 thumbnails; Keep writing pill with relative time.
  - Entry view: flat field in the entry's colour (≥ 7:1 for Ink), image at original ratio, first-quote highlight, Back · Pin (works) · More (Edit); Marigold date, Literata title/body, roman quotes.
  - Motion: shared bounds card → hero, fades, press scale; crossfades only with animations off.
  - Tests: 116 unit (adds contrast for every text pair in both themes, field colour, word count/highlight, relative time, entry ViewModel) + 48 instrumented, **all passing on the Galaxy S25** (`connectedDebugAndroidTest`, first run on the phone). `./gradlew clean check assembleDebug assembleRelease assembleDebugAndroidTest` ✅. Debug build installed on the S25; Home and bar checked by screenshot (no entries on the phone yet).
- **Logo** (`DECISIONS.md` #77–78, DESIGN.md → Logo): owner's hand-drawn letters, clean white ring, thick smooth strokes. Wide pill logo centred in the Home header (light/dark variants); round logo as the adaptive launcher icon with a monochrome layer; old placeholder icon removed. Generated by `design/logo/make_logo.py` from `design/logo/sketch.png`. `./gradlew check assembleRelease` ✅; release build on the emulator in light and dark ✅.
- **Phase 2 write & read** (`DECISIONS.md` #57–76; docs updated with the owner's decisions first):
  - Navigation: five-tab bar Home · Search · (+) · Archive · Profile; Archive and Profile are shells (Profile holds the Settings section); Search still the Phase 0 placeholder. Screens handle their own insets.
  - Startup gate (`DatabaseOpener`, `AppGateViewModel`): opens the encrypted DB first; key-loss screen (#55, restore button disabled until Phase 5) or retryable error. SQLCipher corruption callback can no longer delete the DB (#71).
  - Drafts: `drafts` table, schema v2 with tested migration 1→2 (`app/schemas/…/2.json`); `RoomDraftRepository`; entry create/update consume the draft in the same transaction.
  - Editor: title, Markdown-subset body with B / I / quote / list toggles (shown while writing), "experienced on" date picker, debounced autosave + save on stop, discard with confirmation, cover sheet (Keep / From your photos / Designed cover) via the system Photo Picker, no permissions.
  - Image pipeline (`core/storage/AppImageStore`): bounded copy, magic bytes, header-bounds pixel limit, ≤ 2560 px, EXIF orientation applied, JPEG q90, metadata dropped, alpha flattened, accent colour computed in-house; orphaned covers' files deleted on update.
  - Default covers: 8 curated palettes (`core/designsystem/cover`), gradient + bloom + fixed-seed grain + serif title; key stored per entry.
  - Home (Recent ≈38% height + See all card, Pinned row only when pinned, All entries thumbnails, Keep writing pop-up), See all grid, entry view (image at original aspect on accent surround / full default cover; Markdown body in a reading column).
  - Tooling: Coil 3.7.0 (no network module, no disk cache), AndroidX Hilt VM compose 1.4.0, exifinterface 1.4.2; OSV-Scanner 2.7.1 via Homebrew (10 build-time-only findings, #75); verification metadata regenerated.
  - Tests: 87 unit (image maths, magic bytes, accent, Markdown + editing, titles, cover keys, gate classification, Editor and Home ViewModels with fakes) + 96 instrumented (adds drafts, migration 1→2, real image import incl. GPS stripping and pixel bomb, wrong key never deletes, missing key → KeyLost). All pass on emulator `Medium_Phone_API_37.0`.
  - Verified 2026-12-08: `./gradlew clean check assembleDebug assembleRelease assembleDebugAndroidTest` ✅; debug app on emulator: create → autosave → Keep writing → save with designed cover and with a picked photo → Home/entry view ✅; key file hidden → key-loss screen, DB untouched, data back after restoring ✅. **Release build** (R8, arm64, ≈ 4.1 MB unsigned; test-signed with the debug key) installed on the arm64 emulator: opens the encrypted DB, saves an entry, survives cold restart, no crashes ✅. Release APK: no network permission, no HTTP library.
- **Phase 1 follow-ups** (owner's answers, `DECISIONS.md` #52–56): folder names unique ignoring case, 1–50 chars (`FolderName`, `nameKey` unique index; schema v1 amended in place, never shipped); release APK arm64-only (≈ 3.2 MB); Gradle dependency verification on (`gradle/verification-metadata.xml`, SHA-256, tamper test fails the build as intended); ARCHITECTURE.md updated (key zeroing, key-loss UI = restore from backup only, folder names). Tests now 45 unit + 31 instrumented, all passing on the emulator; `clean check assembleDebug assembleRelease` ✅.
- **Phase 1 storage core** (`DECISIONS.md` #39–51):
  - Libraries (owner-approved, exact pins): Room 2.8.5 + Room Gradle plugin, SQLCipher 4.21.0, DataStore 1.3.0, coroutines 1.11.0, test libs.
  - `core/crypto`: `KeystoreKeyWrapper` (AES-256-GCM, StrongBox→TEE), `WrappedKeyCodec` (strict `CMK` v1 file format), `DatabaseKeyManager` (random 256-bit key, wrapped, atomic write to `noBackupFilesDir`, typed `DatabaseKeyException`, never deletes data).
  - `core/database`: `CommunisDatabase` v1 (entries, `entries_fts` FTS4/unicode61, folders, entry↔folder cross-ref with CASCADE, image_refs with SET NULL), converters, DAOs, `EncryptedOpenHelperFactory` (SQLCipher raw key, lazy key fetch, zeroed on close), `FtsQuery` sanitiser, `Migrations.ALL` (empty, no destructive fallback). Schema exported to `app/schemas/…/1.json`.
  - `domain`: `Entry`/`Folder`/`ImageRef` models, sealed result types, repository interfaces, `PlainText` (Markdown subset → plain text for FTS).
  - Repositories: `RoomEntryRepository` (CRUD, pin, sort by either order, folder listing, search, orphaned-cover reporting), `RoomFolderRepository`, `RoomImageRefRepository`; Hilt modules. Nothing in the UI uses them yet (Phase 2).
  - `core/datastore`: `AppPreferencesRepository` (app lock off, image search off by default).
  - `core/common`: `@IoDispatcher`, `@ApplicationScope`, `Clock`, `IdGenerator` via Hilt.
  - Tests: 40 JVM unit tests (codec, key manager with a software wrapper, FTS query, plain text, converters, raw-key format, DataStore) + 28 instrumented (real Keystore, encrypted file has no plaintext and no SQLite header, wrong key fails without touching the file, `cipher_version`, FTS4 incl. diacritics on the encrypted file, entry/folder repositories, FK enforcement, migrations 1→current on SQLCipher). All pass.
- Verified 2026-12-08: `./gradlew check assembleDebug assembleRelease` ✅ (lint clean), `testDebugUnitTest` ✅ 40/40, `connectedDebugAndroidTest` ✅ 28/28 on emulator `Medium_Phone_API_37.0`; debug app launches without crash. Release APK now ≈ 8.9 MB unsigned (SQLCipher native libs for 4 ABIs, open #29).
- **Phase 0 scaffold** (`DECISIONS.md` #32–38):
  - Gradle 9.9.3 wrapper (distribution checksum pinned), Kotlin DSL, version catalog with exact pins (`gradle/libs.versions.toml`), repository content filters, `FAIL_ON_PROJECT_REPOS`, configuration cache on.
  - Single `:app` module, applicationId/namespace `io.github.akileshd.communis` (debug: `.debug` suffix). minSdk 26, targetSdk 37, compileSdk 37.2.
  - Hilt (KSP) wired: `CommunisApplication` (`@HiltAndroidApp`), `MainActivity` (`@AndroidEntryPoint`, edge-to-edge).
  - Type-safe Navigation Compose shell: Home, Search, (+) → Editor, Entry (`EntryRoute(entryId)`, not reachable from UI yet), Profile (from Home header). Bottom bar on Home/Search only. All screens are placeholders with `@Preview`.
  - Theme skeleton in `core/designsystem`: colour roles (light/dark, no default purple, dynamic colour off), type scale, spacing/sizes/elevation/motion tokens, shapes, `CommunisTheme` accessors; `PlaceholderScreen` and `CommunisBottomBar` components. All placeholders (#38).
  - Package layout per `ARCHITECTURE.md` (empty packages hold a `.gitkeep`). `core/network/imagesearch` is deliberately not created until Phase 7.
  - Manifest hardening: no permissions (only AndroidX's signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`), `allowBackup=false`, `dataExtractionRules` + `fullBackupContent` exclude everything, only the launcher exported (#36).
  - Release: R8 minify + resource shrinking, `debuggable=false`, `Log` calls stripped (`proguard-rules.pro`); signing read from git-ignored `keystore.properties` (unsigned if absent). `.gitignore` covers keystores/secrets.
  - Local checks (#35): `checkSourceRules`, `checkDependencyPins`, `check<Variant>ManifestHardening`, lint with warnings as errors. Verified that a planted `java.net.URL` + `!!` fails the build.
- Verified on the owner's phone (Galaxy S25 `SM-S931B`, Android 17 / API 37, USB): debug build installs, cold start ≈ 0.4 s, no crashes; Home, Search, (+) → Editor, Profile and back navigation all work; dark theme renders as intended, edge-to-edge. Light theme seen in previews only so far.
- Verified: `./gradlew clean assembleDebug` ✅, `./gradlew check assembleRelease` ✅ (lint: no issues; release APK ≈ 1.0 MB unsigned).
- Planning docs drafted and revised with the owner's first answers (see `DECISIONS.md` #16–31).

## In progress
- **Owner's hands-on share checks on the S25** (debug build `io.github.akileshd.communis.debug` installed with 8 test entries): share from Samsung Gallery, Chrome long-press → Share, and the screenshot Share button — each with the app closed, open on Home, and with the editor open after Find on the web; confirm communis is the only new share-sheet entry; spot-check rotation; Chrome "Copy image" → Paste image; insert an image from Samsung Keyboard / Gboard into the body. Not done by the agent because they use the owner's own photos and apps.

## Next
1. Finish the owner's hands-on share checks (In progress); fix anything they find.
2. Owner picks an inline-image layout from the mockups (see In progress / Done).
3. **Round 2 Images** (inline images, drawing, camera, quote card), then Rounds 3–4, then Phase 5 Protect.

## Blockers / notes
- `connectedDebugAndroidTest` uninstalls the debug app when it finishes, so the phone's test entries are lost, unless run with `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` (it may leave a test draft behind); otherwise seed again afterwards (test covers can come from the test APK's `test.foreign.images` provider via a SEND intent).
- The test APK (`…communis.debug.test`) holds a test-only content provider (`test.foreign.images`) that serves generated images; it never reads the owner's photos. It is removed with the test APK (`adb uninstall io.github.akileshd.communis.debug.test`).
- `apkanalyzer` isn't installed (no SDK cmdline-tools); `aapt2 dump xmltree` from build-tools 36.0.0 reads the same manifest.
- Release APKs build unsigned: no `keystore.properties` on the Mac yet (open #34).
- The headless emulator's System UI sometimes shows "isn't responding" on boot; tap Wait. adb `input text` can drop the last characters if the next tap comes too fast.
- Dependency changes now need the verification metadata regenerated (command in `DECISIONS.md` #54) or the build fails.
- A debug-signed release build (`io.github.akileshd.communis`) is on the S25 from the #97 check; uninstall it before a real-signed release.
- The phone dropped off USB once mid-session; re-plugging fixed it.
- Nothing has run on API 26 (minSdk) yet; only API 37.
- The Pixel launcher draws a coloured ring around apps it suggests in the dock; that isn't part of our icon.
- Keep the emulator AVD until the project is over (owner's request), then delete it.
- Emulator can run headless: `emulator -avd Medium_Phone_API_37.0 -no-window -no-snapshot-save -no-audio`.
- USB debugging on the phone needed enabling (Developer options → USB debugging, approve the Mac). Emulator fallback: AVD `Medium_Phone_API_37.0` exists on the Mac.
- Kotlin is held at 2.4.21 until Hilt supports Kotlin 2.5 metadata (#34).
- Building from a terminal needs `local.properties` with `sdk.dir` (git-ignored; Android Studio writes it).
- Lint `MissingClass` on the `ProfileInstallReceiver` removal node is a false positive and is suppressed on that element only.

## Session log
| Date | Summary |
|---|---|
| 2026-12-11 | Home revamp: All entries off Home, Recent last 5 at 50%, larger pinned chips, softer grain and hairline (#118, #119); date headline at 200% and Pinned scroll fixed (#120). 186 unit + 75 instrumented green on the S25. |
| 2026-12-11 | UI polish: 12/6 dp picture corners, Recent gap 16 dp, Search fresh from the bar (#38 → #116), active chips first + wrap at large font (#39 → #117). 186 unit + 75 instrumented green on the S25; screenshots in both themes. |
| 2026-12-10 | Phase 4: search filters + UI, share into communis, paste, Find on the web, drafts cover (v3), stricter manifest check; 178 unit + 72 instrumented green on the S25; scripted phone checks done, hands-on share checks left to the owner. |
| 2026-12-09 | Undo bar: accessibility-aware time + close button (#106); kept the empty Pinned note (#105). |
| 2026-12-09 | Home light/dark switch replaces the avatar; Archive: On this day only when present, larger pinned chips and folder rows. |
| 2026-12-09 | Part B: release build verified on the S25 (StrongBox); owner answers logged (#93–96); Phase 3 Organise (long-press sheet, folders, delete + undo, Archive, orphan sweep). 115 unit + 50 instrumented tests pass on the S25; OSV unchanged. |
| 2026-12-09 | Part A visual restyle (Projector Home, custom icons, gentler entry view, bundled fonts, motion). Docs first (#79–92). 116 unit + 48 instrumented tests pass on the S25; debug installed. Logo assets untouched. |
| 2026-12-08 | Logo from the owner's sketch: launcher icon + wide header logo with light/dark contrast; generator script in `design/logo/`. |
| 2026-12-08 | Phase 2: docs updated with owner's decisions, then editor + drafts (schema v2), image import, default covers, Home/See all/entry view, 5-tab bar, key-loss gate. 87 unit + 96 instrumented tests pass; release build verified on emulator, phone pending. |
| 2026-12-08 | Owner answered #27–31: folder name rules, arm64-only release, dependency verification, ARCHITECTURE.md wording, key-loss = restore only. 45 unit + 31 instrumented tests pass. |
| 2026-12-08 | Phase 1 storage core: encrypted Room/SQLCipher DB with Keystore-wrapped key, FTS4, repositories, DataStore, schema export + migration test setup. 40 unit + 28 instrumented tests pass (emulator). |
| 2026-12-08 | Phase 0 run on the owner's phone over USB: installs, starts, navigates, no crashes. |
| 2026-12-08 | Phase 0 scaffold: Gradle/catalog, hardened manifest, package layout, themed empty Compose shell with Hilt + type-safe nav, R8 release config, local checks. Builds; not yet run on the phone. |
| 2026-12-08 | Docs drafted. No code. |
| 2026-12-08 | Docs revised with owner's answers: image search in-app (isolated), backup password, optional title, name/distribution, Hilt/Nav Compose/single module. |
| 2026-12-08 | Settled multi-folder, UUID IDs, FTS4, latest SDK; applicationId `io.github.akileshd.communis`. Ready for Phase 0. |
