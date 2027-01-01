#!/usr/bin/env python3
"""Fetch prebuilt toolpacks release assets into flavor asset directories.

Pinned by toolpacks.version (release tag toolpacks-<version>) and
toolpacks.sha256 (SHA-256 of every asset). CI/release builds only call this
script; they never rebuild packs, Gradle seed, oc-tools or sdk-meta.

Usage:
  python3 scripts/fetch-toolpacks.py                  # all assets
  python3 scripts/fetch-toolpacks.py --only octools   # one group/asset
  python3 scripts/fetch-toolpacks.py --flavor apk     # only what apk needs
  python3 scripts/fetch-toolpacks.py --verify-only
"""
import argparse
import os
import subprocess
import sys

from fetch_common import DownloadError, download, sha256_file

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VER_FILE = os.path.join(ROOT, "toolpacks.version")
SHA_FILE = os.path.join(ROOT, "toolpacks.sha256")
BASE_URL = "https://github.com/a2heng/androc/releases/download/toolpacks-{ver}/{name}"
OPENCODE_VERSION_ASSET = "opencode.version"

# asset name -> (destination relative to repo, group, validation probes)
ASSETS = {
    "opencode-arm64-musl": (
        "app/src/oc/jniLibs/arm64-v8a/libopencode2_bin.so",
        "oc",
        None,
    ),
    "runtime-rootfs.tar.zst": (
        "app/src/oc/assets/runtime/rootfs.tar.zst",
        "oc",
        ("rootfs/bin/sh", "rootfs/usr/bin/python3", "rootfs/usr/bin/node"),
    ),
    "oc-tools.tar.zst": (
        "app/src/oc/assets/runtime/oc-tools.tar.zst",
        "oc",
        ("opt/androc/env.sh", "usr/bin/rg", "usr/bin/cmake"),
    ),
    "android-pack.tar.zst": (
        "app/src/apk/assets/android/pack.tar.zst",
        "apk",
        (
            "rootfs/opt/android-sdk/platforms/android-37.0/android.jar",
            "rootfs/opt/android-sdk/build-tools/36.0.0/aapt2",
        ),
    ),
    "gradle-deps.tar.zst": (
        "app/src/apk/assets/android/gradle-deps.tar.zst",
        "apk",
        (".gradle/caches/modules-2",),
    ),
    "sdk-meta.tar.zst": (
        "app/src/apk/assets/android/sdk-meta.tar.zst",
        "apk",
        ("opt/android-sdk/platforms/android-37.0/package.xml",),
    ),
}

GROUPS = {
    "opencode": ["opencode-arm64-musl"],
    "runtime": ["runtime-rootfs.tar.zst"],
    "android": ["android-pack.tar.zst"],
    "octools": ["oc-tools.tar.zst"],
    "oc-tools": ["oc-tools.tar.zst"],
    "gradle-deps": ["gradle-deps.tar.zst"],
    "sdk-meta": ["sdk-meta.tar.zst"],
    "oc": ["opencode-arm64-musl", "runtime-rootfs.tar.zst", "oc-tools.tar.zst"],
    "apk": [
        "opencode-arm64-musl",
        "runtime-rootfs.tar.zst",
        "oc-tools.tar.zst",
        "android-pack.tar.zst",
        "gradle-deps.tar.zst",
        "sdk-meta.tar.zst",
    ],
}


def read_checksums():
    wanted = {}
    with open(SHA_FILE, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = line.split()
            if len(parts) != 2:
                raise SystemExit(f"bad toolpacks.sha256 line: {line}")
            digest, name = parts
            if len(digest) != 64 or any(c not in "0123456789abcdefABCDEF" for c in digest):
                raise SystemExit(f"bad sha256 for {name}")
            wanted[name] = digest.lower()
    return wanted


def validate_tar(path, probes):
    p1 = subprocess.Popen(
        ["zstd", "-dc", path],
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
    )
    p2 = subprocess.Popen(
        ["tar", "-tf", "-"],
        stdin=p1.stdout,
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
        text=True,
    )
    if p1.stdout:
        p1.stdout.close()
    names = set()
    for line in p2.stdout:
        item = line.strip()
        while item.startswith("./"):
            item = item[2:]
        item = item.rstrip("/")
        if item:
            names.add(item)
    p2.wait()
    p1.wait()
    if p1.returncode != 0 or p2.returncode != 0:
        raise DownloadError(f"invalid tar.zst: {path}")
    for probe in probes:
        want = probe
        while want.startswith("./"):
            want = want[2:]
        want = want.rstrip("/")
        if want not in names:
            raise DownloadError(f"{path} missing {probe}")


def validate_asset(name, path, probes):
    if name == "opencode-arm64-musl":
        if os.path.getsize(path) < 50 * 1024 * 1024:
            raise DownloadError(f"opencode binary too small: {path}")
        with open(path, "rb") as f:
            if f.read(4) != b"\x7fELF":
                raise DownloadError(f"not an ELF binary: {path}")
        return
    if probes:
        validate_tar(path, probes)


def select_assets(only, flavor):
    if only:
        out = []
        for item in only.split(","):
            item = item.strip()
            if not item:
                continue
            if item in GROUPS:
                out.extend(GROUPS[item])
            elif item in ASSETS:
                out.append(item)
            else:
                raise SystemExit(f"unknown asset/group: {item}")
        return list(dict.fromkeys(out))
    if flavor in ("ui", "all", ""):
        return list(ASSETS) if flavor != "ui" else []
    if flavor in GROUPS:
        return list(GROUPS[flavor])
    raise SystemExit(f"unknown flavor/group: {flavor}")


def verify_opencode_version(tag_url_base, checksums):
    repo_ver = open(os.path.join(ROOT, "opencode.version"), encoding="utf-8").read().strip()
    want = checksums.get(OPENCODE_VERSION_ASSET)
    if not want:
        raise SystemExit(f"{OPENCODE_VERSION_ASSET} missing from toolpacks.sha256")
    dest = os.path.join(ROOT, ".cache", "toolpacks", OPENCODE_VERSION_ASSET)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    url = tag_url_base + "/" + OPENCODE_VERSION_ASSET
    download(url, dest, sha256=want, label=OPENCODE_VERSION_ASSET)
    built_ver = open(dest, encoding="utf-8").read().strip()
    if built_ver != repo_ver:
        raise SystemExit(
            f"toolpacks opencode.version is {built_ver!r} but repo opencode.version is {repo_ver!r}; "
            "run the arm64 Tool Packs workflow to refresh toolpacks pins")
    print(f"ok opencode.version={built_ver}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", help="comma-separated asset names or groups (oc/runtime/android/octools/gradle-deps/sdk-meta/opencode/apk)")
    ap.add_argument("--flavor", default="all", choices=["all", "ui", "oc", "apk"])
    ap.add_argument("--verify-only", action="store_true")
    ap.add_argument("--no-validate", action="store_true")
    args = ap.parse_args()

    ver = open(VER_FILE, encoding="utf-8").read().strip()
    if not ver:
        raise SystemExit("toolpacks.version is empty")
    checksums = read_checksums()
    tag = os.environ.get("TOOLPACKS_TAG") or f"toolpacks-{ver}"
    base = os.environ.get("TOOLPACKS_URL", "").rstrip("/")
    tag_url_base = (base if base else f"https://github.com/a2heng/androc/releases/download/toolpacks-{ver}")
    names = select_assets(args.only, args.flavor)
    if not names:
        print("no assets requested")
        return 0
    if not args.verify_only:
        verify_opencode_version(tag_url_base, checksums)

    for name in names:
        if name not in ASSETS:
            raise SystemExit(f"not a toolpacks asset: {name}")
        if name not in checksums:
            raise SystemExit(f"{name} missing from toolpacks.sha256")
        dest_rel, group, probes = ASSETS[name]
        dest = os.path.join(ROOT, dest_rel)
        want = checksums[name]
        if args.verify_only:
            if not os.path.isfile(dest):
                raise SystemExit(f"missing {dest}")
            got = sha256_file(dest)
            if got.lower() != want:
                raise SystemExit(f"sha256 mismatch for {dest}: got {got}, want {want}")
            if not args.no_validate:
                validate_asset(name, dest, probes)
            print(f"ok {dest_rel}")
            continue
        if os.path.isfile(dest) and sha256_file(dest).lower() == want:
            try:
                if not args.no_validate:
                    validate_asset(name, dest, probes)
                print(f"cached {dest_rel}", flush=True)
                continue
            except Exception as e:
                print(f"cached file invalid ({e}), refetching {dest_rel}", file=sys.stderr)
        url = (base + "/" + name) if base else BASE_URL.format(ver=ver, name=name)
        try:
            download(url, dest, sha256=want, label=name,
                     check=(None if args.no_validate else (lambda p, n=name, pr=probes: validate_asset(n, p, pr))))
        except DownloadError as e:
            raise SystemExit(f"{name}: {e}")
        if name == "opencode-arm64-musl":
            os.chmod(dest, 0o755)
    return 0


if __name__ == "__main__":
    sys.exit(main())
