#!/usr/bin/env python3
"""Fetch the pinned OpenCode musl rootfs (tar.zst) into oc assets.

Built locally with scripts/build-runtime-pack.py, published as an androc
release asset. CI only downloads and verifies it. RUNTIME_ROOTFS_URL can
override the release URL (mirrors/debug).
"""
import os
import subprocess
import sys

from fetch_common import DownloadError, download, sha256_file

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VER_FILE = os.path.join(ROOT, "runtime-pack.version")
SHA_FILE = os.path.join(ROOT, "runtime-pack.sha256")
DEST = os.path.join(ROOT, "app", "src", "oc", "assets", "runtime", "rootfs.tar.zst")
BASE_URL = ("https://github.com/a2heng/androc/releases/download/"
            "runtime-{ver}/rootfs.tar.zst")


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read().strip()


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
    if os.path.isfile(DEST) and sha256_file(DEST).lower() == want:
        validate(DEST)
        print("cached", DEST)
        return 0
    url = os.environ.get("RUNTIME_ROOTFS_URL") or BASE_URL.format(ver=ver)
    try:
        download(url, DEST, sha256=want, label="runtime rootfs")
    except DownloadError as e:
        raise SystemExit(str(e))
    validate(DEST)
    return 0


if __name__ == "__main__":
    sys.exit(main())
