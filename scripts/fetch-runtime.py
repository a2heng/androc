#!/usr/bin/env python3
"""Fetch the pinned OpenCode musl rootfs (tar.zst) into oc assets.

Built locally with scripts/build-runtime-pack.py, published as an androc
release asset. CI only downloads and verifies it. RUNTIME_ROOTFS_URL can
override the release URL (mirrors/debug).
"""
import hashlib
import os
import shutil
import subprocess
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VER_FILE = os.path.join(ROOT, "runtime-pack.version")
SHA_FILE = os.path.join(ROOT, "runtime-pack.sha256")
DEST = os.path.join(ROOT, "app", "src", "oc", "assets", "runtime", "rootfs.tar.zst")
BASE_URL = ("https://github.com/a2heng/androc/releases/download/"
            "runtime-{ver}/rootfs.tar.zst")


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


def validate(path):
    p1 = subprocess.Popen(["zstd", "-dc", path], stdout=subprocess.PIPE)
    p2 = subprocess.Popen(["tar", "-tf", "-"], stdin=p1.stdout,
                          stdout=subprocess.PIPE, text=True)
    if p1.stdout:
        p1.stdout.close()
    out, _ = p2.communicate()
    p1.wait()
    names = set(out.splitlines())
    for probe in ("rootfs/bin/sh", "rootfs/usr/bin/python3", "rootfs/usr/bin/node"):
        if probe not in names:
            raise SystemExit(f"rootfs missing {probe}")


def main():
    ver = read(VER_FILE)
    want = read(SHA_FILE).lower()
    if os.path.isfile(DEST) and sha256(DEST).lower() == want:
        validate(DEST)
        print("cached", DEST)
        return 0
    url = os.environ.get("RUNTIME_ROOTFS_URL") or BASE_URL.format(ver=ver)
    download(url, DEST)
    got = sha256(DEST).lower()
    if got != want:
        raise SystemExit(f"sha256 mismatch: got {got}, want {want}")
    validate(DEST)
    print("wrote", DEST, os.path.getsize(DEST), "bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
