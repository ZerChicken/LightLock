#!/usr/bin/env bash
# Fails if the built APK declares any network-related permission.
# Usage: scripts/check-no-network-permission.sh path/to/app.apk
set -euo pipefail

apk="${1:?usage: $0 path/to/app.apk}"
[ -f "$apk" ] || { echo "APK not found: $apk" >&2; exit 2; }

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
aapt2="$(ls -1 "$sdk"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
[ -n "$aapt2" ] || { echo "aapt2 not found (set ANDROID_HOME)" >&2; exit 2; }

perms="$("$aapt2" dump permissions "$apk")"
echo "$perms"

forbidden='android.permission.(INTERNET|ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CHANGE_NETWORK_STATE|CHANGE_WIFI_STATE|NEARBY_WIFI_DEVICES|BLUETOOTH.*)'
if echo "$perms" | grep -Eq "$forbidden"; then
  echo "FAIL: the APK declares a network-related permission (LightLock must stay offline)." >&2
  echo "$perms" | grep -E "$forbidden" >&2
  exit 1
fi
echo "OK: no network-related permission."
