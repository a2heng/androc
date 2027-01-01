#!/usr/bin/env python3
"""Fetch the pinned Android toolchain pack (tar.zst) into apk assets.

The pack is built locally with scripts/build-android-pack.py and published to
the androc repository's release assets. CI only downloads and verifies it.
Set ANDROID_PACK_URL to override the default release URL (mirrors/debug).
"""
import os
import sys

from fetch_common import DownloadError, download, sha256_file

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VER_FILE = os.path.join(ROOT, "android-pack.version")
SHA_FILE = os.path.join(ROOT, "android-pack.sha256")
DEST = os.path.join(ROOT, "app", "src", "apk", "assets", "android", "pack.tar.zst")
BASE_URL = ("https://github.com/a2heng/androc/releases/download/"
            "android-{ver}/pack.tar.zst")


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read().strip()


def main():
    ver = read(VER_FILE)
    want = read(SHA_FILE).lower()
    if os.path.isfile(DEST) and sha256_file(DEST).lower() == want:
        print("cached", DEST)
        return 0
    url = os.environ.get("ANDROID_PACK_URL") or BASE_URL.format(ver=ver)
    try:
        download(url, DEST, sha256=want, label="android pack")
    except DownloadError as e:
        raise SystemExit(str(e))
    return 0


if __name__ == "__main__":
    sys.exit(main())
