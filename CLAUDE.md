# CLAUDE.md — rules for coding agents

## 0. Start of every session (mandatory, in this order)
Before writing code, running commands or answering questions about the project, read **all** of these files completely, in this order:

1. `CLAUDE.md` (this file)
2. `PLAN.md`
3. `ARCHITECTURE.md`
4. `DESIGN.md`
5. `DECISIONS.md`
6. `STATE.md`

Then continue from the **Next** section of `STATE.md`. Do not start unrelated work. If a task conflicts with these files, stop and ask the user.

## 1. End of every session (mandatory)
- Update `STATE.md`: what was done, what is in progress, what is next, any new blockers.
- Add any decision you made (or the user made) to `DECISIONS.md` with the reason.
- If you hit a question these docs don't answer, add it to the **Open questions** section of `DECISIONS.md` instead of guessing.
- Only edit `PLAN.md`, `ARCHITECTURE.md` or `DESIGN.md` when the user agreed to the change.

## 2. Project in one line
communis: a private, offline-first Android journal for thoughts about any media or experience. No accounts, no cloud, no ratings, no social features. See `PLAN.md`.

## 3. Stack (decided)
- Kotlin, Jetpack Compose, Material 3 (heavily customised theme, see `DESIGN.md`)
- Room on SQLCipher (encrypted DB), DataStore for preferences
- Coroutines + Flow for async; no RxJava
- Gradle Kotlin DSL with a version catalog (`gradle/libs.versions.toml`)
- Dev: macOS + Android Studio; testing on a real phone over USB
- Hilt for DI (KSP, not kapt), type-safe Navigation Compose, single `:app` module with feature packages
- minSdk 26; targetSdk = latest stable API at scaffold time, compileSdk the same (record the number in `DECISIONS.md`)
- applicationId and root package: `io.github.akileshd.communis`
- Distribution: sideload on the owner's phone + signed APKs on GitHub Releases. No Play Store.
- Open: image loader. See `DECISIONS.md`.

## 4. Code conventions
- Package by feature, layered inside (`ui` / `domain` / `data`), per `ARCHITECTURE.md`.
- Unidirectional data flow: ViewModel exposes one immutable `UiState` via `StateFlow`; UI sends events. No business logic in composables.
- Composables are stateless where possible; hoist state. Every screen has a `@Preview` with fake data.
- Repositories are the only callers of DAOs. ViewModels never touch Room, files or crypto directly.
- No `!!` in production code. No `GlobalScope`. Inject dispatchers so they can be swapped in tests.
- Strings in `strings.xml`, colours/typography/shapes only from the theme. No hard-coded colours or dp values outside the design tokens.
- Explicit nullability and sealed types for results/errors; no swallowed exceptions.
- Small, focused commits with clear messages. Don't mix refactors with features.
- Tests: unit tests for domain logic, repository and backup (import/export/validation) code; Room DAO tests on device/instrumented. Crypto and import paths must have tests before they are considered done.

## 5. Security rules (non-negotiable)
- **No network while image search is parked.** In-app image search is parked (`DECISIONS.md` #109): the app declares **no `INTERNET`** permission, and the build check fails if it appears. If the owner ever decides yes, `INTERNET` comes with image search and the only code allowed to open a connection is `core/network/imagesearch` (rules in `ARCHITECTURE.md` → Network). It is off by default, enabled by the user in Settings, sends only the search query, and talks only to allowlisted HTTPS hosts. Never add any other network call, and never add analytics, crash reporters, ads, telemetry, or any SDK that phones home. Every other part of the app must work fully offline.
- Database: SQLCipher, key handled as described in `ARCHITECTURE.md` (random DB key wrapped by an Android Keystore key). Never log, hard-code or persist the raw key unwrapped.
- Images and all user data live in app-private storage (`filesDir`), never in shared storage.
- Manifest: `android:allowBackup="false"`, `android:dataExtractionRules` and `android:fullBackupContent` that exclude everything. `exported=false` on every component except the launcher activity and the share activity (`ShareReceiverActivity`, one `ACTION_SEND` filter with `image/*` and `audio/*`: it receives one image or one audio file; rules in `ARCHITECTURE.md` → Share target).
- Pick images with the system Photo Picker / SAF. Do not request storage or media permissions. The only runtime permission is `RECORD_AUDIO` for voice notes (DECISIONS #122), asked only on the first tap of record. The manifest's permission allowlist is exactly `RECORD_AUDIO` + `USE_BIOMETRIC` (install-time, for the app lock, DECISIONS #183) + AndroidX's signature permission (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`). Never declare `CAMERA`: photos come from the system camera app (`ACTION_IMAGE_CAPTURE`).
- The one allowed content provider is the camera `FileProvider` (DECISIONS #141): `exported=false`, `grantUriPermissions=true`, its paths file allows only `cacheDir/camera/`. No other provider, and the build check fails if one appears.
- Backups are encrypted (see `ARCHITECTURE.md`). Treat every imported file as hostile: validate size limits, entry counts, paths (no zip-slip, no absolute paths, no `..`), MIME/magic bytes, schema version, and decode images safely with size bounds.
- `FLAG_SECURE` on all windows while app lock is enabled. Hide content in the recents screen when locked.
- No user content in logs. Release builds strip `Log` calls via R8 rules.
- Release builds: R8 enabled (minify + shrink resources), `debuggable=false`.
- Never use `WebView`, dynamic code loading, reflection-based serialisation of untrusted input, or `Runtime.exec`.
- Use `kotlinx.serialization` (or another explicitly approved, non-reflective parser) for backup JSON.
- If you're unsure whether something is safe, stop and ask.

## 6. Dependency hygiene
- Every dependency and plugin is declared in `gradle/libs.versions.toml` with an **exact pinned version**. No `+`, no ranges, no `latest.release`.
- Prefer AndroidX/Jetpack and the Kotlin standard libraries. Adding any new library requires: a reason in `DECISIONS.md`, a check that the platform/AndroidX can't do it, and the user's OK.
- No libraries for trivial things (date formatting, simple utils, a single icon).
- Use Compose BOM for Compose artifact versions.
- Run the dependency vulnerability check (tool is an open question in `DECISIONS.md`) before adding or upgrading dependencies; record upgrades in `DECISIONS.md`.
- Enable Gradle dependency verification (`verification-metadata.xml`) once the dependency set is stable.

## 7. Do
- Read the docs first; follow `STATE.md`.
- Keep changes small and buildable; the app should compile and run after every session.
- Write tests for logic, crypto and import code.
- Ask when a requirement is ambiguous or marked as an open question.
- Keep the UI faithful to `DESIGN.md`; propose, don't improvise, new visual patterns.

## 8. Don't
- Don't invent answers to open questions; record them.
- Don't add network access outside the image-search package, new permissions, or SDKs without approval.
- Don't add ratings, reviews, sharing, social or cloud features. "No sharing" means nothing is shared **out** of communis; **receiving** an image from another app (share sheet, paste) is allowed (`DECISIONS.md` #108).
- Don't use default Material 3 look unchanged (default purple, stock components with no styling).
- Don't scaffold features that aren't in the current phase of `PLAN.md`.
- Don't delete or rewrite user data migrations; every Room schema change gets a tested migration (export schemas to `app/schemas/`).
- Don't commit secrets, keystores, `keystore.properties`, API keys or signing configs. The release keystore stays on the owner's Mac only (see `ARCHITECTURE.md` → Release signing).
