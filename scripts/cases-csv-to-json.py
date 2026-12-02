#!/usr/bin/env python3
"""Converts docs/cases.csv into the app asset app/src/main/assets/cases.json.

Usage: python3 -I scripts/cases-csv-to-json.py [csv] [json]
The CI runs scripts/check-cases-json.sh, which fails if the committed asset is stale.
"""
import csv
import json
import sys

COLUMNS = {
    "ID": "id",
    "Scénario": "scenario",
    "Comportement attendu": "expected",
    "Priorité": "priority",
    "À valider sur le A23": "toValidate",
    "Catégorie": "category",
    "Observé sur le A23": "observed",
}


def convert(csv_path: str) -> str:
    with open(csv_path, encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f))
    cases = []
    for row in rows:
        case = {key: (row.get(col) or "").strip() for col, key in COLUMNS.items()}
        if not case["id"]:
            continue
        cases.append(case)
    ids = [c["id"] for c in cases]
    if len(ids) != len(set(ids)):
        raise SystemExit("duplicate case ids in " + csv_path)
    return json.dumps(cases, ensure_ascii=False, indent=1) + "\n"


if __name__ == "__main__":
    src = sys.argv[1] if len(sys.argv) > 1 else "docs/cases.csv"
    dst = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/cases.json"
    text = convert(src)
    with open(dst, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)
    print(f"{dst}: {text.count(chr(10))} lines")
