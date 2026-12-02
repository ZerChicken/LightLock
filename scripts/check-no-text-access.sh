#!/usr/bin/env bash
# LightLock never reads text shown by Instagram. Accessibility code must live in a
# package directory named "accessibility" and may not touch text-like node properties,
# except in the single audited file TabLabelCapture.kt.
set -euo pipefail

root="${1:-app/src/main}"
allowed='TabLabelCapture.kt'

# Text-bearing accessibility properties (Kotlin property and Java getter forms).
pattern='\b(getText|getContentDescription|getHintText|getTooltipText|getPaneTitle|getStateDescription|getError|getLabeledBy)\b|\.(text|contentDescription|hintText|tooltipText|paneTitle|stateDescription|error)\b|event\.(text|contentDescription)|\.getText\(\)|\.text\s*[,)=\s]'

files="$(find "$root" -type f \( -name '*.kt' -o -name '*.java' \) -path '*/accessibility/*' ! -name "$allowed" 2>/dev/null || true)"
if [ -z "$files" ]; then
  echo "OK: no accessibility sources yet."
  exit 0
fi

status=0
while IFS= read -r f; do
  # Ignore comment-only lines.
  if grep -nE "$pattern" "$f" | grep -vE '^[0-9]+:\s*(//|\*|/\*)' ; then
    echo "FAIL: text access in $f (only $allowed may read node text)." >&2
    status=1
  fi
done <<< "$files"

[ "$status" -eq 0 ] && echo "OK: no text access outside $allowed."
exit "$status"
