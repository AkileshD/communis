#!/usr/bin/env bash
# Cuts a communis release (DECISIONS.md #210). Run it on the owner's Mac, from the repository root.
#
#   scripts/release.sh                       dry run (default): build, verify, copy to dist/, print what would be published
#   scripts/release.sh --with-device-tests   also run connectedDebugAndroidTest on the attached device
#   scripts/release.sh --publish             all of the above, then tag, push the tag and create the GitHub release
#
# It refuses unless every release rule holds (CLAUDE.md §5a). Nothing is published without --publish.
set -euo pipefail
trap 'echo "release: stopped at line $LINENO (exit $?)" >&2' ERR

# --- Expected values -------------------------------------------------------------------------------
# The release certificate's SHA-256 (public, not secret; DECISIONS.md #211, README → Verifying). Every
# release must carry exactly this certificate, or users can't update in place (#200).
RELEASE_CERT_SHA256="1d21bc416fcf5925f310088277840b68b0f79d57792325db408f04aa328b9d66"
REPO="AkileshD/communis"
PACKAGE="io.github.akileshd.communis"
ALLOWED_PERMISSIONS=(
  "android.permission.INTERNET"
  "android.permission.RECORD_AUDIO"
  "android.permission.USE_BIOMETRIC"
  "${PACKAGE}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
)
RELEASE_MAPPINGS_DIR="${HOME}/.communis-release/mappings"

# --- Arguments -------------------------------------------------------------------------------------
MODE="dry-run"
DEVICE_TESTS=0
for arg in "$@"; do
  case "$arg" in
    --dry-run) MODE="dry-run" ;;
    --publish) MODE="publish" ;;
    --with-device-tests) DEVICE_TESTS=1 ;;
    -h|--help) sed -n '2,8p' "$0"; exit 0 ;;
    *) echo "Unknown argument: $arg" >&2; exit 2 ;;
  esac
done

fail() { echo "release: $*" >&2; exit 1; }

# A dry run may check another certificate and keep its mapping elsewhere, to test this script with a
# throwaway key (COMMUNIS_EXPECTED_CERT_SHA256, COMMUNIS_MAPPINGS_DIR). --publish never takes either.
EXPECTED_CERT_SHA256="$RELEASE_CERT_SHA256"
MAPPINGS_DIR="$RELEASE_MAPPINGS_DIR"
if [[ "$MODE" == "publish" ]]; then
  [[ -z "${COMMUNIS_EXPECTED_CERT_SHA256:-}${COMMUNIS_MAPPINGS_DIR:-}" ]] || fail "--publish ignores no overrides: unset COMMUNIS_EXPECTED_CERT_SHA256 and COMMUNIS_MAPPINGS_DIR"
else
  EXPECTED_CERT_SHA256="${COMMUNIS_EXPECTED_CERT_SHA256:-$EXPECTED_CERT_SHA256}"
  MAPPINGS_DIR="${COMMUNIS_MAPPINGS_DIR:-$MAPPINGS_DIR}"
fi
[[ "$EXPECTED_CERT_SHA256" == "$RELEASE_CERT_SHA256" ]] || echo "release: dry run against certificate $EXPECTED_CERT_SHA256, not the release key" >&2
step() { printf '\n== %s\n' "$*"; }

cd "$(git rev-parse --show-toplevel)"

# --- Tools -----------------------------------------------------------------------------------------
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK_DIR" && -f local.properties ]]; then
  SDK_DIR="$(sed -n 's/^sdk\.dir=//p' local.properties)"
fi
[[ -d "$SDK_DIR" ]] || fail "Android SDK not found (set ANDROID_HOME or sdk.dir in local.properties)"
BUILD_TOOLS="$(ls -d "$SDK_DIR"/build-tools/* 2>/dev/null | sort -V | tail -1)"
APKSIGNER="$BUILD_TOOLS/apksigner"
APKANALYZER="$SDK_DIR/cmdline-tools/latest/bin/apkanalyzer"
ADB="$SDK_DIR/platform-tools/adb"
[[ -x "$APKSIGNER" ]] || fail "apksigner not found in $BUILD_TOOLS"
[[ -x "$APKANALYZER" ]] || fail "apkanalyzer not found (install the SDK command-line tools)"
if [[ -z "${JAVA_HOME:-}" ]] && ! /usr/libexec/java_home >/dev/null 2>&1; then
  # apkanalyzer needs a Java runtime; Android Studio ships one.
  for jbr in "/Applications/Android Studio.app/Contents/jbr/Contents/Home" /opt/homebrew/opt/openjdk@17; do
    [[ -x "$jbr/bin/java" ]] && export JAVA_HOME="$jbr" && break
  done
fi
if [[ "$MODE" == "publish" ]]; then
  command -v gh >/dev/null || fail "gh (GitHub CLI) is needed for --publish: brew install gh, then gh auth login"
fi
[[ "$EXPECTED_CERT_SHA256" =~ ^[0-9a-f]{64}$ ]] || fail "EXPECTED_CERT_SHA256 isn't set to the release certificate's SHA-256 yet"

# --- Version ---------------------------------------------------------------------------------------
VERSION_NAME="$(sed -n 's/^communis\.versionName=//p' gradle.properties)"
[[ "$VERSION_NAME" =~ ^([0-9]{1,3})\.([0-9]{1,2})\.([0-9]{1,2})$ ]] || fail "communis.versionName '$VERSION_NAME' isn't MAJOR.MINOR.PATCH"
VERSION_CODE=$(( BASH_REMATCH[1] * 10000 + BASH_REMATCH[2] * 100 + BASH_REMATCH[3] ))
TAG="v$VERSION_NAME"
code_of() { # v1.2.3 -> 10203
  [[ "$1" =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] && echo $(( BASH_REMATCH[1] * 10000 + BASH_REMATCH[2] * 100 + BASH_REMATCH[3] ))
}

# --- Preconditions ---------------------------------------------------------------------------------
step "Checking preconditions for $TAG ($VERSION_CODE)"
[[ "$(git symbolic-ref --short HEAD)" == "main" ]] || fail "not on main"
[[ -z "$(git status --porcelain)" ]] || fail "working tree isn't clean"
git fetch --quiet origin main --tags
[[ "$(git rev-parse HEAD)" == "$(git rev-parse origin/main)" ]] || fail "main isn't the same as origin/main (pull or push first)"
[[ -f keystore.properties ]] || fail "keystore.properties is missing (see README → Maintainers)"
git rev-parse -q --verify "refs/tags/$TAG" >/dev/null && fail "tag $TAG already exists"
LATEST_TAG="$(git tag --list 'v*' | while read -r t; do c="$(code_of "$t")" && echo "$c $t"; done | sort -n | tail -1 | cut -d' ' -f2)"
if [[ -n "$LATEST_TAG" ]]; then
  (( VERSION_CODE > $(code_of "$LATEST_TAG") )) || fail "versionCode $VERSION_CODE isn't higher than $LATEST_TAG's"
fi
grep -q "^## \[$VERSION_NAME\]" CHANGELOG.md || fail "CHANGELOG.md has no '## [$VERSION_NAME]' section"
if grep -q "^## \[$VERSION_NAME\] - Unreleased" CHANGELOG.md; then
  [[ "$MODE" == "publish" ]] && fail "CHANGELOG.md still says '## [$VERSION_NAME] - Unreleased': put the release date (YYYY-MM-DD) there and commit"
  echo "note: CHANGELOG.md still says Unreleased; --publish will refuse until it has the release date"
fi
echo "ok: main, clean, up to date, keystore.properties present, $TAG free, newer than ${LATEST_TAG:-no earlier tag}, changelog section present"

# --- Build -----------------------------------------------------------------------------------------
step "Building (clean check assembleRelease)"
./gradlew --no-configuration-cache clean check assembleRelease
if (( DEVICE_TESTS )); then
  [[ -n "$("$ADB" devices | sed -n '2,$p' | grep -w device || true)" ]] || fail "--with-device-tests: no device attached"
  ./gradlew connectedDebugAndroidTest
fi
APK="app/build/outputs/apk/release/app-release.apk"
[[ -f "$APK" ]] || fail "$APK wasn't produced (is keystore.properties filled in?)"

# --- Verify ----------------------------------------------------------------------------------------
step "Verifying the APK"
CERTS="$("$APKSIGNER" verify --verbose --print-certs "$APK")"
grep -q "^Verified using v2 scheme (APK Signature Scheme v2): true" <<<"$CERTS" || fail "not signed with scheme v2"
grep -q "^Verified using v3 scheme (APK Signature Scheme v3): true" <<<"$CERTS" || fail "not signed with scheme v3"
SIGNERS="$(grep -c 'certificate SHA-256 digest' <<<"$CERTS")"
[[ "$SIGNERS" == "1" ]] || fail "expected exactly one signer certificate, found $SIGNERS"
CERT="$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' <<<"$CERTS")"
[[ "$CERT" == "$EXPECTED_CERT_SHA256" ]] || fail "certificate SHA-256 is $CERT, expected $EXPECTED_CERT_SHA256 (wrong key or debug-signed)"
echo "ok: v2 + v3, certificate $CERT"

MANIFEST="$("$APKANALYZER" manifest print "$APK")"
# apkanalyzer puts each attribute on its own line: read the manifest as one line for multi-line elements.
FLAT="$(tr '\n' ' ' <<<"$MANIFEST")"
PERMS="$( (grep -o '<uses-permission[^>]*android:name="[^"]*"' <<<"$FLAT" || true) | sed 's/.*android:name="\([^"]*\)"/\1/' | sort)"
[[ -n "$PERMS" ]] || fail "couldn't read any permission from the manifest"
WANT="$(printf '%s\n' "${ALLOWED_PERMISSIONS[@]}" | sort)"
[[ "$PERMS" == "$WANT" ]] || fail "permissions differ from the allowlist:"$'\n'"$PERMS"
grep -q 'android:debuggable="true"' <<<"$MANIFEST" && fail "the APK is debuggable"
grep -q "package=\"$PACKAGE\"" <<<"$MANIFEST" || fail "package isn't $PACKAGE"
grep -q "android:versionCode=\"$VERSION_CODE\"" <<<"$MANIFEST" || fail "versionCode isn't $VERSION_CODE"
grep -q "android:versionName=\"$VERSION_NAME\"" <<<"$MANIFEST" || fail "versionName isn't $VERSION_NAME"
# apkanalyzer prints the resource id; the build's manifest check has already checked the file's content.
grep -q 'android:networkSecurityConfig="' <<<"$MANIFEST" || fail "networkSecurityConfig isn't set"
grep -q 'android:allowBackup="false"' <<<"$MANIFEST" || fail "allowBackup isn't false"
grep -q 'REQUEST_INSTALL_PACKAGES' <<<"$MANIFEST" && fail "REQUEST_INSTALL_PACKAGES must never be declared"
echo "ok: permissions exactly ${ALLOWED_PERMISSIONS[*]}; not debuggable; no backup; $PACKAGE $VERSION_NAME ($VERSION_CODE); network security config set"

# --- Copy out --------------------------------------------------------------------------------------
step "Writing dist/ and keeping the R8 mapping"
mkdir -p dist
OUT="dist/communis-$VERSION_NAME.apk"
cp "$APK" "$OUT"
(cd dist && shasum -a 256 "communis-$VERSION_NAME.apk" > "communis-$VERSION_NAME.apk.sha256")
MAPPING="app/build/outputs/mapping/release/mapping.txt"
[[ -f "$MAPPING" ]] || fail "R8 mapping.txt is missing"
mkdir -p "$MAPPINGS_DIR/$VERSION_NAME"
chmod 700 "$MAPPINGS_DIR"
[[ -e "$MAPPINGS_DIR/$VERSION_NAME/mapping.txt" && "$MODE" == "publish" ]] && fail "$MAPPINGS_DIR/$VERSION_NAME/mapping.txt already exists"
cp "$MAPPING" "$MAPPINGS_DIR/$VERSION_NAME/mapping.txt"
NOTES="dist/release-notes-$VERSION_NAME.md"
awk -v v="$VERSION_NAME" '
  $0 ~ "^## \\[" v "\\]" { on = 1; next }
  on && /^## \[/ { exit }
  on && /^\[[^]]+\]: / { next }
  on { print }
' CHANGELOG.md | sed -e '/./,$!d' > "$NOTES"
[[ -s "$NOTES" ]] || fail "the changelog section for $VERSION_NAME is empty"

SIZE="$(stat -f %z "$OUT" 2>/dev/null || stat -c %s "$OUT")"
cat <<EOF

Release $TAG is ready.
  APK          $OUT ($SIZE bytes)
  SHA-256      $(cut -d' ' -f1 "dist/communis-$VERSION_NAME.apk.sha256")
  Certificate  $CERT
  Permissions  ${ALLOWED_PERMISSIONS[*]}
  Mapping      $MAPPINGS_DIR/$VERSION_NAME/mapping.txt
  Notes        $NOTES
EOF

if [[ "$MODE" != "publish" ]]; then
  cat <<EOF

Dry run: nothing was tagged, pushed or published. With --publish this would:
  git tag -a $TAG -m "communis $VERSION_NAME"
  git push origin $TAG
  gh release create $TAG $OUT dist/communis-$VERSION_NAME.apk.sha256 --repo $REPO --title "communis $VERSION_NAME" --notes-file $NOTES
EOF
  exit 0
fi

# --- Publish ---------------------------------------------------------------------------------------
step "Publishing $TAG"
git tag -a "$TAG" -m "communis $VERSION_NAME"
git push origin "$TAG"
gh release create "$TAG" "$OUT" "dist/communis-$VERSION_NAME.apk.sha256" \
  --repo "$REPO" --title "communis $VERSION_NAME" --notes-file "$NOTES"
echo "Published $TAG: https://github.com/$REPO/releases/tag/$TAG"
