#!/usr/bin/env bash
# Build the freestanding AArch64 syscall_shim loader from third_party/linux-syscall-shim.
# Uses the device's own Alpine gcc + GNU ld (no NDK required).
set -euo pipefail
cd "$(dirname "$0")/.."
SRC=third_party/linux-syscall-shim/syscall_shim.c
INC=third_party/linux-syscall-shim/include
OUT=app/src/main/jniLibs/arm64-v8a/libsyscall_shim.so
WORK=.cache/syscall_shim-build
mkdir -p "$WORK" "$(dirname "$OUT")"
gcc -O1 -ffreestanding -fno-builtin -fno-pie -fno-PIE \
  -U_FORTIFY_SOURCE -D_FORTIFY_SOURCE=0 -fno-stack-protector \
  -DPATH_MAX=4096 -I"$INC" -c "$SRC" -o "$WORK/syscall_shim.o"
gcc -static -nostdlib -nostartfiles -nodefaultlibs -no-pie \
  -Wl,-e,_start -Wl,-Ttext-segment=0x2000000000 \
  -Wl,-z,max-page-size=0x20000 -Wl,-s \
  -o "$OUT" "$WORK/syscall_shim.o"
file "$OUT"
readelf -h "$OUT" | grep -E 'Type|Entry'
python3 scripts/check-16kb.py "$OUT"
