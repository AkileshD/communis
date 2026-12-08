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
| 39 | 2026-12-08 | Phase 1 libraries (owner approved in chat): Room 2.8.5 (runtime, ktx, compiler via KSP, testing, Gradle plugin for schema export), SQLCipher `net.zetetic:sqlcipher-android` 4.21.0, DataStore Preferences 1.3.0, kotlinx-coroutines-android 1.11.0 (explicit, so app and `kotlinx-coroutines-test` agree; it was 1.9.0 transitively). Tests: JUnit 4.13.2, kotlinx-coroutines-test 1.11.0, androidx.test core 1.7.0 / runner 1.7.0 / ext-junit 1.3.0 | Latest stable on 2026-12-08, exact pins. No vulnerability scan was run (tool still open, #22) |
| 40 | 2026-12-08 | Room 2.8.x, not Room 3 (`androidx.room3` 3.0.3) | Room 3 is a new artifact group built around `SQLiteDriver`; SQLCipher plugs into Room through `SupportOpenHelperFactory` (Room 2's open-helper API), which we have now tested. Revisit when SQLCipher ships a supported Room 3 driver |
| 41 | 2026-12-08 | SQLCipher gets the DB key as a raw key (`x'<hex>'`), skipping SQLCipher's PBKDF2 | The key is already 256 random bits, so a KDF adds nothing except about 0.3 to 1 s on every cold start |
| 42 | 2026-12-08 | Key in memory: our own copies (unwrapped bytes, hex buffer) are zeroed right away. SQLCipher keeps the passphrase while the DB is open, because its connection pool opens connections later. That copy is zeroed on `close()`. The key is fetched lazily on the first real open (on Room's background executor), not when Hilt builds the DB | SQLCipher needs the passphrase after the first open, so ARCHITECTURE.md's "open DB, zero the byte array" can't hold literally. ARCHITECTURE.md updated with the owner's OK (#56) |
| 43 | 2026-12-08 | Wrapped DB key stored in `noBackupFilesDir/communis_db.key`, strict format `CMK` v1 (magic, version, 12-byte IV, 48-byte ciphertext), written atomically (`AtomicFile`). Keystore alias `communis_db_kek`, AES-256-GCM, StrongBox if available, else TEE | App-private storage that is also excluded from backup. Strict format means a corrupt file is rejected, never guessed at |
| 44 | 2026-12-08 | Key problems (`DatabaseKeyException`: key file missing while the DB exists, file unreadable, Keystore key missing or invalidated) never delete or replace the DB or the key file. They surface as typed errors | Losing data must be the user's choice (restore from backup). UI decided in #55 |
| 45 | 2026-12-08 | FTS4 uses the `unicode61` tokenizer. User queries are sanitised to lower-case prefix terms over letters and digits only, ANDed, at most 16 terms of up to 64 chars | Diacritic-insensitive matching ("amelie" finds "Amélie"). Neutralises FTS operators and syntax errors |
| 46 | 2026-12-08 | `entries.coverImageId` has an FK to `image_refs` (ON DELETE SET NULL). When an entry is deleted or its cover changes, the image ref is removed in the same transaction if nothing else uses it, and its id is returned so the image file store (Phase 2) can delete the file | ARCHITECTURE.md: deleting an entry must also delete its unreferenced image files |
| 47 | 2026-12-08 | ~~Folder names trimmed, not blank, no uniqueness~~ → superseded by #52. Folder names are trimmed and must not be blank. No uniqueness constraint yet. New folders go last (`sortOrder` = max + 1) | Uniqueness and case rules are open (#28). Adding a constraint later is a simple migration |
| 48 | 2026-12-08 | Repositories offer both sort orders (`EntrySort.EXPERIENCED_ON`, `CREATED_AT`). Callers must choose | Home sort is still open (#1). Nothing was picked silently |
| 49 | 2026-12-08 | DataStore holds `AppPreferences` with only the two decided flags (app lock off #7, image search off #16). Read errors are not swallowed into defaults | Falling back to "lock off" on a read error would be unsafe |
| 50 | 2026-12-08 | `checkDependencyPins` now flags only `prefer`/`strictly`/`require`/`reject` keys | The old substring check flagged the artifact name `datastore-preferences` |
| 51 | 2026-12-08 | Instrumented tests this session ran on the `Medium_Phone_API_37.0` emulator (headless) | Phone not connected. Nothing has run on API 26 (Android 8) yet; no system image downloaded |
| 52 | 2026-12-08 | Folder names: trimmed, 1–50 characters (counted as Unicode code points), unique ignoring case. Enforced by a unique `nameKey` column (NFC-normalised, lower-cased) plus repository checks returning `TooLong` / `DuplicateName`. Added to schema v1 in place, without a migration | Owner chose the suggestion (answers open #28). v1 had never been created on any device, so no data could be lost; from now on every schema change gets a migration |
| 53 | 2026-12-08 | Release APKs ship `arm64-v8a` only (`abiFilters`); debug keeps every ABI. Lint `ChromeOsAbiSupport` off | Owner chose the suggestion (answers open #29). Release APK ≈ 8.9 MB → ≈ 3.2 MB. Virtually all current phones are arm64 |
| 54 | 2026-12-08 | Gradle dependency verification on: `gradle/verification-metadata.xml` with SHA-256 for every artifact (478 components); signatures not checked; `-sources`/`-javadoc` jars trusted (IDE only). Regenerate after any dependency change with `./gradlew --write-verification-metadata sha256 check assembleDebug assembleRelease assembleDebugAndroidTest` and review the diff | Owner said yes (answers open #27). Verified: a wrong SQLCipher hash fails the build |
| 55 | 2026-12-08 | If the DB key can't be recovered, the app explains what happened and offers **restore from a backup file** only. No "start fresh" button; the unreadable DB is never deleted by the app | Owner's choice (answers open #30). Consequence: with no backup, the user can't make a new journal inside the app; they'd have to clear app data in Android settings. Screen is built with backup (Phase 5) or when the UI first opens the DB (Phase 2) |
| 56 | 2026-12-08 | ARCHITECTURE.md → Encryption step 4 reworded to match #42; key-loss and folder-name rules added there too | Owner said yes (answers open #31) |
| 57 | 2026-12-08 | Bottom bar: Home · Search · (+) · Archive · Profile. Settings live inside Profile | Owner's decision (answers part of open #3) |
| 58 | 2026-12-08 | Home layout: wordmark + avatar header; Recent row of large cards (≈35–40% screen height, last 10, ends in "See all"); Pinned row only when something is pinned; All entries strip of tiny thumbnails; Keep writing pop-up only when a draft exists | Owner's decision. Replaces the "storyboard grid/masonry" open question |
| 59 | 2026-12-08 | Archive tab: Pinned, Folders, On this day (same day-of-month in past months/years) | Owner's decision |
| 60 | 2026-12-08 | Pinned is the one "favourite" concept; no separate favourite flag | Owner's decision. The existing `pinned`/`pinnedAt` columns cover it; no schema change |
| 61 | 2026-12-08 | Drafts: unfinished entries autosave to a separate `drafts` table (schema v2, tested migration 1→2), not a flag on `entries` | Owner asked for autosaved drafts (answers open #7). A separate table keeps drafts out of lists, FTS and search with no filtering everywhere, and supports drafts of edits to an existing entry (`entryId`, unique) |
| 62 | 2026-12-08 | Home sort: "experienced on" desc, then created desc (`EntrySort.EXPERIENCED_ON`) | Owner's decision (answers open #1) |
| 63 | 2026-12-08 | Default cover: palette-based textured gradient with the title in the display face, drawn at render time from a curated palette chosen deterministically per entry (`defaultCoverKey`). DESIGN.md anti-goal reworded from "generated imagery" to "generic placeholder imagery" | Owner's decision (answers open #11). No bundled art needed; looks designed, not like a placeholder |
| 64 | 2026-12-08 | Imported images: bounded decode, downscale to ≤ 2560 px long edge, EXIF orientation applied, re-encode JPEG q90 (alpha flattened), all metadata dropped. Thumbnails decoded on the fly by the image loader; no disk thumbnail cache | Owner's size choice (answers open #12). JPEG q90 is visually lossless for covers and decodes everywhere back to API 26 |
| 65 | 2026-12-08 | Image loader: Coil 3 `io.coil-kt.coil3:coil-compose` **3.7.0** (exact pin), no `coil-network-*` artifact (banned by the build checks). Fallback 3.6.3 if Coil 3.7.0's Kotlin stdlib 2.5.0 conflicts with our Kotlin 2.4.21/Hilt toolchain (#34) | Owner prefers Coil (answers open #24). Latest stable on 2026-12-08; core has no network code; Compose-native, sized decoding and memory cache save writing our own loader |
| 66 | 2026-12-08 | Vulnerability scan: OSV-Scanner 2.7.1 (Homebrew, on the Mac, not a project dependency) over `gradle/verification-metadata.xml`, which lists every resolved artifact incl. transitive ones. Run before adding/upgrading dependencies and before each release; findings recorded here | Answers open #22. Works offline-first projects with no CI; uses the file we already maintain. Dependabot would need dependency-graph submission from CI to see transitive deps |
| 67 | 2026-12-08 | Phase split: Phase 2 ships the five-item bar with Archive and Profile as shells (Profile keeps the Settings entry point), the See all list and the key-loss screen; Archive contents (Pinned, Folders, On this day) land in Phase 3 with pinning and folders | Archive's sections depend on Phase 3 features. Home's Pinned row is built in Phase 2 but stays hidden until pinning exists |
| 68 | 2026-12-08 | Entry view surround (**provisional**): accent colour computed in-house at import from the downscaled bitmap (dominant colour from a small sample, no Palette library) and stored in `accentColor`; default-cover entries use their palette | Phase 2 needs a surround while open #14 (user override) stays open; avoids a new dependency |

## Open questions
Tags: **[P0]** blocks Phase 0 scaffold, **[P1]** blocks storage core, others can wait for their phase.

### Product
1. ~~Home sort~~ → #62. Still open: show the created date anywhere?
2. Delete: immediate with undo snackbar, or a trash with restore?
3. Profile screen contents besides Settings (#57): name/avatar, stats? What the Home avatar shows meanwhile.
4. Categories/tags: ever? If so, free tags or fixed types?
5. Inline images inside entry body?

### Editor
6. Confirm the provisional formatting set after trying it (add headings? dividers?).
7. ~~Autosave drafts~~ → #61. Still open: include drafts in backups (Phase 5)?

### Images
8. Image search provider (e.g. Unsplash, Pexels, Openverse, others): ToS, attribution requirements, rate limits. **[Phase 7]**
9. API key handling: a key inside the APK can be extracted. Use a keyless provider, accept the risk, or let the user paste their own key? **[Phase 7]**
10. In-app images: curated bundled set vs downloaded pack vs none for v1? Source and licence.
11. ~~Default cover style~~ → #63. Still open: final palettes and texture after trying them.
12. ~~Max image size~~ → #64.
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
22. ~~Vulnerability check tool~~ → #66.
23. Block screenshots always, or only with lock on (current: only with lock on)?

### Technical
24. ~~Image loader~~ → #65.
25. Build release APKs locally only, or in GitHub Actions (needs keystore in repo secrets)?
26. Instrumented tests on the phone only, or also an emulator? Any CI?
32. On this day: entries dated the 29th–31st in months without that day: skip (proposed) or show on the month's last day?
