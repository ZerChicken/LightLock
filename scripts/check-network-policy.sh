#!/usr/bin/env bash
# LightLock's network policy (docs/UPDATES.md): the one permission is INTERNET, used by one class that only
# reads from GitHub. Nothing else may touch the network, and nothing may be added that could send data.
#
#   scripts/check-network-policy.sh source            checks the sources and the build files
#   scripts/check-network-policy.sh apk path/to/apk   checks the permissions of a built APK
set -euo pipefail

mode="${1:?usage: $0 source | apk path/to/app.apk}"
client="update/GitHubClient.kt"
status=0

fail() {
  echo "FAIL: $*" >&2
  status=1
}

case "$mode" in
source)
  root="${2:-app/src}"

  # 1. Network classes of the platform or of a library appear in the client and nowhere else.
  net='java\.net\.(URL|HttpURLConnection|URLConnection|Socket|ServerSocket|DatagramSocket|InetAddress|http)\b|javax\.net|org\.apache\.http|okhttp|retrofit|ktor|volley|android\.net\.(http|ConnectivityManager|Network|wifi)|WebView|DownloadManager|WebSocket'
  while IFS= read -r f; do
    case "$f" in
    */"$client") ;;
    *) fail "network code outside $client: $f" ;;
    esac
  done < <(grep -rlE "$net" "$root" --include='*.kt' --include='*.java' || true)

  # 2. The client reads: one GET, no body, no cookie, no credential, no redirect left to the platform.
  file="$(find "$root" -path "*/$client" -type f | head -n 1)"
  [ -n "$file" ] || fail "$client not found"
  if [ -n "$file" ]; then
    code="$(grep -vE '^\s*(//|\*|/\*)' "$file")"
    echo "$code" | grep -qE 'requestMethod\s*=\s*"GET"' || fail "$client does not set the GET method"
    if echo "$code" | grep -E 'requestMethod\s*=\s*"(POST|PUT|PATCH|DELETE|HEAD|OPTIONS)"|doOutput\s*=\s*true|getOutputStream|\.outputStream|setFixedLengthStreamingMode|setChunkedStreamingMode|Cookie|Authorization|setDoOutput|instanceFollowRedirects\s*=\s*true|Hosts\.isAllowedUrl' >/tmp/policy-hits.$$ 2>&1; then
      # The allow-list call is required, everything else is forbidden.
      if grep -vE 'Hosts\.isAllowedUrl' /tmp/policy-hits.$$ | grep -q .; then
        fail "$client does something other than read:"
        grep -vE 'Hosts\.isAllowedUrl' /tmp/policy-hits.$$ >&2
      fi
    fi
    rm -f /tmp/policy-hits.$$
    echo "$code" | grep -qE 'Hosts\.isAllowedUrl' || fail "$client does not check the address against the allow-list"
    echo "$code" | grep -qE 'instanceFollowRedirects\s*=\s*false' || fail "$client lets the platform follow redirects unchecked"
  fi

  # 3. No networking, analytics or crash-reporting dependency.
  if grep -vhE '^\s*(//|#)' app/build.gradle.kts gradle/libs.versions.toml | grep -iE 'okhttp|retrofit|ktor|volley|firebase|analytics|crashlytics|sentry|play-services|acra|appcenter|datadog'; then
    fail "a networking, analytics or crash-reporting dependency was added."
  fi

  # 4. Clear-text traffic stays off, and no other network permission is declared.
  grep -q 'android:usesCleartextTraffic="false"' "$root/main/AndroidManifest.xml" || fail "usesCleartextTraffic is not false"
  if grep -hE 'android.permission.(ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CHANGE_NETWORK_STATE|CHANGE_WIFI_STATE|NEARBY_WIFI_DEVICES|BLUETOOTH)' "$root"/*/AndroidManifest.xml; then
    fail "a network-related permission other than INTERNET is declared."
  fi

  [ "$status" -eq 0 ] && echo "OK: network code is confined to $client, which only reads."
  ;;

apk)
  apk="${2:?usage: $0 apk path/to/app.apk}"
  [ -f "$apk" ] || { echo "APK not found: $apk" >&2; exit 2; }
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  aapt2="$(ls -1 "$sdk"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
  [ -n "$aapt2" ] || { echo "aapt2 not found (set ANDROID_HOME)" >&2; exit 2; }

  perms="$("$aapt2" dump permissions "$apk")"
  echo "$perms"
  forbidden='android.permission.(ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CHANGE_NETWORK_STATE|CHANGE_WIFI_STATE|NEARBY_WIFI_DEVICES|BLUETOOTH.*)'
  if echo "$perms" | grep -Eq "$forbidden"; then
    fail "the APK declares a network-related permission other than INTERNET:"
    echo "$perms" | grep -E "$forbidden" >&2
  fi
  [ "$status" -eq 0 ] && echo "OK: INTERNET is the only network-related permission."
  ;;

*)
  echo "usage: $0 source | apk path/to/app.apk" >&2
  exit 2
  ;;
esac

exit "$status"
