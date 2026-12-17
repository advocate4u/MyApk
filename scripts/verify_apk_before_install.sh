#!/usr/bin/env bash
set -euo pipefail

APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
EXPECTED_PACKAGE="com.myapk.assistant"
REPORT="${2:-apk-preinstall-audit.txt}"

test -s "$APK" || { echo "APK missing or empty: $APK" >&2; exit 2; }
SDK_ROOT="${ANDROID_HOME:-/usr/local/lib/android/sdk}"
APKSIGNER="$(find "$SDK_ROOT/build-tools" -type f -name apksigner | sort -V | tail -n 1)"
APKANALYZER="$(find "$SDK_ROOT" -type f -name apkanalyzer | sort -V | tail -n 1)"
test -n "$APKSIGNER" && test -n "$APKANALYZER"

APP_ID="$("$APKANALYZER" manifest application-id "$APK")"
VERSION_CODE="$("$APKANALYZER" manifest version-code "$APK")"
VERSION_NAME="$("$APKANALYZER" manifest version-name "$APK")"
PERMISSIONS="$("$APKANALYZER" manifest permissions "$APK")"

{
  echo "APK: $APK"
  echo "SHA256: $(sha256sum "$APK" | awk '{print $1}')"
  echo "Application ID: $APP_ID"
  echo "Version code: $VERSION_CODE"
  echo "Version name: $VERSION_NAME"
  echo "APK size bytes: $(stat -c '%s' "$APK")"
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
echo "PASS: APK structure, package ID, strict no-network-permission policy and signature integrity verified."
echo "NOTE: Signature integrity does not prove update compatibility. Compare the SHA-256 certificate digest above with the certificate on the installed app before installing an update."
