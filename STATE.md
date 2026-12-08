# STATE.md — current status

_Update at the end of every session. Newest information at the top of each section._

**Last updated:** 2026-12-08 · **Phase:** 1 done; next: Phase 2

## Done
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
1. Open #22: pick a vulnerability scan tool (none run yet).
2. Phase 2 (write & read): editor, save flow with image pick + default cover, entry view, home storyboard. Needs #24 (image loader) and answers to #1 (home sort), #11 (default covers), #12 (image size cap); Key-loss screen (#55: explain + restore from backup only) is needed as soon as the UI opens the DB.
3. Run Phase 1 instrumented tests on the owner's phone too (`./gradlew connectedDebugAndroidTest` with the phone attached); real StrongBox path is only exercised there.

## Blockers / notes
- Dependency changes now need the verification metadata regenerated (command in `DECISIONS.md` #54) or the build fails.
- R8 + SQLCipher in release is unverified at runtime: the UI doesn't open the DB yet. SQLCipher's AAR ships its own keep rules; check a release build once Phase 2 touches the DB.
- Nothing has run on API 26 (minSdk) yet; only API 37.
- Emulator can run headless: `emulator -avd Medium_Phone_API_37.0 -no-window -no-snapshot-save -no-audio`.
- USB debugging on the phone needed enabling (Developer options → USB debugging, approve the Mac). Emulator fallback: AVD `Medium_Phone_API_37.0` exists on the Mac.
- Kotlin is held at 2.4.21 until Hilt supports Kotlin 2.5 metadata (#34).
- Building from a terminal needs `local.properties` with `sdk.dir` (git-ignored; Android Studio writes it).
- Lint `MissingClass` on the `ProfileInstallReceiver` removal node is a false positive and is suppressed on that element only.

## Session log
| Date | Summary |
|---|---|
| 2026-12-08 | Owner answered #27–31: folder name rules, arm64-only release, dependency verification, ARCHITECTURE.md wording, key-loss = restore only. 45 unit + 31 instrumented tests pass. |
| 2026-12-08 | Phase 1 storage core: encrypted Room/SQLCipher DB with Keystore-wrapped key, FTS4, repositories, DataStore, schema export + migration test setup. 40 unit + 28 instrumented tests pass (emulator). |
| 2026-12-08 | Phase 0 run on the owner's phone over USB: installs, starts, navigates, no crashes. |
| 2026-12-08 | Phase 0 scaffold: Gradle/catalog, hardened manifest, package layout, themed empty Compose shell with Hilt + type-safe nav, R8 release config, local checks. Builds; not yet run on the phone. |
| 2026-12-08 | Docs drafted. No code. |
| 2026-12-08 | Docs revised with owner's answers: image search in-app (isolated), backup password, optional title, name/distribution, Hilt/Nav Compose/single module. |
| 2026-12-08 | Settled multi-folder, UUID IDs, FTS4, latest SDK; applicationId `io.github.akileshd.communis`. Ready for Phase 0. |
