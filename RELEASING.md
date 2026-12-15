# Releasing communis

For the maintainer. Releases are built, verified and published by `scripts/release.sh` on the maintainer's Mac,
never by hand and never in CI (DECISIONS.md #201, #210). The signing key never goes into GitHub, GitHub secrets or
this repository.

## The signing key (once)

Every release must be signed with the same key, or Android refuses to install it over the old version and people
would have to uninstall (losing their journal) to update. **Never change the key or the `applicationId`.**

1. Make the key in your own terminal (`keytool` asks for the passwords; use long random ones from the password
   manager):

   ```bash
   mkdir -p ~/.communis-release && chmod 700 ~/.communis-release
   ```

   ```bash
   keytool -genkeypair -v -storetype PKCS12 -keystore ~/.communis-release/communis-release.p12 -alias communis -keyalg RSA -keysize 4096 -validity 18250 -dname "CN=communis"
   ```

2. Fill in `keystore.properties` in the repository root (git-ignored; `chmod 600`): replace the two
   `REPLACE_WITH_…` values with the passwords. Or leave the file as it is and export
   `COMMUNIS_STORE_PASSWORD` and `COMMUNIS_KEY_PASSWORD` (also `COMMUNIS_STORE_FILE`, `COMMUNIS_KEY_ALIAS`) in the
   shell that runs the release.

3. Note the certificate's SHA-256 (public, not secret):

   ```bash
   keytool -list -v -keystore ~/.communis-release/communis-release.p12 -alias communis | grep SHA256
   ```

   Written without colons and in lower case, it goes into `RELEASE_CERT_SHA256` in `scripts/release.sh`, the
   README's Verifying section and DECISIONS.md #211.

4. **Back it up now**, before the first release:
   - Copy `communis-release.p12` to an encrypted USB drive kept somewhere safe.
   - Attach it to its entry in the password manager, which also holds both passwords.
   - Check each copy opens: `keytool -list -keystore <copy>` with the store password.
   - Never email it, never put it in cloud storage unencrypted, never commit it.

If the key is ever lost, no update can be installed over communis again: everyone would have to back up,
uninstall and install a new app. If it leaks, anyone could sign "updates": publish a warning at once.

## Each release

1. Make sure `main` has everything, is pushed, and the tests pass.
2. Set the version in `gradle.properties` (`communis.versionName=MAJOR.MINOR.PATCH`; `versionCode` is computed,
   and must only go up).
3. In `CHANGELOG.md`, write the `## [x.y.z] - YYYY-MM-DD` section for people who use the app (it is both the
   release notes and the in-app What's new). Commit and push.
4. Dry run (the default), with the phone or an emulator attached for the device tests:

   ```bash
   scripts/release.sh --with-device-tests
   ```

   It refuses unless: on `main`, clean, same as `origin/main`, `keystore.properties` present, tag free, version
   higher than the last tag, changelog section present. It runs `./gradlew clean check assembleRelease`, checks the
   signature (v2 + v3, exactly the release certificate), the permissions (exactly the allowlist), not debuggable,
   no backup, the versions and the network security config, then writes `dist/communis-x.y.z.apk`, its `.sha256`
   and the release notes, and copies R8's `mapping.txt` to `~/.communis-release/mappings/x.y.z/`.
5. Install `dist/communis-x.y.z.apk` over the current release on a phone with a real journal; check it opens,
   the lock still works and What's new shows once.
6. Publish (needs the GitHub CLI, `gh auth login`):

   ```bash
   scripts/release.sh --publish
   ```

   It does everything above again, then tags `vx.y.z`, pushes the tag and creates the GitHub release with the APK
   and its checksum. `--publish` refuses a changelog section still marked "Unreleased".
7. On the phone: download the APK from the release page, compare its SHA-256, update, and check Profile →
   Updates → Check now says "Up to date".
8. Back up `~/.communis-release/mappings/` along with the key (it turns R8 stack traces back into readable ones).

## Repository settings

- Description: "A private, offline journal for Android about what you watch, read, hear and live. No accounts,
  no cloud, no tracking."
- Topics: `android`, `journal`, `diary`, `privacy`, `offline-first`, `kotlin`, `jetpack-compose`, `material3`,
  `sqlcipher`, `no-tracking`.
- Settings → Code security → **Private vulnerability reporting**: on.
