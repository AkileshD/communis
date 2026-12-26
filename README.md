# communis

A private journal for what you watch, read, hear and live. Write about a film, a book, an album, a trip or a
day, give it a cover, and find it again years later. Everything stays on your phone.

<p>
  <img src="docs/screenshots/01-home-light.png" width="200" alt="Home: recent entries as large covers">
  <img src="docs/screenshots/02-entry-light.png" width="200" alt="An entry with its cover and text">
  <img src="docs/screenshots/03-editor-light.png" width="200" alt="Writing an entry">
  <img src="docs/screenshots/04-home-dark.png" width="200" alt="Home in the dark theme">
  <img src="docs/screenshots/05-archive-dark.png" width="200" alt="Archive: folders and On this day">
  <img src="docs/screenshots/06-search-dark.png" width="200" alt="Search with filters">
</p>

## What it is

- A journal for your thoughts about anything: films, series, books, music, games, places, days.
- Covers for every entry: your own picture, one shared from another app, a photo from the camera, or a designed
  cover made from the title.
- Pictures, drawings and voice notes inside your notes.
- Pinned entries, folders, full-text search, On this day, Year in covers, a random memory, Then and now, and
  letters to later.
- A Diary with a tab for each kind of thing (anime and manga, films, TV, books, your own) and Others for the rest, listed month by month.
- An optional app lock (fingerprint, face or the phone's PIN) and encrypted backups.

## What it isn't

- Not a social network: no accounts, no followers, no likes, no sharing out of the app.
- Not a ratings or reviews app: no stars, no scores.
- Not a cloud service: no sync, no server, nothing uploaded.
- No ads, analytics, crash reporting or tracking of any kind.

## Privacy

Your journal never leaves your phone unless you export a backup or a PDF yourself. The database is encrypted
(SQLCipher, with its key protected by the Android Keystore), and Android's own cloud backup is turned off for the
app. The only time communis uses the internet is the optional update check, which is off until you say yes and
asks GitHub only for the newest version number. Details: [PRIVACY.md](PRIVACY.md).

## Permissions

| Permission | Why | When |
|---|---|---|
| Microphone (`RECORD_AUDIO`) | Voice notes | Asked the first time you tap record. Turning off Voice notes in Settings gives it back. |
| Biometrics (`USE_BIOMETRIC`) | The optional app lock | Granted at install; used only when you turn the lock on. |
| Internet (`INTERNET`) | The optional update check | Granted at install; used only after you say yes to "Check for updates?", or when you tap Check now. |

The app also declares a permission named `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`: AndroidX adds it so that
the app's internal broadcasts can't be sent by other apps. It gives communis nothing.

communis never asks for your photos, files, camera, location or contacts. Pictures come through Android's own
photo picker or camera app, one at a time, when you choose them.

## Install

- Android 8.0 or newer, on a 64-bit ARM phone (`arm64-v8a`: almost every phone made since 2017).
- Download `communis-x.y.z.apk` from [Releases](https://github.com/AkileshD/communis/releases/latest) on your
  phone and open it. Android asks once whether your browser or Files app may install apps; allow it, install,
  and you can turn that permission off again.
- communis is not on the Play Store.

**Android developer verification.** Google has announced that certified Android phones will only install apps
from registered developers, sideloaded ones included: in Brazil, Indonesia, Singapore and Thailand from
30 September 2026, worldwide in 2027. Registration for communis is in progress; if Android refuses to install it
for this reason, please [open an issue](https://github.com/AkileshD/communis/issues).

## Updating

- New versions install over the old one and keep everything: your entries, pictures, voice notes, settings and
  app lock.
- Say yes to "Check for updates?" (or use Profile → Updates → Check now) and communis tells you when a new
  version is out; **Get it** opens the release page, and Android asks you to confirm the update.
- [Obtainium](https://github.com/ImranR98/Obtainium) can watch this repository for you: add the app with the URL
  `https://github.com/AkileshD/communis`.
- **Never uninstall communis to update it.** Uninstalling deletes your journal. If you ever need to, make a
  backup first (Profile → Back up now).

## Verifying a download

Every release has the APK's SHA-256 next to it (`communis-x.y.z.apk.sha256`). On a computer:

```bash
shasum -a 256 communis-1.0.0.apk
```

The release signing certificate's SHA-256 is:

```
1d21bc416fcf5925f310088277840b68b0f79d57792325db408f04aa328b9d66
```

To check that an APK is signed with it (Android SDK build-tools):

```bash
apksigner verify --print-certs communis-1.0.0.apk
```

The line `Signer #1 certificate SHA-256 digest:` must show exactly the value above. On the phone,
[AppVerifier](https://github.com/soupslurpr/AppVerifier) can compare the installed app with it
(package `io.github.akileshd.communis`). An APK signed with any other certificate is not from this project, and
Android will refuse to install it over communis.

## Backups

- Profile → Back up now writes one encrypted file (`communis-YYYY-MM-DD.communis`) wherever you choose: entries,
  drafts, pictures, voice notes and drawings. It is encrypted with a password you choose (at least 10 characters;
  AES-256-GCM, key from PBKDF2-HMAC-SHA256).
- **A lost password can't be recovered**, by anyone.
- Profile → Restore from a backup adds what isn't already on the phone; it never overwrites or deletes anything.
- Automatic backups (optional): encrypted snapshots in a folder you pick on the phone, the last three kept, made
  when you leave the app and something changed. They need a backup password, set once.
- **Restoring an automatic backup replaces the journal** with that snapshot; restoring a backup file adds what
  isn't on the phone.
- Keep a recent backup somewhere other than the phone before changing phones or resetting.

## Build from source

You need JDK 17 or newer and the Android SDK (Android Studio is the easy way to get both).

```bash
git clone https://github.com/AkileshD/communis.git
```

```bash
cd communis && ./gradlew assembleDebug
```

The debug app (`io.github.akileshd.communis.debug`) installs next to the release one and never touches its data.
`./gradlew check` runs the unit tests, lint and the project's own build checks (network isolation, manifest
hardening, pinned dependencies, version formula, open-source notices). `./gradlew assembleRelease` without a
signing key builds an unsigned release APK for local checks.

The rules the code follows are in [CLAUDE.md](CLAUDE.md), [ARCHITECTURE.md](ARCHITECTURE.md),
[DESIGN.md](DESIGN.md) and [DECISIONS.md](DECISIONS.md).

## Licence

communis is free software under the [GNU General Public License v3.0 or later](LICENSE). The fonts (Inter Tight
and Literata) are under the SIL Open Font License 1.1; other open-source parts are listed in
[third_party/THIRD_PARTY.md](third_party/THIRD_PARTY.md) and in the app under About → Open-source licences.

## Maintainers

Releases are built, checked and published only by `scripts/release.sh` on the maintainer's Mac, never in CI.
The full steps, including the signing key and its backups, are in [RELEASING.md](RELEASING.md). In short:

- The signing key lives in `~/.communis-release/communis-release.p12`, with two offline copies (an encrypted USB
  drive and the password manager) and its passwords in the password manager only. Losing it means no update can
  ever install over communis again.
- `scripts/release.sh` (a dry run by default) refuses unless the APK carries exactly the certificate above.
- R8 mapping files are kept in `~/.communis-release/mappings/<version>/`, backed up with the key.
- Security reports: see [SECURITY.md](SECURITY.md).
