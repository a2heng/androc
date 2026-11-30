#!/usr/bin/env python3
"""Fetch the pinned Android toolchain pack (tar.zst) into apk assets.

The pack is built locally with scripts/build-android-pack.py and published to
the androc repository's release assets. CI only downloads and verifies it.
Set ANDROID_PACK_URL to override the default release URL (mirrors/debug).
"""
import hashlib
import os
import shutil
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VER_FILE = os.path.join(ROOT, "android-pack.version")
SHA_FILE = os.path.join(ROOT, "android-pack.sha256")
DEST = os.path.join(ROOT, "app", "src", "apk", "assets", "android", "pack.tar.zst")
BASE_URL = ("https://github.com/a2heng/androc/releases/download/"
            "android-{ver}/pack.tar.zst")


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read().strip()


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def download(url, dest):
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    part = dest + ".part"
    print("GET", url)
    req = urllib.request.Request(url, headers={"User-Agent": "androc"})
    proxy = (os.environ.get("HTTPS_PROXY") or os.environ.get("https_proxy")
             or os.environ.get("HTTP_PROXY") or os.environ.get("http_proxy"))
    opener = urllib.request.build_opener()
    if proxy:
        opener = urllib.request.build_opener(
            urllib.request.ProxyHandler({"https": proxy, "http": proxy}))
    with opener.open(req, timeout=900) as src, open(part, "wb") as out:
        shutil.copyfileobj(src, out, 1 << 20)
    os.replace(part, dest)


def main():
    ver = read(VER_FILE)
    want = read(SHA_FILE).lower()
    if os.path.isfile(DEST) and sha256(DEST).lower() == want:
        print("cached", DEST)
        return 0
    url = os.environ.get("ANDROID_PACK_URL") or BASE_URL.format(ver=ver)
    download(url, DEST)
    got = sha256(DEST).lower()
    if got != want:
        raise SystemExit(f"sha256 mismatch: got {got}, want {want}")
    print("wrote", DEST, os.path.getsize(DEST), "bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
