#!/usr/bin/env bash
# Fails if app/src/main/assets/cases.json is not the conversion of docs/cases.csv.
set -euo pipefail
tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
python3 -I scripts/cases-csv-to-json.py docs/cases.csv "$tmp" >/dev/null
if ! diff -q "$tmp" app/src/main/assets/cases.json >/dev/null; then
  echo "FAIL: cases.json is stale. Run: python3 -I scripts/cases-csv-to-json.py" >&2
  exit 1
fi
echo "OK: cases.json matches docs/cases.csv."
