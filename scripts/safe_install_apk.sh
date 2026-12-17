#!/usr/bin/env bash
# Safe update installer: compare package identity, version and signing certificate
# against the app already installed on the connected Android device before install.
set -euo pipefail

APK="${1:-}"
if [[ -z "$APK" || ! -s "$APK" ]]; then
  echo "Usage: $0 path/to/MyAssist.apk" >&2
  exit 2
fi
APK="$(cd -- "$(dirname -- "$APK")" && pwd)/$(basename -- "$APK")"
SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
EXPECTED_PACKAGE="com.myapk.assistant"
REPORT="${APK}.install-audit.txt"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

command -v adb >/dev/null || { echo "FAIL: Android platform-tools (adb) are required." >&2; exit 3; }

if [[ -n "${ADB_SERIAL:-}" ]]; then
  DEVICE="$ADB_SERIAL"
  adb -s "$DEVICE" get-state >/dev/null
else
  mapfile -t DEVICES < <(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
  if [[ "${#DEVICES[@]}" -ne 1 ]]; then
    echo "FAIL: connect exactly one authorized Android device, or set ADB_SERIAL." >&2
    exit 4
  fi
  DEVICE="${DEVICES[0]}"
fi
ADB=(adb -s "$DEVICE")

installed_base_apk() {
  local remote
  remote="$("${ADB[@]}" shell pm path "$EXPECTED_PACKAGE" 2>/dev/null | tr -d '\r' | sed -n 's/^package://p' | head -n 1)"
  if [[ -z "$remote" ]]; then
    return 1
  fi
  "${ADB[@]}" pull "$remote" "$TMP_DIR/installed.apk" >/dev/null || return 2
  printf '%s\n' "$TMP_DIR/installed.apk"
}

echo "Device: $DEVICE"
echo "Candidate: $APK"

if INSTALLED_APK="$(installed_base_apk)"; then
  echo "Existing MyAssist installation found. Checking update compatibility before install…"
  bash "$SCRIPT_DIR/verify_apk_before_install.sh" "$APK" "$REPORT" "$INSTALLED_APK"
  echo "Installing as an in-place update. No uninstall or data wipe will be attempted."
  "${ADB[@]}" install -r "$APK"
else
  STATUS=$?
  if [[ "$STATUS" -ne 1 ]]; then
    echo "FAIL: could not safely inspect the installed MyAssist package." >&2
    exit "$STATUS"
  fi
  echo "MyAssist is not installed. Auditing candidate before first install…"
  bash "$SCRIPT_DIR/verify_apk_before_install.sh" "$APK" "$REPORT"
  "${ADB[@]}" install "$APK"
fi

# Re-read the installed base APK and verify the installed package still matches the candidate.
POST_INSTALL_APK="$TMP_DIR/post-install.apk"
REMOTE_POST="$("${ADB[@]}" shell pm path "$EXPECTED_PACKAGE" 2>/dev/null | tr -d '\r' | sed -n 's/^package://p' | head -n 1)"
if [[ -z "$REMOTE_POST" ]]; then
  echo "FAIL: package path unavailable after installation." >&2
  exit 5
fi
"${ADB[@]}" pull "$REMOTE_POST" "$POST_INSTALL_APK" >/dev/null
bash "$SCRIPT_DIR/verify_apk_before_install.sh" "$APK" "$REPORT" "$POST_INSTALL_APK"
echo "PASS: MyAssist installed and verified on $DEVICE."
echo "Audit report: $REPORT"
echo "Android may still run its own package/Play Protect scan during installation."
