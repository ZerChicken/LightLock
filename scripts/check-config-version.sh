#!/usr/bin/env bash
# A configuration that changed must say so: its "version" has to grow, or the apps that already have the old
# one will never take the new one. Compares the file with its previous commit; nothing to check if it did not
# change, or on the first commit that has it.
set -euo pipefail

file="app/src/main/assets/config.json"
base="${1:-HEAD^}"

git rev-parse --verify --quiet "$base" >/dev/null || { echo "OK: no earlier commit to compare with."; exit 0; }
git cat-file -e "$base:$file" 2>/dev/null || { echo "OK: $file is new."; exit 0; }
if git diff --quiet "$base" HEAD -- "$file"; then
  echo "OK: $file did not change."
  exit 0
fi

version() { python3 -c 'import json,sys; print(json.load(sys.stdin)["version"])'; }
before="$(git show "$base:$file" | version)"
after="$(version <"$file")"
if [ "$after" -le "$before" ]; then
  echo "FAIL: $file changed but its version is still $after (it was $before): raise it." >&2
  exit 1
fi
echo "OK: $file version $before -> $after."
