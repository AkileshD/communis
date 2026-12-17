# Privacy

communis is a journal that lives on your phone. This page says exactly what it does with your data. It is
checked against the code; if they ever disagree, that's a bug: please [report it](SECURITY.md).

## The short version

- No account, no cloud, no server. Nothing you write is uploaded, ever.
- No ads, analytics, crash reporting, telemetry or third-party SDKs that talk to the internet.
- The only network request the app can make is the optional update check described below. The build fails if
  network code appears anywhere else.

## What is stored, and where

Everything is in the app's private storage on your phone, which other apps can't read.

- **Entries, drafts, folders, search index and settings** are in a database encrypted with SQLCipher. Its key is
  random, made on your phone, and stored only in a form wrapped by a key in the Android Keystore (hardware-backed
  where the phone supports it), so the database file can't be read off the phone.
- **Pictures, drawings and voice notes** are files in the same private storage, protected by Android's file
  encryption. Pictures are re-encoded when added, which removes their metadata (camera details, location). Shared-in
  audio is re-encoded too, which drops its tags.
- **Automatic backups, if you turn them on,** are the one thing stored outside the app's private storage: in the
  folder you picked on the phone, inside `communis-backups/`. Other apps that can see that folder can see that the
  files exist and how big they are, but can't read them: everything is encrypted with a key protected by your
  backup password, and the file names are only dates and random-looking letters and numbers. They stay when you
  uninstall communis, so you can restore them later.
- **Android's cloud backup is off** for communis (`allowBackup="false"`, and the backup rules exclude
  everything), so your journal isn't copied to Google Drive or to a new phone by Android.
- The app writes nothing about your journal to the system log.

## When something leaves the app

Only when you do it:

- **Backups.** Back up now writes one file, encrypted with your password, where you choose. Where you keep that
  file (a folder, a USB drive, a cloud drive) is up to you.
- **Automatic backups**, only after you turn them on in Profile → Backup: encrypted copies written into the
  folder you chose on the phone. Nothing is uploaded; if that folder is synced by another app, that is your
  choice and that app's doing.
- **Printable export.** Export as PDF writes one entry as a PDF where you choose. The PDF is not encrypted, and
  the screen says so.
- **Find on the web.** This hands the words you typed to your phone's web search (your browser or search app);
  communis itself doesn't connect to anything. What that app does with the search is up to it.
- **The camera** button opens your phone's own camera app, which hands the photo straight to communis's private
  storage, where it is re-encoded like any other picture. communis has no camera permission.

## What comes in

- Pictures you pick with Android's photo picker, take with the camera, paste, or share into communis from another
  app; audio files you share in. Each is checked (type, size, contents) and copied into private storage.
- When the cover picker is open, communis checks whether the clipboard holds a picture (only its type, not its
  contents) so it can offer Paste. The clipboard is read only when you tap Paste.

## The update check

Off until you answer "Check for updates?" with **Check daily**, and you can turn it off any time in
Profile → Updates. When it's on, at most once a day while you're using the app, communis sends one request:

```
GET https://api.github.com/repos/AkileshD/communis/releases/latest
Accept: application/vnd.github+json
User-Agent: communis
```

Android's HTTP stack adds the standard connection headers (such as `Host` and `Accept-Encoding`). Nothing else is
sent: no identifiers, no device details, nothing from your journal, no cookies. The answer is read only for the
newest version number. Check now sends the same request once, even when the daily check is off.

Like any website, GitHub sees the request come from your IP address at that time. GitHub's privacy statement is
at <https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement>.

**Get it** and **Releases page** open `https://github.com/AkileshD/communis/releases/latest` in your browser.
communis never downloads or installs anything itself: Android's installer does updates, and only when you confirm.

## Permissions

- **Microphone**, for voice notes, asked the first time you tap record.
- **Biometrics**, for the optional app lock.
- **Internet**, for the update check only.

No access to your photos, files, contacts, location or camera. See the [README](README.md#permissions).

## The app lock

With the lock on, communis asks for your fingerprint, face or phone PIN, hides its content in the recent-apps
screen, and blocks screenshots. Biometrics are handled by Android; communis never sees them.

## Deleting your data

Deleting an entry removes it from the journal straight away; its pictures, drawings and voice notes are removed
from the phone by the clean-up that runs when the app starts (unless another entry or draft still uses them).
Uninstalling communis deletes everything it stored in its private storage. Backup and PDF files you saved
elsewhere stay where you put them, and so does the automatic-backup folder.

An entry you delete stays inside the automatic backups until the snapshots that hold it rotate out: three are
kept and a new one is written at most once per interval when something changed, so with the daily setting it
is gone from them after about three days of use (nine with every 3 days, three weeks with weekly). Turning
automatic backups off asks whether to delete the folder's backups; uninstalling doesn't remove them.
