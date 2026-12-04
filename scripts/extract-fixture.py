#!/usr/bin/env python3
"""Shrinks a recorded session (docs/FORMAT.md) to the lines the engine tests replay.

Keeps the markers, the automatic actions, the tab-selection and activity-change events, and
the clicks whose source is a tab or an Explorer grid cell, reduced to time, delivery lag, type,
class and source view id. No Instagram text is
ever in a session, so nothing sensitive can end up in a fixture.

Usage: extract-fixture.py <session.jsonl> <fixture.jsonl>
"""
import json
import sys

KEEP = {"TYPE_VIEW_SELECTED", "TYPE_WINDOW_STATE_CHANGED"}
CLICK_SOURCES = {
    "feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab",
    "layout_container", "grid_card_layout_container", "image_preview", "image_button",
}
PREFIX = "com.instagram.android:id/"


def main(src, dst):
    out = []
    with open(src, encoding="utf-8") as f:
        for line in f:
            try:
                row = json.loads(line)
            except ValueError:
                continue
            kind = row.get("k")
            if kind == "m":
                out.append({"k": "m", "t": row["t"], "case": row.get("case")})
            elif kind == "a":
                out.append({key: row[key] for key in ("k", "t", "do", "id", "dir", "ok", "via", "ms") if key in row})
            elif kind == "e" and (
                row.get("type") in KEEP
                or (
                    row.get("type") == "TYPE_VIEW_CLICKED"
                    and ((row.get("src") or {}).get("id") or "").removeprefix(PREFIX) in CLICK_SOURCES
                )
            ):
                source = (row.get("src") or {}).get("id") or ""
                out.append({
                    "k": "e",
                    "t": row["t"],
                    "et": row.get("et"),
                    "lag": row.get("lag"),
                    "type": row["type"].replace("TYPE_", ""),
                    "cls": row.get("cls"),
                    "src": source.removeprefix(PREFIX),
                })
    with open(dst, "w", encoding="utf-8") as f:
        for row in out:
            f.write(json.dumps(row, separators=(",", ":")) + "\n")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
