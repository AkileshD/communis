# ARCHITECTURE.md — structure, data, storage, security

## Modules
**Single `:app` module** with clear packages (decided). Split into Gradle modules only if build time or boundaries clearly need it, and record why.

```
io.github.akileshd.communis     // applicationId + root package
├─ app/            MainActivity, Application, navigation graph, lock gate
├─ core/
│  ├─ designsystem/  theme, tokens, typography, shared components
│  ├─ database/      Room DB, DAOs, entities, migrations, SQLCipher factory
│  ├─ crypto/        Keystore wrapper, DB key manager, backup cipher
│  ├─ storage/       image file store (app-private), default covers
│  │  ├─ audio/       AppAudioStore: audio files (app-private), shared-audio import, transcode, validate (#123, #124)
│  │  ├─ drawing/     strokes file codec (CMDR), DrawingStore: strokes files in filesDir/drawings (#142)
│  │  └─ camera/      CameraFiles: temp capture files in cacheDir/camera + the FileProvider (#141)
│  ├─ datastore/     preferences (lock, theme, voice notes, backup date, update check state, etc.)
│  ├─ network/
│  │  ├─ update/       UpdateChecker: the ONLY code allowed to open a connection (#202, #206); pure version, schedule and parse rules beside it
│  │  └─ imagesearch/  (parked, not created; DECISIONS #109)
│  └─ common/        result types, dispatchers, time utils
├─ feature/
│  ├─ home/          Home (Recent, Pinned, Keep writing), See all list
│  ├─ archive/       Archive tab: letters that opened, Pinned, Folders, On this day, Looking back (year in covers, shuffle, then and now; #156–159), Letters (#160)
│  ├─ editor/        create/edit entry, draft autosave, save flow, image choice
│  │  └─ images/      inline images in the editor: add sheet, layout chip row, caption, move/remove (#136–138)
│  ├─ voice/         recorder, player, waveform, markers UI, voice block (Round 1, #122–126)
│  ├─ entry/         entry detail view
│  ├─ search/        FTS search + filters
│  ├─ share/         ShareReceiverActivity, share-intent rules, PendingShareHolder (share into communis)
│  ├─ folders/       folder list/detail, add-to-folder sheet
│  ├─ profile/       profile + settings (Settings lives inside Profile)
│  ├─ backup/        export/import UI and use cases
│  │  └─ auto/        automatic backups (#235–#240): data/ (folder via DocumentsContract, keyring, blobs, snapshot writer/reader, scheduler, pre-update copy), domain/ (pure rules: downscale, ceiling, rotation, schedule, fingerprint), ui/
│  ├─ diary/         Diary screen, manage sheet, diary rows, Add to diary sheet (#233, #234)
│  ├─ lock/          app lock (the phone's own screen lock, #183)
│  ├─ keyloss/       shown when the DB key can't be recovered (#55)
│  ├─ updates/       the update question, update prompt, What's new sheet, Settings → Updates (#207, #208)
│  ├─ about/         About and open-source licences (#209)
│  ├─ drawing/       full-screen drawing screen, shown inside the editor's destination: pointer input + Canvas, tools, undo/redo, save (#142, #143, #150); the maths is in domain/drawing, the renderer in core/storage/drawing
│  ├─ quotecard/     full-screen quote card, three variants (#144)
│  ├─ export/        PDF of one entry: dialog, page flow, PdfDocument writer (#161)
│  └─ (R4, #166–176) the Details row lives in editor/details/ (row, stamps, moment field, link sheet); the rules (stamp codec, moment parser, thread rules, summary) in domain/details/
└─ domain/          models + use cases shared across features
```
Each feature: `ui/` (screens, ViewModel, UiState), `domain/` only if logic is feature-specific, `data/` via shared repositories.

## Data model (draft)
```
Entry
  id: String (PK, UUID v4)          // decided: safe backup import/merge
  title: String?                    // optional (provisional); UI falls back to first line of body
  body: String                      // Markdown subset (provisional), see Editor below
  bodyPlain: String                 // markup stripped, for FTS
  coverImageId: String?             // null = default cover
  defaultCoverKey: String?          // which default cover was assigned, so it stays stable
  accentColor: Int?                 // for entry view gradient; source open question
  experiencedOn: LocalDate          // editable by user; defaults to today
  createdAt: Instant                // set once, not editable
  updatedAt: Instant
  pinned: Boolean                   // the only "favourite" concept; no separate flag
  pinnedAt: Instant?                // order of pinned items
  opensOn: LocalDate?               // v6 (migration 5→6, tested): a letter to later; left out of every list but search until that date (#160)
  letterReadAt: Instant?            // v6: first opened on or after opensOn; it leaves the top of Archive after that day
  stamps: String?                   // v7 (migration 6→7, tested; #166, #173): the stamp list, encoded by StampCodec
  threadId: String?                 // v7, indexed: entries with the same id are one thread (#167)
  favouriteMomentSec: Int?          // v7: whole seconds (#168)
  favouriteMomentNote: String?      // v7: ≤ 80 characters, one line
  experience: FIRST | AGAIN | null  // v7, stored by name (#169)
  unfinished: Boolean               // v7, not null, default false (#170)
  detailsPlain: String?             // v7: stamp words + moment note, one per line, for FTS only (#174)
  diaryId: String?                  // v8 (#233): FK diaries SET NULL, indexed; at most one diary; never indexed for FTS

Draft                               // schema v2 (migration 1→2, tested); v3 adds the cover (migration 2→3, tested)
  id: String (UUID)
  entryId: String?                  // null = new entry; else unsaved edits to that entry (FK CASCADE, unique)
  title: String?
  body: String
  experiencedOn: LocalDate
  coverImageId: String?             // v3: a cover chosen before saving (share, paste, web); FK image_refs SET NULL
  coverAccentColor: Int?            // v3: its accent, computed at import
  opensOn: LocalDate?               // v6: the letter's date, kept while writing
  stamps, favouriteMomentSec, favouriteMomentNote, experience, unfinished   // v7: the marks, as on Entry
  linkToEntryId: String?            // v7: a new entry's chosen link, made on save (FK entries SET NULL, #167, #175)
  inComfortPile: Boolean            // v7: a new entry's Comfort pile switch, applied on save (#175)
  diaryId: String?                  // v8: the diary being chosen, FK diaries SET NULL; save applies it in the entry's transaction
  createdAt, updatedAt: Instant

Folder
  id: String (UUID), name (trimmed, 1–50 characters), nameKey (NFC + lower-case name, unique: names can't repeat ignoring case), createdAt, sortOrder
  builtIn: String?                  // v7, unique: "COMFORT" marks the Comfort pile (#171); null for user folders

Diary                               // schema v8 (migration 7→8, tested; #233)
  id: String (UUID), name (trimmed, 1–30 characters), nameKey (NFC + lower-case, unique), createdAt, sortOrder
  builtIn: String?                  // unique: ANIME_MANGA | MOVIES | TV | BOOKS; null for the user's own
  hidden: Boolean                   // not null, default false; only built-ins can be hidden; entries keep diaryId

EntryFolderCrossRef (entryId, folderId)   // many-to-many (decided); composite PK, FKs with CASCADE delete, index on folderId

ImageRef
  id: String (UUID; also the file name)
  source: DEVICE | IN_APP | SEARCH | CAMERA | DRAWING   // v5 adds CAMERA, DRAWING (stored by name, no migration needed)
  width, height: Int                // original aspect ratio for entry view
  mimeType, byteSize
  createdAt

EntryFts (FTS4, contentEntity = Entry: title, bodyPlain, detailsPlain)   // FTS4 decided; Room-native; detailsPlain added in v7 (#174)

AudioRef                            // schema v4 (migration 3→4, tested); DECISIONS #122–126
  id: String (UUID; also the file name in filesDir/audio)
  mimeType: String                  // always "audio/mp4" (AAC-LC mono in .m4a, #123)
  byteSize: Long
  durationMs: Long
  waveform: ByteArray               // ≤ 128 amplitude buckets (0–255), for drawing without decoding
  source: RECORDED | SHARED
  createdAt: Instant

VoiceMarker
  id: String (UUID)
  audioId: String                   // FK audio_refs CASCADE (markers die with their audio)
  positionMs: Long
  label: String?                    // ≤ 80 characters, editable; searchable via bodyPlain
  createdAt: Instant

EntryAudioCrossRef (entryId, audioId)   // PK both; entryId FK entries CASCADE; audioId FK audio_refs RESTRICT
DraftAudioCrossRef (draftId, audioId)   // PK both; draftId FK drafts CASCADE;  audioId FK audio_refs RESTRICT

EntryImageCrossRef (entryId, imageId)   // schema v5 (migration 4→5, tested); PK both; entryId FK entries CASCADE; imageId FK image_refs RESTRICT (#139)
DraftImageCrossRef (draftId, imageId)   // PK both; draftId FK drafts CASCADE; imageId FK image_refs RESTRICT

DrawingRef                          // schema v5, table `drawings` (#142)
  id: String (UUID; also the strokes file name in filesDir/drawings)
  baseImageId: String?              // FK image_refs RESTRICT: the untouched original (inline photo or cover); null = blank page
  renderImageId: String             // FK image_refs RESTRICT: the flattened render (source DRAWING), replaced on every edit
  aspectRatio: Float                // width / height of the page
  strokesFile: String               // the file's name; always the id
  strokeCount: Int
  createdAt, updatedAt: Instant
```
- **Body tokens (#126, #136):** a voice note sits in the Markdown body as a line of its own, exactly `[[voice:<uuid>]]`. An inline image is a line of its own, `[[image:<uuid>|<layout>|<caption>]]`: layout one of `auto`, `full`, `pair`, `wrap-left`, `wrap-right`, `inset`, `scrap` (unknown → `auto`); caption optional, ≤ 140 characters, percent-escaped (`%`, `|`, `]`, CR/LF) by one codec (`BodyTokens`). A drawing in the body is an image token whose id is the **drawing id**; it renders the drawing's current render. Tokens with unknown ids render as nothing; `PlainText` drops token lines. ~~Round 2 adds `[[image:<uuid>|<layout>]]`.~~
- **Image groups (#136):** consecutive `pair` tokens group: 2 make a pair, 3 a strip, a 4th starts a new group. `auto` is resolved at render time by the pure `LayoutResolver` (#137).
- **Cross-refs, not body parsing, decide ownership.** Every entry or draft write parses its body's tokens (`BodyTokens`) and replaces that row's cross-refs **in the same transaction**. `audioId` uses **RESTRICT**: the sweep only deletes audio no cross-ref names, and if a bug ever tried to delete audio still in use the write fails instead of silently unlinking it. Entry/draft deletion cascades to their cross-refs, which leaves the audio for the sweep (after the undo window, #100).
- **`bodyPlain` = `PlainText(body)`, then the labels of every marker on the body's voice notes (in token order, one per line), then the image captions (in token order, one per line, #136).** Recomputed on every entry save and whenever a marker label changes, so FTS finds labels and captions.
- **Image ownership (#139):** the image cross-refs name every image the body uses: inline images directly, and for a drawing token its render and base. Covers are owned by `coverImageId`. An image ref is deleted only when no cover, no image cross-ref and no drawing (render or base) names it. Deleting an entry cascades its cross-refs; its images, drawings and strokes files are removed after the undo window (#100).
- **Stamps (#166, #176):** `StampCodec` v1 writes `s1:` then items joined by `|`: `f:<KEY>` for a fixed stamp (MOVED, LAUGHED, CRIED, COMFORTING, UNSETTLING, BEAUTIFUL, SLOW_BURN, STAYED) or `c:<word>` for the user's own word, with `%`, `|`, CR and LF percent-escaped. Reading never throws: another version or a broken item gives nothing, unknown keys are dropped, words are re-checked (trimmed, 1–24 characters, one line), a word equal to a fixed stamp's becomes it, then duplicates (ignoring case) and anything past 5 go. An empty list is stored as NULL.
- **FTS text (#174) = `title` + `bodyPlain` + `detailsPlain`.** `bodyPlain` is the plain body + marker labels + captions (above); `detailsPlain` is the entry's stamp words (fixed stamps by their English word) and its favourite moment note, one per line, NULL when there are none. Both are computed by `BodyIndexing` on every entry save. **The word count counts `bodyPlain` only**, so stamps and the note never change it (marker labels and captions still count, #133).
- **Threads (#167, #175, #176):** a thread is the set of entries sharing `threadId`. One pure function, `ThreadRules`, takes the current thread ids of the entries involved and returns the new ones; the repository applies them in one transaction. **Link** A→B: refused for A = B; already together → nothing; else every entry of A's and B's threads (and A, B) gets B's thread id, or A's, or a new UUID, in that order (two threads merge). **Unlink** A: A's id is cleared; if one entry is left, its id is cleared too. **Delete** A (the commit after the #100 undo window): same as unlink, in the delete's transaction. **Draft link:** a new entry's draft keeps `linkToEntryId`; `create` makes the link in the same transaction and drops it quietly if the target is gone (the FK has already set it NULL if it was deleted). A saved entry links and unlinks at once. `observeThread(entryId)` follows the entry's `threadId` and emits light projections ordered `experiencedOn`, `createdAt`, `id` ascending; waiting letters other than the entry itself are left out.
- **Comfort pile (#171, #176):** `ComfortPile.ensure(db)` (plain SQL) runs in `MIGRATION_6_7` and on every database open: if no folder has `builtIn = 'COMFORT'`, it marks the folder whose `nameKey` is `comfort pile`, or inserts one (name "Comfort pile", first in `sortOrder`). Folder queries order `builtIn IS NULL`, then `sortOrder`, so it is first everywhere. `FolderRepository.rename`/`delete` refuse it with a typed `BuiltIn` result.
- **Diaries (#233):** `Diaries.ensure(db)` (plain SQL) runs in `MIGRATION_7_8` and on every open, inserting any missing built-in (Anime & Manga, Movies, TV, Books). At most 12 diaries counting hidden ones; built-ins refuse rename/delete (`BuiltIn`); deleting a user diary sets its entries' and drafts' `diaryId` NULL by the FK. The diary travels inside `EntryDetails` (`diaryId`) with the other marks (#240 b). `diaryRows(diaryId)` emits light projections (id, title or first line, dates, cover fields, mark fields, has voice, in thread, in Comfort pile) sorted `experiencedOn` desc, `createdAt` desc, without waiting letters. **Others (#245)** is not a row in `diaries`: `diaryRows(null)` returns the entries whose `diaryId` is NULL, and the screen adds it as the last tab. The name is reserved (`DiaryName`).
- "Experienced on" (`experiencedOn`) is what the user sees and sorts by; `createdAt` is audit-only. **Home sort: `experiencedOn` desc, then `createdAt` desc** (decided).
- **Drafts** live in their own table, not as a flag on `Entry`, so lists, FTS and search never see them. The editor autosaves (debounced, and when leaving or backgrounding); a blank draft is not stored. Saving writes the entry and deletes its draft in one transaction; "Discard" deletes the draft. Home's "Keep writing" resumes the most recently updated draft. ~~Drafts in backups: open (Phase 5).~~ → Drafts are in backups (#188).
- **Waiting letters (#160):** every list query takes today's local date and leaves out `opensOn > today`; the repository reads the date each time a list starts being observed. Only `search`, `getEntry`/`observeEntry` and the letters queries see them.
- **On this day** (Archive): entries whose `experiencedOn` has today's day-of-month in an earlier month or year (day 29–31 in shorter months: open #32, proposed "skip").
- Delete: hard delete vs soft delete with undo/trash is open. Deleting an entry must also delete its unreferenced image files.
- Dates stored as epoch values via TypeConverters; time zone handling: `experiencedOn` is a local date, no zone.

## Editor (provisional)
- Optional title, body, "experienced on" date chip.
- Formatting: bold, italic, block quote, bulleted list. Stored as a small Markdown subset; anything else is plain text.
- FTS indexes a plain-text copy with markup stripped (`bodyPlain` column or strip at index time).
- Built on `BasicTextField` + `AnnotatedString`/`TextFieldState`; no editor library unless approved.

## Storage
- **DB:** Room over SQLCipher (`net.zetetic:sqlcipher-android` + its `SupportOpenHelperFactory`). Phase 1 includes a test proving FTS4 queries work on the encrypted DB.
- **Preferences:** DataStore (Preferences). Nothing sensitive in plain DataStore. ~~PIN material stored only as a salted slow hash~~ → there is no app PIN (#183); DataStore holds only the lock switch, Lock after and the last-backup time.
- **Everything is app-private except automatic backups** (#226, #235): encrypted snapshots and blobs written only into the folder the user picked with `ACTION_OPEN_DOCUMENT_TREE`, through `DocumentsContract`; never in plain, never to the network.
- **Images:** on pick, decoded with bounds (`ImageDecoder` on 28+, `BitmapFactory` with `inSampleSize` on 26–27), **downscaled to at most 2560 px on the long edge**, EXIF orientation applied, then **re-encoded** (JPEG, quality 90; alpha flattened) into `filesDir/images/<uuid>`. Re-encoding drops all metadata (EXIF, GPS, XMP). Inputs over a byte/pixel limit are rejected. Written to a temp file, then renamed.
- **Image loading:** Coil 3 (`coil-compose`) only, **no Coil network module**. Thumbnails are decoded on the fly at the requested size (Coil memory cache only; nothing written to `cacheDir`).
- Whether image files are encrypted at rest (beyond Android's file-based encryption) is an open question; DB is encrypted either way.
- **Audio (#123, #124):** every stored file is AAC-LC, mono, 44.1 kHz in an MPEG-4 (.m4a) container, in `filesDir/audio/<uuid>`, written to a temp file in `cacheDir/import` and renamed into place. **Recorded:** `MediaRecorder` (MIC, MPEG_4/AAC, 1 channel, 44.1 kHz, 64 kbps), capped at 5 minutes. **Shared in:** bounded copy (50 MB) → magic-byte sniff (MP4/M4A `ftyp`, MP3 ID3 or frame sync, Ogg, WAV RIFF, AMR, FLAC; anything else refused) → `MediaExtractor` (first audio track only; known duration 0.5 s–30 min; sane sample rate and channels) → `MediaCodec` decode → downmix to mono → `MediaCodec` AAC-LC encode → `MediaMuxer`. No metadata is copied (tags, cover art and location are gone). Progress and cancel; any failure deletes every temp file; the pending file is always deleted. The waveform (≤ 128 buckets) is computed at record or import time and stored on the `AudioRef`. **Orphan sweep** (startup, 1 h grace): audio refs no entry or draft names, their files, stray files in `filesDir/audio`, and leftover temp files.
- **Drawings (#142):** strokes in `filesDir/drawings/<uuid>`, binary `CMDR` v1: magic `CMDR`, u8 version, u8 page (0 paper, 1 night, 2 image; #150), u32 stroke count, then per stroke: u8 tool (0 brush, 1 eraser is never stored: erasing splits strokes), u8 colour index, f32 width (fraction of the page width), u32 point count, then f32 x/y pairs in 0–1. Limits: ≤ 5,000 strokes, ≤ 200,000 points in all, widths 0.001–0.2, every value finite and in range, no trailing bytes; anything else is refused. Written to a temp file then renamed. The flattened render (≤ 2560 px long edge) goes through the image pipeline with source `DRAWING`. Re-editing replaces the render (the old one is swept); the drawing id stays.
- **Camera (#141):** captures go to `cacheDir/camera/<uuid>.jpg` (the only path the `FileProvider` serves), then through the image pipeline with source `CAMERA`; the temp file is deleted on success, cancel, failure, and by the startup sweep (files older than 1 h: a photo taken while our process was dead must survive until the restored editor imports it, #149).
- **Sweep (#99, #139):** also removes drawings no body names (after the grace), their strokes files, stray strokes files, and `cacheDir/camera` leftovers.
- **Default covers:** drawn at render time, no image file: a curated palette (from a small set in `core/designsystem`) chosen deterministically from the entry id and stored in `defaultCoverKey`, a multi-stop gradient, a grain texture (a small tiling noise bitmap generated once from a fixed seed), and the title in the display face. Entry view uses the palette for its surround.

## Encryption
### Database key
1. First launch: generate a random 256-bit DB passphrase (`SecureRandom`).
2. Generate an AES-256-GCM key in **Android Keystore** (StrongBox if available, fall back to TEE). Non-exportable.
3. Encrypt the DB passphrase with the Keystore key; store ciphertext + IV in app-private storage.
4. On first open (lazily, off the main thread): decrypt the key in memory and hand it to SQLCipher as a raw key; zero every copy of our own straight away. SQLCipher keeps its copy while the DB is open (its connection pool opens connections later); that copy is zeroed when the DB is closed. (`DECISIONS.md` #42)
- ~~Should the Keystore key require user authentication when app lock is on?~~ → **No** (#185): the lock is a privacy screen; binding the key would turn a new fingerprint into key loss.
- If the Keystore key is lost/invalidated, the DB is unrecoverable; the only recovery is a backup. The UI must say this clearly and offer **restore from a backup file** as the only action; the app never deletes ~~or replaces~~ the unreadable DB (`DECISIONS.md` #55). Restore (#195) moves it aside first: see Backup → Key-loss restore.

### App lock (#183, #184, #189, #191)
- **What unlocks:** the phone's own screen lock, never an app PIN. API 30+: platform `android.hardware.biometrics.BiometricPrompt`, authenticators `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, title "Unlock communis"; availability from `BiometricManager.canAuthenticate(int)`. API 26–29: `KeyguardManager.createConfirmDeviceCredentialIntent` (PIN/pattern/password), availability from `isDeviceSecure`. No `androidx.biometric`. Permission: `USE_BIOMETRIC` (install-time).
- **Preferences:** `app_lock_enabled` (off by default), `lock_after` (Immediately · 1 min · 5 min, default Immediately). A read error is never "off" (#49): locked, with Try again.
- **State machine:** `LockRules` (pure, tested) decides Locked/Unlocked from: enabled, Lock after, cold start, the `SystemClock.elapsedRealtime()` the app left the foreground, and whether a screen we opened ourselves is in front (and since when). `AppLock` (`@Singleton`) holds the state as a `StateFlow` and is fed by `MainActivity`'s `ON_START`/`ON_STOP`. Cold start → locked when on. Immediately → locked at `ON_STOP`, so no frame of the journal shows on return. 1/5 min → locked at `ON_START` when away ≥ the setting. Not leaving: configuration changes, and up to **5 minutes** in a system screen we opened for a result (Photo Picker, camera, SAF documents, app settings page, mic permission dialog, the confirm-credential screen). "Find on the web" counts as leaving.
- **Gate order:** DB open (key-loss / couldn't open) → lock → app shell. While locked the shell is not composed; a `SaveableStateHolder` keeps its saved state and the ViewModels live on, so unlock returns to the same screen. A pending shared file is routed only by the shell (after unlock).
- **Turning it on/off** needs one successful prompt; Lock after doesn't. It can only be turned on when the phone has a secure screen lock. If the screen lock is removed while on: a message with a button to security settings; the app never turns the lock off by itself.
- **`FLAG_SECURE`** on the window while the lock is on (#189), observed from the preference by one helper in `MainActivity`; dialogs and bottom sheets inherit it (`securePolicy` Inherit). API 33+: `setRecentsScreenshotEnabled(false)` too, so recents shows a blank card. Lock off: screenshots work.

## Backup file format v1 (#192–#198)
- **File:** `communis-YYYY-MM-DD.communis`, MIME `application/octet-stream`. Created via SAF `ACTION_CREATE_DOCUMENT`; imported via `ACTION_OPEN_DOCUMENT`. No storage permission, no provider. Preferences are not backed up.
- **Header** (42 bytes, big-endian, plain but the AAD of every chunk):
  ```
  magic "COMMUNIS" | formatVersion u16 = 1 | kdfId u8 = 1 | iterations u32 | salt 16 | chunkSize u32 | noncePrefix 7
  ```
- **Key:** `PBKDF2WithHmacSHA256`, 256-bit, from a **user backup password** (≥ 10 characters, typed twice, #186; Keystore keys are device-bound and can't restore on another phone). Export: 600,000 iterations, random 16-byte salt. Import refuses iterations outside 100,000–10,000,000 and chunk sizes outside 64 KiB–4 MiB **before** the KDF runs. A lost password means the backup is unrecoverable; the export screen says so plainly.
- **Body:** the payload in `chunkSize` chunks (export 1 MiB), each AES-256-GCM, 128-bit tag, nonce = `noncePrefix` ‖ chunk index u32 ‖ last-chunk flag u8. The last chunk is always flagged (possibly short or empty), so truncation, reordering, a missing last chunk or trailing bytes all fail. `BackupCipher` (`core/crypto`) streams both ways; nothing is ever written in plain. Why chunked: Android's GCM decrypt buffers the whole ciphertext until the tag checks.
- **Payload:** a zip (`java.util.zip`):
  ```
  manifest.json   // formatVersion, appVersion, schemaVersion 7, createdAt, counts, size + sha256 of every other file (first entry)
  journal.json    // entries, drafts, folders (incl. builtIn), entry–folder cross-refs, image refs, audio refs, voice markers, drawings
  images/<uuid>   // image files (JPEG)
  audio/<uuid>    // audio files (#123)
  drawings/<uuid> // strokes files (#142); renders and bases are ordinary images/<uuid>
  ```
  JSON `DEFLATED`, media `STORED`. JSON via kotlinx.serialization with explicit `@Serializable` DTOs in `feature/backup/data` (not the Room entities), `ignoreUnknownKeys = false`. `entries.json` of the draft is now `journal.json`; it carries every v7 column (stamps as their codec string, threadId, favourite moment, experience, unfinished; the drafts' link and Comfort pile choice).
- **Derived data is never read from a file (#193):** `bodyPlain`, `detailsPlain`, the entry/draft audio and image cross-refs and FTS are recomputed by `BodyIndexing` in the commit; export leaves `bodyPlain`/`detailsPlain` out. Image width/height/MIME/size, audio size/duration and drawing stroke counts are recomputed from the files.
- **Export:** one read transaction takes a consistent snapshot of the rows; the `SweepGate` (#198 a) is held for the whole run so no file it names is swept; progress and cancel (cancel deletes the half-written document); success sets `last_backup_at`.
- **Import validation (all mandatory, in this order):**
  - Header: magic, version, KDF id and bounds; then decrypt/authenticate each chunk before its bytes are used. Wrong password and a damaged first chunk both say "That password doesn't open this backup."
  - Limits (#196), counted while reading, never trusted from zip headers: file ≤ 16 GiB, ≤ 200,000 zip entries, ≤ 16 GiB decompressed, `manifest.json` ≤ 32 MiB, `journal.json` ≤ 64 MiB, image ≤ 8 MiB, audio ≤ 20 MiB, strokes ≤ 2 MiB; row counts, title ≤ 1,000 and body ≤ 1,000,000 characters. Free space ≥ the backup's size + 10% up front.
  - Entry names: exactly `manifest.json`, `journal.json`, `images/<uuid>`, `audio/<uuid>`, `drawings/<uuid>`; no `..`, absolute paths, directories or duplicates; every listed file present with matching size and sha256, nothing unlisted.
  - Strict JSON; unknown format or schema versions refused with a clear message; every id a UUID, every reference resolvable.
  - Images: JPEG magic, bounded decode; metadata segments or > 2560 px → re-encoded through the image pipeline, keeping the id (#198 c). Audio: the share path's checks (magic bytes, `MediaExtractor`: one AAC track, mono, duration within limits). Strokes: the strict `CMDR` parser; a drawing whose render or strokes are invalid is refused.
  - Files go to `filesDir/backup-import/` (emptied before every import, deleted at every start), then rename into place inside the commit; one DB transaction; on failure everything rolls back and the temp folder is deleted.
- **Merge (#187, #194):** import always merges; nothing on the phone is overwritten or deleted. `BackupMerge` (pure) turns phone + backup into the rows to insert and the summary the screen shows. Entry ids already on the phone are skipped; folders match by name key (the Comfort pile maps to the phone's); imported entries keep their thread ids and join a thread with the same id, then threads of one are cleared; drafts are added when their id is new and, for edit drafts, their entry exists and has no draft; media and markers come only when something added uses them.
- **Key-loss restore (#195):** from the key-loss screen, the same pick → password → checks → summary. On Add the unreadable DB (+ `-wal`, `-shm`) and old key file move to `noBackupFilesDir/unreadable-<timestamp>/` (failure stops before anything is created), the open helper is closed (dropping the cached passphrase) and reopened, which makes a new key, then the commit runs into the empty journal. Then the normal gate.

## Automatic backups (#226–#240)
A second backup path beside the Phase 5 file (which stays exactly as it is). **Shared with Phase 5:** `BackupCipher` (chunked AES-GCM with the header as AAD; a new entry point takes a supplied key, AAD, chunk size and nonce prefix, leaving the `.communis` format untouched), `BackupArchive` (zip writer/reader, names, limits #196), the DTOs and `journal.json`, `BackupValidation`, `BackupMediaCheck` (JPEG/metadata #198 c, #199 c, audio, CMDR), `BodyIndexing` for derived data (#193), `SweepGate` (#198 a) and the backup mutex.
- **Folder (#235):** the user's tree (`ACTION_OPEN_DOCUMENT_TREE`, persisted read + write grant) → `communis-backups/` → `keyring.cmk`, `snap-<yyyyMMdd-HHmmss>.cms` (≤ 3, plus one `-before-restore`), `blobs/<64 hex>.cmb`. Only `DocumentsContract`; no storage permission, no `androidx.documentfile`. Writes go to a temp name, then rename; temp leftovers are deleted on the next run.
- **Snapshot:** header `COMMSNAP` · v1 · keyring length · keyring · chunkSize · noncePrefix (AAD) → chunked AES-GCM → zip of `manifest.json` (versionCode, schemaVersion, createdAt, counts, fingerprint, journal sha256, per media id: blob, size, sha256, kind; left-out ids with reasons) + `journal.json`.
- **Blob:** header `COMMBLOB` · v1 · chunkSize · noncePrefix → chunked AES-GCM of one media file; name = HMAC-SHA256(name key, original bytes) in hex, so a file is stored and downscaled once.
- **Keys (#236):** random data key + key id; wrap (a) Keystore `communis_backup_kek` in `noBackupFilesDir/communis_backup.key` (`CMK` v1); wrap (b) PBKDF2 password in `keyring.cmk` (`CMKR` v1) and every snapshot header. HKDF-SHA256 → snapshot key + name key. Writing uses (a); restore uses (a) when its key id matches, else the password. Start over with a new password replaces the keyring only after the first new snapshot verifies.
- **Triggers (#237):** `ON_STOP` and Back up now; on, grant held, due by How often (or first start of a new version), and the fingerprint changed. One run at a time behind the backup mutex, holding `SweepGate`: read transaction → missing blobs (downscaled) → snapshot → verify by reading back → rotate (3) → prune unreferenced blobs.
- **Pre-update copy (#237):** before the database opens, installed `versionCode` > `lastSeenVersionCode` → `communis.db`, `-wal`, `-shm` copied to `noBackupFilesDir/pre-update/<old>/` (latest only; deleted after 7 clean days on the new version).
- **Size (#238):** photos (`DEVICE`, `CAMERA`, `DRAWING`) → `BackupDownscale` (1600 px q82 → q70 → 1280 px), small JPEGs as they are; strokes and voice as they are; `SEARCH`/`IN_APP` skipped; 1 GB ceiling (warning at 800 MB): voice left out first, then oldest photos; text never.
- **Restore (#239):** choose (authenticated manifests) → confirm → validate everything into `filesDir/backup-import/` → safety snapshot → commit: media moved in (phone's file wins on the same id) → one transaction deletes all journal rows, inserts the snapshot, recomputes derived data, runs the invariants (Comfort pile, built-in diaries, threads of one). Failure rolls back and removes every moved file. From key loss: #195's move-aside path, no safety snapshot.

## Network
**`INTERNET` is declared for the opt-in update check only** (DECISIONS.md #202, #206). The only code allowed to open a connection is `core/network/update/UpdateChecker`; see Updates below for what it sends. Every other part of the app works fully offline.

**One-door rules** (enforced by the build):
- `checkSourceRules` fails the build if `HttpURLConnection`, `HttpsURLConnection`, `URL(`, `openConnection`, `Socket`, `java.net.http`, `javax.net`, OkHttp, Ktor, Retrofit or `DownloadManager` appears in any main source file other than `UpdateChecker.kt`. `checkDependencyPins` bans Coil's `coil-network-*` artifacts (no network image loading).
- `network_security_config.xml` (applied app-wide): `cleartextTrafficPermitted="false"`, trust anchors = system CAs only (no user CAs). `check<Variant>ManifestHardening` requires the attribute and reads the file.
- No HTTP library, no WorkManager, no alarms, no background traffic, no analytics, crash reporting or telemetry.

**Image search: parked (#109).** In-app image search is undecided (owner leaning no); `core/network/imagesearch` does not exist. If the owner ever decides yes, it gets its own row and these rules, amended there: one client class in `core/network/imagesearch`; off by default (DataStore `imageSearchEnabled`, checked on every call); only the query leaves the device (no entry text, IDs or device info; generic User-Agent); a hard-coded host allowlist, HTTPS only; downloads treated as hostile (size cap, timeouts, MIME + magic bytes, bounded decode, re-encode, `ImageRef.source = SEARCH`); requests only while the search sheet is open. Provider and API-key handling stay open (#8, #9).
- **Web route (built, Phase 4):** "Find on the web" opens the user's own search app with the query (`ACTION_WEB_SEARCH`); the user then shares the image back to communis (see Share target) or picks it via Photo Picker. This path needs no network code in the app.

## Share target (DECISIONS.md #108, #110)
communis can **receive** ~~one image~~ one image or one audio file (#124) from other apps. Nothing is ever shared out.
- **Manifest:** `feature/share/ShareReceiverActivity`, `exported="true"`, exactly one intent filter: `ACTION_SEND`, category `DEFAULT`, `mimeType="image/*"` and `mimeType="audio/*"` (#124). No `SEND_MULTIPLE`, `VIEW`, `BROWSABLE` or data schemes. Translucent, no UI, `excludeFromRecents`, `noHistory`. No permissions. `check<Variant>ManifestHardening` fails the build unless the exported set is exactly {launcher `MainActivity`, `ShareReceiverActivity`} and the share filter is exactly that one.
- **The exported activity does as little as possible:** (1) accept only `ACTION_SEND` with an image type; read `EXTRA_STREAM` with `IntentCompat`, else `ClipData`; accept only `content://` URIs whose authority is not our own package (one pure function, unit-tested); (2) copy the bytes with the bounded copy (50 MB) into `cacheDir/import/<new uuid>` off the main thread; never decode, never touch the database; (3) put the file in the process-scoped `@Singleton` `PendingShareHolder` (holding a new share deletes the previous pending file); (4) start `MainActivity` and finish; (5) on a read error or `SecurityException`: toast "Couldn't read that image", finish.
- **Gate rule (Phase 5 must keep it):** `MainActivity` ignores every incoming intent extra and data. The pending image is consumed **only inside the app shell**, which is composed only after the startup gate passes (DB open, not key-loss, then the app lock (#191): a locked app never opens an editor with a shared file until unlocked). Under the key-loss screen the pending file is deleted.
- **Routing:** if an editor launched "Find on the web" and is still open, the image becomes that editor's cover. Otherwise a new entry opens with the image as its cover.
- **Audio (#124):** a shared `audio/*` file goes through the same copy and hand-off; the app opens a **new entry** whose body starts with the voice note, after `AppAudioStore` has transcoded it (above). The MIME claim only picks the route; the bytes decide whether it is accepted.
- **Import:** the editor runs the normal pipeline on the pending file (magic bytes, pixel limit, downscale, EXIF orientation, re-encode, metadata dropped) with `ImageRef.source = DEVICE`, and deletes the pending file on success, failure and discard. The cover is stored on the draft (schema v3) so "Keep writing" keeps it. Cold start deletes leftover files in `cacheDir/import` older than the process start.
- **Paste:** the cover sheet shows "Paste image" only when the clipboard's description has an `image/*` type (reading only the description avoids Android's paste toast); the clip data is read on tap. The editor body accepts images from paste or the keyboard (`Modifier.contentReceiver`); ~~an image becomes the cover after asking if one is already set~~ → it becomes an **inline image at the cursor** (#140). Both use the same URI rules and pipeline.

## PDF export (#161)
One entry → `PdfDocument` (A4, bundled fonts) → the file the user picked with `ACTION_CREATE_DOCUMENT`. The bytes go straight to that URI; no temp file. No permission, no provider. The PDF is plain: the dialog says so before the picker opens. It is the only way readable content leaves the app's storage; backups stay encrypted.

## Permissions (#122)
- The app's **only runtime permission is `RECORD_AUDIO`**, for voice notes. It is requested **only on the first tap of record**, never at start-up. Denied → one calm line with a button to the app's system settings; no repeated prompts.
- **Settings → Voice notes** (DataStore `voice_notes_enabled`, default on). Off: the mic is hidden everywhere and the app never asks; existing notes still play (playback needs no permission). Turning it off on API 33+ calls `revokeSelfPermissionOnKill(RECORD_AUDIO)`, so the grant is gone once the process ends.
- Recording **stops and keeps** what it has on `ON_STOP` (app in the background). There is **no foreground service** and no `FOREGROUND_SERVICE*` permission.
- **Never declare `CAMERA`**: the camera button uses `ACTION_IMAGE_CAPTURE`, which needs no permission unless `CAMERA` is declared (#141).
- **Camera FileProvider (#141):** `androidx.core.content.FileProvider` (already on the classpath via core-ktx), `exported=false`, `grantUriPermissions=true`, authority `<applicationId>.camera`, paths file `camera_paths.xml` with exactly one `<cache-path path="camera/">`. One `<queries>` entry: `<intent><action android:name="android.media.action.IMAGE_CAPTURE"/></intent>`, so the Camera option is hidden when nothing handles it. `uses-feature android.hardware.camera required=false`. `check<Variant>ManifestHardening` allows exactly this provider (not exported, grants on, that paths resource), AndroidX Startup's `InitializationProvider` (no data) and this queries entry, and reads the paths file itself; another provider, an exported one, any other path or `CAMERA` fails the build.
- **`USE_BIOMETRIC`** (#183): install-time (normal), for the app lock's `BiometricPrompt`. Not a runtime permission; nothing is asked.
- **`INTERNET`** (#202): install-time (normal), for the opt-in update check only (see Updates). Nothing is asked; the check stays off until the user says yes. No `ACCESS_NETWORK_STATE` (an offline check simply fails quietly) and never `REQUEST_INSTALL_PACKAGES` (Android's own installer does updates).
- `check<Variant>ManifestHardening` allows exactly `RECORD_AUDIO` + `USE_BIOMETRIC` + `INTERNET` + AndroidX's signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; anything else (incl. `REQUEST_INSTALL_PACKAGES`, `ACCESS_NETWORK_STATE`, `CAMERA`, `USE_FINGERPRINT`, `FOREGROUND_SERVICE*`) fails the build.

## Updates (#200–#208)
- **In place, never by reinstalling (#200).** Same `applicationId`, same signing key, higher `versionCode`: Android installs over the old app and keeps every file and the Keystore entry, so the DB key still unwraps. Uninstalling deletes the journal. Debug keeps `.debug`, so it never collides with the release install.
- **Versions (#203):** `communis.versionName` in `gradle.properties` (one place); `versionCode` is computed from it (`MAJOR*10000 + MINOR*100 + PATCH`) and `checkVersion` fails the build if the name isn't `MAJOR.MINOR.PATCH` with MINOR, PATCH ≤ 99. The app reads its own version from `PackageManager`; `buildConfig` stays off.
- **Preferences** (DataStore, none sensitive): `update_check_enabled` (off), `update_question_answered`, `launch_count`, `last_update_check_at`, `last_update_success_at`, `latest_known_version`, `dismissed_update_version`, `last_seen_version_code`.
- **`UpdateChecker`** (`core/network/update`, the only network code, #206): host allowlist check → `HttpsURLConnection` via an injected factory (tests pass a fake connection; no real network in tests) → `GET https://api.github.com/repos/AkileshD/communis/releases/latest` with `Accept: application/vnd.github+json` and `User-Agent: communis` only, 10 s timeouts, no redirects, no cookies (no `CookieHandler` is ever installed), no caches → non-200 is a quiet failure → at most 256 KB read → `ReleaseResponse` (kotlinx.serialization, `tag_name`/`draft`/`prerelease` required, unknown keys ignored here only) → `ReleaseVersion.parseTag` (`^v(\d{1,3})\.(\d{1,3})\.(\d{1,3})$`, no leading zeros) → typed `UpdateCheckResult` (`Latest(version)` / `Failed(reason)`). Debug builds log one line per request (method, URL, header names) for checking; release builds strip `Log`.
- **Schedule (`UpdateSchedule`, pure):** due when enabled, unlocked and the journal is shown, and the last attempt is ≥ 24 h ago (or never, or the clock went back). Check now always runs. `UpdateCoordinator` (`@Singleton`) runs at most one check at a time on the IO dispatcher, records every attempt, and stores `latest_known_version` when the tag is newer than the installed version (`ReleaseVersion.compare`). It is triggered by the app shell on `ON_START` while unlocked, after the first frame of the journal.
- **Sheets (`HomeSheets`, pure):** on Home only, at most one per app session, in this order: What's new (installed code > last seen code, not a fresh install), the update question (not answered; and the journal has an entry or this is the second launch), the update prompt (latest known > installed, not dismissed for that version or a newer one).
- **What's new text:** `generate<Variant>AboutAssets` copies the `## [x.y.z]` section of `CHANGELOG.md` into a generated asset `whatsnew.md` (`### ` → bold line, `[text](url)` → text); a release build fails when the section is missing; debug builds get an empty one. Rendered by `MarkdownBody`. The same task copies the licence list.
- **Licences (#209):** `third_party/licences.json` → generated asset; `checkThirdPartyNotices` checks it against the release runtime classpath and `third_party/THIRD_PARTY.md`.

## Release signing (#201, #210, #211)
- **One keystore:** `~/.communis-release/communis-release.p12` on the owner's Mac (PKCS12, alias `communis`, RSA 4096, ≈ 50 years, DN `CN=communis`), plus two offline copies (encrypted USB drive, password manager); passwords only in the password manager. Never in the repo, never in GitHub secrets. Losing it means no in-place updates ever again; leaking it means anyone can ship "updates".
- **Gradle** reads `storeFile`, `storePassword`, `keyAlias`, `keyPassword` from the git-ignored `keystore.properties` (repo root), or from `COMMUNIS_STORE_FILE`, `COMMUNIS_STORE_PASSWORD`, `COMMUNIS_KEY_ALIAS`, `COMMUNIS_KEY_PASSWORD`. Signing schemes v2 + v3, v1 off (minSdk 26). Without values, `assembleRelease` builds unsigned for local checks. `.gitignore` covers `*.jks`, `*.keystore`, `*.p12`, `keystore.properties`, `local.properties`, `dist/`, `*.apk`, mapping files.
- **`scripts/release.sh`** is the only way to produce a publishable APK: preconditions (main, clean, up to date, tag free, higher `versionCode`, changelog section, `keystore.properties`), `./gradlew clean check assembleRelease`, `apksigner verify --print-certs` against the expected certificate SHA-256 (v2 + v3), `apkanalyzer manifest print` (exact permissions, not debuggable, versions, network security config), then `dist/communis-<version>.apk` + `.sha256` and R8's `mapping.txt` to `~/.communis-release/mappings/<version>/`. `--dry-run` (default) stops there; `--publish` tags, pushes the tag and runs `gh release create`. Releases are built locally, never in CI.
- GitHub Releases carry the signed, R8-minified, arm64 APK and its SHA-256 file; the release notes are the version's `CHANGELOG.md` section.

## Open questions
- Entry view accent colour: extracted (Palette API) vs user-chosen vs both.
- Encrypt image and audio (#123) files at rest (e.g. Jetpack Security is deprecated; would need own AES-GCM streams)?
- ~~Keystore key bound to user authentication when lock is on?~~ → no (#185).
- ~~Backup import replace vs merge; minimum backup password rules.~~ → merge (#187); ≥ 10 characters (#186).
- Soft delete / trash.
- ~~Categories or tags~~ → kinds answered by the Diary (#223); free tags still open.
