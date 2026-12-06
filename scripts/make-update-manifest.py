#!/usr/bin/env python3
"""Writes the update manifest of one release (docs/UPDATES.md).

    make-update-manifest.py --repo ZerChicken/LightLock --tag build-43 --serial 43 \
        --version 0.19 --version-code 43 \
        --apk normal=dist/LightLock.apk --apk dev=dist/LightLock-dev.apk \
        --file app/src/main/assets/config.json --out dist/manifest.json

The manifest names the release's folder, the app version, the hash and size of each APK, and the hash, size,
version and minimum app version of each data file. A data file's `version` and `minApp` are read from the
file itself (it is the same file the app carries built in). The output is compact JSON written once, byte for
byte, because that is what gets signed: sign the file, never a re-serialisation of it.
"""
import argparse
import hashlib
import json
import os
import re
import sys

MAX_APK = 40 * 1024 * 1024
MAX_FILE = 64 * 1024
FILE_NAME = re.compile(r"[A-Za-z0-9._-]{1,64}")
VERSION = re.compile(r"\d{1,4}\.\d{1,4}")


def digest(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest(), os.path.getsize(path)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--repo", required=True)
    p.add_argument("--tag", required=True)
    p.add_argument("--serial", type=int, required=True)
    p.add_argument("--version", required=True, help="versionName without the -dev suffix, MAJOR.MINOR")
    p.add_argument("--version-code", type=int, required=True)
    p.add_argument("--apk", action="append", default=[], metavar="EDITION=PATH")
    p.add_argument("--file", action="append", default=[], metavar="PATH", help="a data file, listed under its own name")
    p.add_argument("--out", required=True)
    a = p.parse_args()

    if not VERSION.fullmatch(a.version):
        sys.exit(f"bad version: {a.version}")
    if not re.fullmatch(r"[A-Za-z0-9._-]{1,64}", a.tag):
        sys.exit(f"bad tag: {a.tag}")
    if a.serial < 1:
        sys.exit("serial must be positive")

    apks = {}
    for item in a.apk:
        edition, _, path = item.partition("=")
        if edition not in ("normal", "dev"):
            sys.exit(f"unknown edition: {edition}")
        sha, size = digest(path)
        if not 0 < size <= MAX_APK:
            sys.exit(f"{path}: size {size} out of range")
        apks[edition] = {"sha256": sha, "size": size}

    files = {}
    for path in a.file:
        name = os.path.basename(path)
        if not FILE_NAME.fullmatch(name) or name.startswith("."):
            sys.exit(f"bad file name: {name}")
        sha, size = digest(path)
        if not 0 < size <= MAX_FILE:
            sys.exit(f"{path}: size {size} out of range")
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
        version = data.get("version")
        min_app = data.get("minApp", "0.0")
        if not isinstance(version, int) or isinstance(version, bool) or version < 1:
            sys.exit(f"{path}: needs an integer 'version' of 1 or more")
        if not isinstance(min_app, str) or not VERSION.fullmatch(min_app):
            sys.exit(f"{path}: bad 'minApp'")
        files[name] = {"version": version, "minApp": min_app, "sha256": sha, "size": size}

    manifest = {
        "format": 1,
        "serial": a.serial,
        "base": f"https://github.com/{a.repo}/releases/download/{a.tag}/",
        "app": {"versionName": a.version, "versionCode": a.version_code, "apks": apks},
        "files": files,
    }
    with open(a.out, "w", encoding="utf-8", newline="") as f:
        f.write(json.dumps(manifest, separators=(",", ":"), ensure_ascii=True))
    print(f"wrote {a.out}: serial {a.serial}, app {a.version}, {len(apks)} apk(s), {len(files)} file(s)")


if __name__ == "__main__":
    main()
