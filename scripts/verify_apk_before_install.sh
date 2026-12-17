#!/usr/bin/env bash
set -euo pipefail

APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
EXPECTED_PACKAGE="com.myapk.assistant"
REPORT="${2:-apk-preinstall-audit.txt}"
INSTALLED_APK="${3:-}"

test -s "$APK" || { echo "APK missing or empty: $APK" >&2; exit 2; }
SDK_ROOT="${ANDROID_HOME:-/usr/local/lib/android/sdk}"
APKSIGNER="$(find "$SDK_ROOT/build-tools" -type f -name apksigner | sort -V | tail -n 1)"
APKANALYZER="$(find "$SDK_ROOT" -type f -name apkanalyzer | sort -V | tail -n 1)"
test -n "$APKSIGNER" && test -n "$APKANALYZER"

apk_metadata() {
  local file="$1"
  printf '%s\n' "$("$APKANALYZER" manifest application-id "$file")"
  printf '%s\n' "$("$APKANALYZER" manifest version-code "$file")"
  printf '%s\n' "$("$APKANALYZER" manifest version-name "$file")"
}
signer_digest() {
  "$APKSIGNER" verify --verbose --print-certs "$1" |
    sed -nE 's/.*certificate SHA-256 digest: ([[:xdigit:]]+).*/\1/p' |
    tr '[:upper:]' '[:lower:]' | sort -u
}

APP_ID="$("$APKANALYZER" manifest application-id "$APK")"
VERSION_CODE="$("$APKANALYZER" manifest version-code "$APK")"
VERSION_NAME="$("$APKANALYZER" manifest version-name "$APK")"
PERMISSIONS="$("$APKANALYZER" manifest permissions "$APK")"
CANDIDATE_SIGNERS="$(signer_digest "$APK")"
test -n "$CANDIDATE_SIGNERS" || { echo "FAIL: unable to read APK signer certificate digest" >&2; exit 5; }

{
  echo "APK: $APK"
  echo "SHA256: $(sha256sum "$APK" | awk '{print $1}')"
  echo "Application ID: $APP_ID"
  echo "Version code: $VERSION_CODE"
  echo "Version name: $VERSION_NAME"
  echo "APK size bytes: $(stat -c '%s' "$APK")"
  echo "Signer certificate SHA-256 digest(s):"
  printf '%s\n' "$CANDIDATE_SIGNERS"
  echo
  echo "Declared permissions:"
  printf '%s\n' "$PERMISSIONS"
  echo
  echo "Signing certificate verification:"
  "$APKSIGNER" verify --verbose --print-certs "$APK"
} | tee "$REPORT"

test "$APP_ID" = "$EXPECTED_PACKAGE" || {
  echo "FAIL: package ID mismatch; expected $EXPECTED_PACKAGE" >&2
  exit 3
}
if printf '%s\n' "$PERMISSIONS" | grep -Eq 'android.permission.(INTERNET|ACCESS_NETWORK_STATE)'; then
  echo "FAIL: APK requests a network permission (INTERNET or ACCESS_NETWORK_STATE)" >&2
  exit 4
fi
"$APKSIGNER" verify "$APK"

if [[ -n "$INSTALLED_APK" ]]; then
  test -s "$INSTALLED_APK" || { echo "Installed APK reference missing or empty: $INSTALLED_APK" >&2; exit 6; }
  INSTALLED_ID="$("$APKANALYZER" manifest application-id "$INSTALLED_APK")"
  INSTALLED_VERSION="$("$APKANALYZER" manifest version-code "$INSTALLED_APK")"
  INSTALLED_SIGNERS="$(signer_digest "$INSTALLED_APK")"
  {
    echo
    echo "Installed APK comparison:"
    echo "Installed APK: $INSTALLED_APK"
    echo "Installed application ID: $INSTALLED_ID"
    echo "Installed version code: $INSTALLED_VERSION"
    echo "Installed signer certificate SHA-256 digest(s):"
    printf '%s\n' "$INSTALLED_SIGNERS"
  } | tee -a "$REPORT"

  test "$INSTALLED_ID" = "$EXPECTED_PACKAGE" || {
    echo "FAIL: installed APK package ID does not match $EXPECTED_PACKAGE" >&2
    exit 7
  }
  test -n "$INSTALLED_SIGNERS" || { echo "FAIL: unable to read installed APK signer digest" >&2; exit 8; }
  [[ "$CANDIDATE_SIGNERS" == "$INSTALLED_SIGNERS" ]] || {
    echo "FAIL: signing certificate mismatch. Android will reject this update; use the original signing key. Do not uninstall the existing app to work around this." >&2
    exit 9
  }
  [[ "$VERSION_CODE" -ge "$INSTALLED_VERSION" ]] || {
    echo "FAIL: version downgrade ($VERSION_CODE < $INSTALLED_VERSION); Android may reject this update." >&2
    exit 10
  }
  echo "PASS: package ID, signing certificate and version ordering are update-compatible." | tee -a "$REPORT"
else
  echo "NOTE: update compatibility is not proven. To compare, extract the currently installed base APK and pass it as argument 3."
fi

echo "PASS: APK structure, package ID, strict no-network-permission policy and signature integrity verified."
echo "NOTE: This audit does not disable, pause or replace Google Play Protect. Android may still scan the APK during installation."
