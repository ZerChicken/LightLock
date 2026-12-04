#!/usr/bin/env bash
# The normal edition is the real app: it must carry none of the test tooling.
# Usage: scripts/check-normal-edition.sh path/to/LightLock.apk
set -euo pipefail

apk="${1:?usage: $0 path/to/LightLock.apk}"
[ -f "$apk" ] || { echo "APK not found: $apk" >&2; exit 2; }
status=0

# 1. No test assets.
if unzip -Z1 "$apk" | grep -E '^assets/(cases|routes|auto)\.json$'; then
  echo "FAIL: test assets found in the normal APK." >&2
  status=1
fi

# 2. No test code: the recorder, cases, routes, automatic run, export and its settings live in src/dev.
# (grep -c, not -q: with pipefail an early grep exit would turn the match into a SIGPIPE failure.)
for dex in $(unzip -Z1 "$apk" | grep -E '^classes[0-9]*\.dex$'); do
  hits="$(unzip -p "$apk" "$dex" | grep -aEc 'lightlock/(recorder|auto|cases|routes|export|settings)/|lightlock/accessibility/RecorderService' || true)"
  if [ "${hits:-0}" -gt 0 ]; then
    echo "FAIL: test code found in $dex of the normal APK." >&2
    status=1
  fi
done

# 3. No test permissions (vibration, wake lock), no network permission (checked by the other script).
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
aapt2="$(ls -1 "$sdk"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
if [ -n "$aapt2" ]; then
  if "$aapt2" dump permissions "$apk" | grep -E 'android.permission.(VIBRATE|WAKE_LOCK)'; then
    echo "FAIL: the normal APK declares a test-only permission." >&2
    status=1
  fi
fi

# 4. The normal service config keeps to the minimum: no key filtering, no gestures, and exactly the
# five event types the engine uses (a service that listens to more would be heavier for nothing).
config="app/src/normal/res/xml/accessibility_service_config.xml"
if grep -E 'canRequestFilterKeyEvents|canPerformGestures|typeAllMask|flagRequestFilterKeyEvents' "$config"; then
  echo "FAIL: $config asks for a test-only capability." >&2
  status=1
fi
types="$(grep -oE 'accessibilityEventTypes="[^"]*"' "$config" | sed -E 's/.*="(.*)"/\1/')"
if [ "$types" != "typeViewSelected|typeViewClicked|typeViewScrolled|typeWindowStateChanged|typeViewTextSelectionChanged" ]; then
  echo "FAIL: $config declares event types '$types' instead of the five the engine uses." >&2
  status=1
fi

[ "$status" -eq 0 ] && echo "OK: the normal edition has no test tooling."
exit "$status"
