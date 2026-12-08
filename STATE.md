# STATE.md — current status

_Update at the end of every session. Newest information at the top of each section._

**Last updated:** 2026-12-08 · **Phase:** 2 done (phone check pending); next: Phase 3

## Done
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
- Nothing.

## Next
1. **Owner's phone** (not connected this session): install the release build and confirm it opens the DB there (real StrongBox path); run `./gradlew connectedDebugAndroidTest` on it. Release signing needs a keystore first (open #34); without one, test-sign a copy as in this session.
2. Owner to try Phase 2 and give feedback on provisional choices: card treatment (#70), palettes/grain (#63), accent surround (#68), formatting set (#20), and OK the two AndroidX libraries (#69).
3. Phase 3 (organise): pin/unpin, folders, long-press menu, delete (open #2 undo vs trash), Archive contents (Pinned, Folders, On this day; open #32). Consider the orphan-image sweep (open #33).

## Blockers / notes
- Release APKs build unsigned: no `keystore.properties` on the Mac yet (open #34).
- The headless emulator's System UI sometimes shows "isn't responding" on boot; tap Wait. adb `input text` can drop the last characters if the next tap comes too fast.
- Dependency changes now need the verification metadata regenerated (command in `DECISIONS.md` #54) or the build fails.
- R8 + SQLCipher release verified on the arm64 emulator (Phase 2); still to confirm on the phone.
- Nothing has run on API 26 (minSdk) yet; only API 37.
- Emulator can run headless: `emulator -avd Medium_Phone_API_37.0 -no-window -no-snapshot-save -no-audio`.
- USB debugging on the phone needed enabling (Developer options → USB debugging, approve the Mac). Emulator fallback: AVD `Medium_Phone_API_37.0` exists on the Mac.
- Kotlin is held at 2.4.21 until Hilt supports Kotlin 2.5 metadata (#34).
- Building from a terminal needs `local.properties` with `sdk.dir` (git-ignored; Android Studio writes it).
- Lint `MissingClass` on the `ProfileInstallReceiver` removal node is a false positive and is suppressed on that element only.

## Session log
| Date | Summary |
|---|---|
| 2026-12-08 | Phase 2: docs updated with owner's decisions, then editor + drafts (schema v2), image import, default covers, Home/See all/entry view, 5-tab bar, key-loss gate. 87 unit + 96 instrumented tests pass; release build verified on emulator, phone pending. |
| 2026-12-08 | Owner answered #27–31: folder name rules, arm64-only release, dependency verification, ARCHITECTURE.md wording, key-loss = restore only. 45 unit + 31 instrumented tests pass. |
| 2026-12-08 | Phase 1 storage core: encrypted Room/SQLCipher DB with Keystore-wrapped key, FTS4, repositories, DataStore, schema export + migration test setup. 40 unit + 28 instrumented tests pass (emulator). |
| 2026-12-08 | Phase 0 run on the owner's phone over USB: installs, starts, navigates, no crashes. |
| 2026-12-08 | Phase 0 scaffold: Gradle/catalog, hardened manifest, package layout, themed empty Compose shell with Hilt + type-safe nav, R8 release config, local checks. Builds; not yet run on the phone. |
| 2026-12-08 | Docs drafted. No code. |
| 2026-12-08 | Docs revised with owner's answers: image search in-app (isolated), backup password, optional title, name/distribution, Hilt/Nav Compose/single module. |
| 2026-12-08 | Settled multi-folder, UUID IDs, FTS4, latest SDK; applicationId `io.github.akileshd.communis`. Ready for Phase 0. |
