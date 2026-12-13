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
│  ├─ datastore/     preferences (lock enabled, image search enabled, theme, etc.)
│  ├─ network/
│  │  └─ imagesearch/  (parked, not created; DECISIONS #109) the ONLY code that would be allowed to touch the network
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
│  ├─ lock/          app lock (biometric/PIN)
│  ├─ keyloss/       shown when the DB key can't be recovered (#55)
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
  createdAt, updatedAt: Instant

Folder
  id: String (UUID), name (trimmed, 1–50 characters), nameKey (NFC + lower-case name, unique: names can't repeat ignoring case), createdAt, sortOrder
  builtIn: String?                  // v7, unique: "COMFORT" marks the Comfort pile (#171); null for user folders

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
- "Experienced on" (`experiencedOn`) is what the user sees and sorts by; `createdAt` is audit-only. **Home sort: `experiencedOn` desc, then `createdAt` desc** (decided).
- **Drafts** live in their own table, not as a flag on `Entry`, so lists, FTS and search never see them. The editor autosaves (debounced, and when leaving or backgrounding); a blank draft is not stored. Saving writes the entry and deletes its draft in one transaction; "Discard" deletes the draft. Home's "Keep writing" resumes the most recently updated draft. Drafts in backups: open (Phase 5).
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
- **Preferences:** DataStore (Preferences). Nothing sensitive in plain DataStore; PIN material stored only as a salted slow hash (or Keystore-backed), never plaintext.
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
- Should the Keystore key require user authentication when app lock is on (`setUserAuthenticationRequired`)? Stronger, but adds failure modes (biometric enrolment changes invalidate the key). Open question.
- If the Keystore key is lost/invalidated, the DB is unrecoverable; the only recovery is a backup. The UI must say this clearly and offer **restore from a backup file** as the only action; the app never deletes or replaces the unreadable DB (`DECISIONS.md` #55).

### App lock
- BiometricPrompt (`BIOMETRIC_STRONG` or device credential) and/or an app PIN. Exact combination open.
- Lock on cold start and after N seconds in background (N open).
- `FLAG_SECURE` while lock is enabled.

## Backup file format (draft)
- Extension: `.communis` (name open). Created via SAF `ACTION_CREATE_DOCUMENT`; imported via `ACTION_OPEN_DOCUMENT`. No storage permission.
- Outer layer: header + encrypted payload.
  ```
  magic "COMMUNIS" | formatVersion u16 | kdf id | kdf params | salt | nonce | ciphertext+tag
  ```
- Encryption: AES-256-GCM, key derived from a **user backup password** (decided; Keystore keys are device-bound and can't restore on another phone). A lost password means the backup is unrecoverable; the export screen says so plainly and asks for the password twice.
- KDF: PBKDF2-HMAC-SHA256 (built into the platform, ≥ 600k iterations, 16-byte random salt) is the default; Argon2id only if a vetted library is approved. Params are stored in the header so they can be raised later.
- Round 4 (#121 amended, #173): `entries.json` carries every v7 column (stamps as their codec string, threadId, favourite moment, experience, unfinished, detailsPlain; the drafts' link and Comfort pile choice) and the built-in folder with its `builtIn` marker; import keeps one Comfort pile (merge rules with #21).
- Inner payload: a zip with
  ```
  manifest.json   // formatVersion, appVersion, createdAt, counts, sha256 per file
  entries.json    // entries, folders, cross refs, image refs, audio refs, voice markers, entry/draft audio cross refs
  images/<uuid>   // image files
  audio/<uuid>    // audio files (#123)
  drawings/<uuid> // strokes files (#142); renders and bases are ordinary images/<uuid>
  ```
  `entries.json` also carries `drawings` and the entry/draft image cross-refs (#139).
- Import validation (all mandatory):
  - Check magic, version, and decrypt/authenticate before parsing anything.
  - Max total size, max file count, max single file size, max decompressed size (zip bomb).
  - Reject entry names with `..`, absolute paths, or anything outside `images/<uuid>`, `audio/<uuid>` and `drawings/<uuid>`.
  - Verify sha256 per file against manifest.
  - Strict JSON schema; unknown versions rejected with a clear message.
  - Decode each image with bounds checks before accepting it.
  - Validate each audio file like the share path (magic bytes, `MediaExtractor`: one AAC track, mono, duration within limits) before accepting it.
  - Validate each strokes file with the same strict `CMDR` parser the app uses (#142); a drawing whose render or strokes are missing or invalid is refused.
  - Import into a temp location, then commit in one DB transaction; on failure, roll back and delete temp files.
- Import mode: replace all vs merge (duplicates?) is open.

## Network (image search only)
**Parked (DECISIONS.md #109).** In-app image search is undecided (owner leaning no). The app currently declares **no `INTERNET` permission** and `core/network/imagesearch` does not exist; `check<Variant>ManifestHardening` fails the build if `INTERNET` appears. Images from the web come in through the user's own browser and the share sheet (see Share target). The rules below apply only if the owner decides to build it.

If built, `INTERNET` would be declared because image search needs it. Isolation rules:
- **One door.** All network code lives in `core/network/imagesearch`. One client class performs every request. No other package may use `HttpURLConnection`, `URL.openConnection`, sockets, OkHttp, Ktor, or a network-capable image loader (Coil's `coil-network-*` artifacts are banned; `checkDependencyPins`/`checkSourceRules` enforce it). Add a lint/detekt rule or a Gradle check (`grep` in CI script) that fails the build if network APIs appear elsewhere.
- **Off by default.** The client checks the DataStore `imageSearchEnabled` flag on every call and refuses when off. The toggle lives in Settings with a one-line explanation of what is sent.
- **Only the query leaves the device.** Requests carry the search text and required API params, nothing else: no entry text, IDs, device info, or custom headers. Generic User-Agent.
- **Allowlisted hosts, HTTPS only.** The client rejects any host not in a hard-coded allowlist (the provider's API + image CDN). `network_security_config.xml` sets `cleartextTrafficPermitted="false"` and trusts system CAs only (no user CAs).
- **Downloads are hostile input.** Max response size, timeouts, MIME + magic-byte check, bounded decode, then re-encode into app-private storage like any other image. Stored with `ImageRef.source = SEARCH`.
- **No background traffic.** No prefetch, no WorkManager, no retries in the background; requests happen only while the user is on the search sheet.
- **Web route (built, Phase 4):** "Find on the web" opens the user's own search app with the query (`ACTION_WEB_SEARCH`); the user then shares the image back to communis (see Share target) or picks it via Photo Picker. This path needs no network code in the app.
- Provider and API-key handling: open (a key shipped in an APK can be extracted).

## Share target (DECISIONS.md #108, #110)
communis can **receive** ~~one image~~ one image or one audio file (#124) from other apps. Nothing is ever shared out.
- **Manifest:** `feature/share/ShareReceiverActivity`, `exported="true"`, exactly one intent filter: `ACTION_SEND`, category `DEFAULT`, `mimeType="image/*"` and `mimeType="audio/*"` (#124). No `SEND_MULTIPLE`, `VIEW`, `BROWSABLE` or data schemes. Translucent, no UI, `excludeFromRecents`, `noHistory`. No permissions. `check<Variant>ManifestHardening` fails the build unless the exported set is exactly {launcher `MainActivity`, `ShareReceiverActivity`} and the share filter is exactly that one.
- **The exported activity does as little as possible:** (1) accept only `ACTION_SEND` with an image type; read `EXTRA_STREAM` with `IntentCompat`, else `ClipData`; accept only `content://` URIs whose authority is not our own package (one pure function, unit-tested); (2) copy the bytes with the bounded copy (50 MB) into `cacheDir/import/<new uuid>` off the main thread; never decode, never touch the database; (3) put the file in the process-scoped `@Singleton` `PendingShareHolder` (holding a new share deletes the previous pending file); (4) start `MainActivity` and finish; (5) on a read error or `SecurityException`: toast "Couldn't read that image", finish.
- **Gate rule (Phase 5 must keep it):** `MainActivity` ignores every incoming intent extra and data. The pending image is consumed **only inside the app shell**, which is composed only after the startup gate passes (DB open, not key-loss; the Phase 5 lock must sit in front of the shell too, so a locked app never opens an editor with a shared image until unlocked). Under the key-loss screen the pending file is deleted.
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
- **Camera FileProvider (#141):** `androidx.core.content.FileProvider` (already on the classpath via core-ktx), `exported=false`, `grantUriPermissions=true`, authority `<applicationId>.camera`, paths file `camera_paths.xml` with exactly one `<cache-path path="camera/">`. One `<queries>` entry: `<intent><action android:name="android.media.action.IMAGE_CAPTURE"/></intent>`, so the Camera option is hidden when nothing handles it. `uses-feature android.hardware.camera required=false`. `check<Variant>ManifestHardening` allows exactly this provider (not exported, grants on, that paths resource), AndroidX Startup's `InitializationProvider` (no data) and this queries entry, and reads the paths file itself; another provider, an exported one, any other path, `CAMERA` or `INTERNET` fails the build.
- `check<Variant>ManifestHardening` allows exactly `RECORD_AUDIO` + AndroidX's signature-level `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; anything else (incl. `INTERNET`, `CAMERA`, `FOREGROUND_SERVICE*`) fails the build.

## Release signing
- Release keystore generated once on the owner's Mac and kept outside the repo (plus an offline backup: losing it means users can't update the app in place).
- Gradle reads signing values from a git-ignored `keystore.properties` (or env vars). `.gitignore` includes `*.jks`, `*.keystore`, `keystore.properties`.
- GitHub Releases get a signed, R8-minified release APK plus its SHA-256 checksum. Building releases in GitHub Actions would require putting the keystore in repo secrets; not planned for now (open).

## Open questions
- Entry view accent colour: extracted (Palette API) vs user-chosen vs both.
- Encrypt image and audio (#123) files at rest (e.g. Jetpack Security is deprecated; would need own AES-GCM streams)?
- Keystore key bound to user authentication when lock is on?
- Backup import replace vs merge; minimum backup password rules.
- Soft delete / trash.
