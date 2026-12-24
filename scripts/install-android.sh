#!/usr/bin/env bash
# Installs LightLock on a phone connected over USB (USB debugging enabled).
#
# Usage: scripts/install-android.sh [--normal] [--enable-service] [path/to/LightLock.apk]
#
# Two editions: the development one (default, with the test tooling) and, with --normal, the
# real app. Without an APK path, downloads the latest build of the chosen edition from GitHub.
# - installs (or updates) the app with `adb install -r`;
# - allows "restricted settings" for it (Android 13+), so the accessibility switch is usable;
# - with --enable-service, also switches the accessibility service on, keeping the services
#   that are already enabled.
set -euo pipefail

NS="io.github.zerchicken.lightlock"   # code package: the service class names
APP="zerchicken.lightlock"             # application id of the real app (the dev one adds ".dev")
BASE="https://github.com/ZerChicken/LightLock/releases/latest/download"

enable_service=0
normal=0
apk=""
for arg in "$@"; do
  case "$arg" in
    --enable-service) enable_service=1 ;;
    --normal) normal=1 ;;
    -h|--help) sed -n '2,11p' "$0"; exit 0 ;;
    *) apk="$arg" ;;
  esac
done

if [ "$normal" -eq 1 ]; then
  PKG="$APP"
  SERVICE="$PKG/$NS.accessibility.LightLockService"
  URL="$BASE/LightLock.apk"
else
  PKG="$APP.dev"
  SERVICE="$PKG/$NS.accessibility.RecorderService"
  URL="$BASE/LightLock-dev.apk"
fi

command -v adb >/dev/null || { echo "adb not found. Install Android platform-tools first." >&2; exit 1; }

if [ -z "$apk" ]; then
  apk="$(mktemp -d)/LightLock.apk"
  echo "Downloading $URL"
  curl -fL --output "$apk" "$URL"
fi
[ -f "$apk" ] || { echo "APK not found: $apk" >&2; exit 1; }

devices="$(adb devices | awk 'NR>1 && $2=="device"{print $1}')"
[ "$(echo "$devices" | grep -c .)" -eq 1 ] || {
  echo "Expected exactly one connected device, found:" >&2
  adb devices >&2
  exit 1
}

echo "Installing…"
adb install -r "$apk"

echo "Allowing restricted settings (Android 13+; ignored on older versions)…"
adb shell cmd appops set "$PKG" ACCESS_RESTRICTED_SETTINGS allow >/dev/null 2>&1 || true

if [ "$enable_service" -eq 1 ]; then
  current="$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')"
  case "$current" in
    *"$SERVICE"*) echo "Accessibility service already enabled." ;;
    ""|null) adb shell settings put secure enabled_accessibility_services "$SERVICE" ;;
    *) adb shell settings put secure enabled_accessibility_services "$current:$SERVICE" ;;
  esac
  adb shell settings put secure accessibility_enabled 1
  echo "Accessibility service enabled."
else
  echo "Next: Settings > Accessibility > Downloaded apps > LightLock (enregistreur), then switch it on."
fi

echo "Done."
