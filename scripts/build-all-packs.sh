#!/usr/bin/env bash
# Build every bundled pack locally, in ARM64 userlands.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ "$(id -u)" -ne 0 ]; then
  echo "run as root: sudo scripts/build-all-packs.sh" >&2
  exit 1
fi
python3 scripts/build-runtime-pack.py --stage all --install --validate
python3 scripts/build-android-pack.py --stage all --install --validate
echo "all packs built and installed"
