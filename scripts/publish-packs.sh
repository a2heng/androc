#!/usr/bin/env bash
# Publish all locally available tool assets to the pinned toolpacks-<version> release.
# CI/release consume this release via scripts/fetch-toolpacks.py (never rebuild packs).
set -euo pipefail
cd "$(dirname "$0")/.."

ver="$(tr -d '[:space:]' < toolpacks.version)"
tag="toolpacks-${ver}"
rver="$(tr -d '[:space:]' < runtime-pack.version)"
aver="$(tr -d '[:space:]' < android-pack.version)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT

copy_asset() {
  src="$1"; dst="$2"
  [ -f "$src" ] || { echo "missing $src" >&2; exit 2; }
  cp "$src" "$out/$dst"
}

copy_asset ".cache/packs/runtime/$rver/rootfs.tar.zst" runtime-rootfs.tar.zst
copy_asset ".cache/packs/android/$aver/pack.tar.zst" android-pack.tar.zst
copy_asset app/src/oc/assets/runtime/oc-tools.tar.zst oc-tools.tar.zst
copy_asset app/src/apk/assets/android/gradle-deps.tar.zst gradle-deps.tar.zst
copy_asset app/src/apk/assets/android/sdk-meta.tar.zst sdk-meta.tar.zst
copy_asset app/src/oc/jniLibs/arm64-v8a/libopencode2_bin.so opencode-arm64-musl
copy_asset opencode.version opencode.version
( cd "$out" && sha256sum $(ls | grep -v '^SHA256SUMS.txt$') > SHA256SUMS.txt )

if ! gh release view "$tag" >/dev/null 2>&1; then
  gh release create "$tag" --title "Tool packs $tag" \
    --notes "Prebuilt toolpacks consumed by scripts/fetch-toolpacks.py." --prerelease
fi
gh release upload "$tag" "$out"/* --clobber
cat "$out/SHA256SUMS.txt"
echo "published $tag (copy the checksums into toolpacks.sha256)"
