# DECISIONS.md — decision log and open questions

Format: one row per decision, newest last. When an open question is answered, move it into the log with the reason. "Provisional" means a default chosen to unblock work; it can change after the user tries it.

## Decision log
| # | Date | Decision | Why |
|---|---|---|---|
| 1 | 2026-12-08 | Kotlin + Jetpack Compose | Modern Android standard, fast UI iteration |
| 2 | 2026-12-08 | Material 3, heavily customised | Accessibility and components for free; custom theme avoids generic look |
| 3 | 2026-12-08 | Room for data, DataStore for preferences | Official, well-tested, supports migrations and FTS |
| 4 | 2026-12-08 | Everything on device; no accounts, no cloud | Privacy is the product |
| 5 | 2026-12-08 | DB encrypted with SQLCipher, key wrapped by Android Keystore | Protect data at rest beyond OS encryption |
| 6 | 2026-12-08 | Backup = encrypted file the user saves on the phone | Only backup path; no cloud |
| 7 | 2026-12-08 | Optional app lock (biometric or PIN), off by default | User choice; FLAG_SECURE when on |
| 8 | 2026-12-08 | ~~No INTERNET permission~~ → superseded by #16 | — |
| 9 | 2026-12-08 | Images in app-private storage; picked via Photo Picker/SAF | No storage permissions needed |
| 10 | 2026-12-08 | `allowBackup=false` + data extraction rules exclude all | Stop OS/cloud backup and device-to-device copy of plaintext data |
| 11 | 2026-12-08 | R8 for release; pinned deps in version catalog; vuln checks | Security and small APK |
| 12 | 2026-12-08 | No ratings, reviews, social or public features | Writing-first journal |
| 13 | 2026-12-08 | No forced media categories in v1 | Keep entry creation frictionless |
| 14 | 2026-12-08 | Dev on macOS/Android Studio, test on real phone via USB | User's setup |
| 15 | 2026-12-08 | minSdk 26 | Covers nearly all active phones; `ImageDecoder` (28+) gets a `BitmapFactory` fallback, Photo Picker is backported via Google Play services. Owner chose "pick for me". |
| 16 | 2026-12-08 | In-app image search is a real feature: `INTERNET` declared, used only by `core/network/imagesearch`, off by default, enabled in Settings, sends only the query, HTTPS to allowlisted hosts | User wants search inside the app; isolation rules in `ARCHITECTURE.md` keep the rest offline |
| 17 | 2026-12-08 | "Find in browser → share back" kept as an extra image route | Gives a no-network path too |
| 18 | 2026-12-08 | Backup encrypted with a user password (PBKDF2-HMAC-SHA256 default) | Needed for restore on another phone; user accepts that a lost password = unrecoverable backup |
| 19 | 2026-12-08 | Title optional; UI falls back to first line of body (**provisional**) | Least friction; user's answer was a general "yeah" |
| 20 | 2026-12-08 | Lightweight formatting: bold, italic, quote, bulleted list; stored as a Markdown subset, FTS on stripped text (**provisional**) | "Only the necessary formatting"; Markdown keeps backups readable and portable |
| 21 | 2026-12-08 | Name: communis | Owner confirmed |
| 22 | 2026-12-08 | applicationId `io.github.akileshd.communis` (GitHub user AkileshD, lowercased) | Matches GitHub distribution; package names are lowercase by convention; hard to change after first install |
| 23 | 2026-12-08 | Distribution: owner's phone + signed APKs on GitHub Releases; no Play Store for now | Owner's choice |
| 24 | 2026-12-08 | Release keystore stays on the owner's Mac (with an offline backup); never committed | Leaked key = anyone can ship "updates"; lost key = no in-place updates |
| 25 | 2026-12-08 | Hilt for DI (with KSP) | Owner chose "pick for me". Standard, well understood by agents, scoped ViewModel injection; cost is one extra dependency + annotation processing, acceptable |
| 26 | 2026-12-08 | Navigation Compose with type-safe (serializable) routes | Stable, official; we already use kotlinx.serialization for backups. Navigation 3 can be revisited later |
| 27 | 2026-12-08 | Single `:app` module with feature packages | Small app, one developer; multi-module adds build complexity for no gain yet |
| 28 | 2026-12-08 | Entries can be in multiple folders (many-to-many cross-ref table) | Folders behave like collections; one entry often fits several |
| 29 | 2026-12-08 | UUID string IDs for entries, folders and images | Backup import/merge can't collide with existing IDs |
| 30 | 2026-12-08 | FTS4 for full-text search | Room supports it natively; FTS5 would need raw SQL. Verified against SQLCipher in Phase 1 |
| 31 | 2026-12-08 | targetSdk = latest stable API at scaffold time, compileSdk matches | Current platform behaviour (edge-to-edge, predictive back) from day one |
| 32 | 2026-12-08 | **targetSdk 37** (Android 17), **compileSdk 37.2** (minor API level 2), minSdk 26 | Implements #31. Compose BOM 2026.12.00 libraries require compileSdk ≥ 37.1; 37.2 is the latest stable platform. targetSdk stays at the major level 37 |
| 33 | 2026-12-08 | Phase 0 toolchain pins: Gradle 9.9.3 (wrapper with distribution SHA-256), AGP 9.5.3 (built-in Kotlin), Kotlin 2.4.21, KSP 2.3.15, Hilt 2.61, Compose BOM 2026.12.00, core-ktx 1.19.1, activity-compose 1.13.0, lifecycle 2.11.1, navigation-compose 2.10.2, kotlinx-serialization 1.13.0 | Latest stable at scaffold time. All approved stack items (#1, #2, #25, #26); kotlinx-serialization is required for type-safe routes and later backups |
| 34 | 2026-12-08 | Kotlin held at 2.4.x (not 2.5.0) | Hilt 2.61's processor reads Kotlin metadata only up to 2.4 and fails on 2.5. Revisit when Dagger/Hilt supports 2.5 |
| 35 | 2026-12-08 | Local checks instead of CI: `checkSourceRules` (network APIs only in `core/network/imagesearch`; no WebView, dynamic code loading, process exec, `GlobalScope`, `!!`) and `checkDependencyPins` run before every build; `check<Variant>ManifestHardening` (permission allowlist, backup off, only the launcher exported) runs on every assemble; lint runs with warnings as errors (version-nag checks off). All run on `./gradlew check` | CLAUDE.md §5/§6 and ARCHITECTURE.md → Network ask for a build-failing check; no CI is planned yet (#26 open) |
| 36 | 2026-12-08 | `ProfileInstallReceiver` (androidx.profileinstaller, exported, DUMP-guarded) removed from the manifest; compose-ui-tooling's `PreviewActivity` forced to `exported=false` in the debug manifest | Keeps "only the launcher is exported" literally true. Cost: no adb-triggered profile install (baseline profiles still install on first run via the startup initializer), and "Run preview on device" doesn't work in debug; IDE previews do |
| 37 | 2026-12-08 | Debug builds use `applicationIdSuffix = ".debug"` | Debug and release can be installed side by side on the owner's phone without touching release data |
| 38 | 2026-12-08 | Theme skeleton (**provisional placeholders**): warm paper/ink neutrals with one muted vermilion accent, every Material colour role set explicitly; platform serif (titles) + sans (UI/body); small corner radii; follows system light/dark; dynamic colour off; placeholder line icons and launcher mark as vector drawables | Unblocks Phase 0 without the stock M3 look. Palette, typefaces, icon set, app icon and default theme remain open in `DESIGN.md` |

## Open questions
Tags: **[P0]** blocks Phase 0 scaffold, **[P1]** blocks storage core, others can wait for their phase.

### Product
1. Home sort: by "experienced on" or by created date? Show both dates anywhere?
2. Delete: immediate with undo snackbar, or a trash with restore?
3. Profile screen contents (name/avatar, stats, settings only?).
4. Categories/tags: ever? If so, free tags or fixed types?
5. Inline images inside entry body?

### Editor
6. Confirm the provisional formatting set after trying it (add headings? dividers?).
7. Autosave drafts? Behaviour when leaving the editor without saving.

### Images
8. Image search provider (e.g. Unsplash, Pexels, Openverse, others): ToS, attribution requirements, rate limits. **[Phase 7]**
9. API key handling: a key inside the APK can be extracted. Use a keyless provider, accept the risk, or let the user paste their own key? **[Phase 7]**
10. In-app images: curated bundled set vs downloaded pack vs none for v1? Source and licence.
11. Default covers: how many, what style, who designs them.
12. Max stored image size/resolution (re-encoding strips EXIF/GPS; proposed: always re-encode).
13. Encrypt image files at rest, or rely on Android file-based encryption + private storage?

### Entry view
14. Gradient colour: auto-extracted from image (Palette), user-chosen, or auto with override?
15. Quotes in the header: from where (user highlights from the entry text, user-typed, bundled)?

### Search
16. Which filters for v1 (date range, folder, pinned, has image, others)?

### Security
17. App lock: biometric only, PIN only, or biometric with PIN fallback? Device credential or an app-specific PIN?
18. Lock timeout after backgrounding (immediate, 30 s, 1 min, user setting?).
19. Bind the Keystore key to user authentication when lock is on? Stronger, but the key is invalidated if biometrics change.
20. Backup password rules (minimum length?) and any "remember to back up" reminder.
21. Import mode: replace everything vs merge (and how to handle duplicates).
22. Dependency vulnerability check: Dependabot (fits since code is on GitHub) and/or OSV-Scanner locally?
23. Block screenshots always, or only with lock on (current: only with lock on)?

### Technical
24. Image loading: Coil (core only, no network module) vs a small in-house loader. **[Phase 2]**
25. Build release APKs locally only, or in GitHub Actions (needs keystore in repo secrets)?
26. Instrumented tests on the phone only, or also an emulator? Any CI?
27. Gradle dependency verification (`verification-metadata.xml`): enable at the end of Phase 1, once Room/SQLCipher/DataStore are in and the set is stable?
