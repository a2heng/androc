#!/usr/bin/env python3
"""Build the bundled OpenCode musl rootfs locally (ARM64)."""

import argparse
import importlib.util
import json
import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MANIFEST = os.path.join(ROOT, "packs", "runtime", "manifest.json")

spec = importlib.util.spec_from_file_location(
    "android_pack_builder", os.path.join(ROOT, "scripts", "build-android-pack.py"))
common = importlib.util.module_from_spec(spec)
spec.loader.exec_module(common)


def validate_runtime(rootfs):
    script = (
        "set -e; cat /etc/alpine-release; uname -m; "
        "bash --version | head -1; node -v; python3 -V; git --version"
    )
    common.mount_chroot(rootfs)
    try:
        common.chroot(rootfs, script)
    finally:
        common.umount_chroot(rootfs)


def stage_pack(rootfs, manifest, install=False):
    version = manifest["version"]
    base = os.path.join(ROOT, ".cache", "packs", "runtime", version)
    out = os.path.join(base, "rootfs.tar.zst")
    tmp = out + ".tmp"
    if os.path.exists(tmp):
        os.remove(tmp)
    resolv = os.path.join(rootfs, "etc", "resolv.conf")
    if os.path.isfile(resolv):
        os.remove(resolv)
    common.umount_chroot(rootfs)
    common.log("pack", rootfs, "->", out)
    p1 = subprocess.Popen([
        "tar", "--sort=name", "--mtime=@0", "--owner=0", "--group=0",
        "--numeric-owner", "-C", base, "-cf", "-", "rootfs",
    ], stdout=subprocess.PIPE)
    p2 = subprocess.Popen(["zstd", "-19", "-T0", "-o", tmp], stdin=p1.stdout)
    if p1.stdout:
        p1.stdout.close()
    p2.wait()
    p1.wait()
    if p1.returncode != 0 or p2.returncode != 0:
        raise SystemExit("pack failed")
    os.replace(tmp, out)
    digest = common.file_hash(out)
    with open(out + ".sha256", "w", encoding="utf-8") as f:
        f.write(digest + "  " + os.path.basename(out) + "\n")
    result = dict(manifest)
    result["output"] = {
        "file": os.path.basename(out),
        "sha256": digest,
        "bytes": os.path.getsize(out),
    }
    with open(os.path.join(base, "manifest.out.json"), "w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=2)
        f.write("\n")
    if install:
        dst = os.path.join(ROOT, "app", "src", "oc", "assets", "runtime", "rootfs.tar.zst")
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        common.shutil.copy2(out, dst)
        with open(os.path.join(ROOT, "runtime-pack.version"), "w", encoding="utf-8") as f:
            f.write(version + "\n")
        with open(os.path.join(ROOT, "runtime-pack.sha256"), "w", encoding="utf-8") as f:
            f.write(digest + "\n")
        common.log("installed", dst)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--stage", choices=["base", "pack", "all"], default="all")
    ap.add_argument("--install", action="store_true")
    ap.add_argument("--validate", action="store_true")
    ap.add_argument("--validate-only", action="store_true")
    args = ap.parse_args()
    if os.geteuid() != 0:
        raise SystemExit("run as root: sudo python3 scripts/build-runtime-pack.py ...")
    manifest = json.load(open(MANIFEST, encoding="utf-8"))
    version = manifest["version"]
    rootfs = os.path.join(ROOT, ".cache", "packs", "runtime", version, "rootfs")
    if args.validate_only:
        validate_runtime(rootfs)
        return 0
    if args.stage in ("base", "all"):
        common.stage_base(rootfs, manifest)
    if args.validate:
        validate_runtime(rootfs)
    if args.stage in ("pack", "all"):
        out = stage_pack(rootfs, manifest, install=args.install)
        common.log("output", out)
    return 0


if __name__ == "__main__":
    sys.exit(main())
