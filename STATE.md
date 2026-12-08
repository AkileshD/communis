# STATE.md — current status

_Update at the end of every session. Newest information at the top of each section._

**Last updated:** 2026-12-08 · **Phase:** 0 done; next: Phase 1

## Done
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
1. Phase 1 (storage core): Room on SQLCipher with Keystore-wrapped key, Entry/Folder/ImageRef/cross-ref model, FTS4 test on the encrypted DB, repositories, schema export to `app/schemas/`, migrations setup, tests. New libraries (Room, SQLCipher, DataStore, test libs) need the owner's OK and `DECISIONS.md` entries before adding.
2. Open questions tagged **[P1]**: none currently; decide #27 (dependency verification timing).

## Blockers / notes
- USB debugging on the phone needed enabling (Developer options → USB debugging, approve the Mac). Emulator fallback: AVD `Medium_Phone_API_37.0` exists on the Mac.
- Kotlin is held at 2.4.21 until Hilt supports Kotlin 2.5 metadata (#34).
- Building from a terminal needs `local.properties` with `sdk.dir` (git-ignored; Android Studio writes it).
- Lint `MissingClass` on the `ProfileInstallReceiver` removal node is a false positive and is suppressed on that element only.

## Session log
| Date | Summary |
|---|---|
| 2026-12-08 | Phase 0 run on the owner's phone over USB: installs, starts, navigates, no crashes. |
| 2026-12-08 | Phase 0 scaffold: Gradle/catalog, hardened manifest, package layout, themed empty Compose shell with Hilt + type-safe nav, R8 release config, local checks. Builds; not yet run on the phone. |
| 2026-12-08 | Docs drafted. No code. |
| 2026-12-08 | Docs revised with owner's answers: image search in-app (isolated), backup password, optional title, name/distribution, Hilt/Nav Compose/single module. |
| 2026-12-08 | Settled multi-folder, UUID IDs, FTS4, latest SDK; applicationId `io.github.akileshd.communis`. Ready for Phase 0. |
