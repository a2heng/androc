#!/bin/sh
# Print crash / ANR entries for a package from the crash and main buffers.
# Usage: crash.sh <package>
set -eu
# Everything runs inside the syscall-shim sandbox; no wrapper/re-exec is needed.
: "${HOME:?HOME is not set}"
: "${OC_ENGINE:=syscall-shim}"
PKG="${1:?usage: crash.sh <package>}"
ADB="${ADB:-/opt/android-sdk/platform-tools/adb}"
[ -x "$ADB" ] || ADB="${PREFIX:-$HOME/../usr}/bin/adb"
[ -x "$ADB" ] || ADB="$HOME/toolchain/platform-tools/adb"
[ -x "$ADB" ] || ADB="$(command -v adb 2>/dev/null || true)"
[ -x "$ADB" ] || { echo "adb not found; expected /opt/android-sdk/platform-tools/adb" >&2; exit 2; }
# 可显式关闭 mDNS，规避部分环境下 adb server 启动 mDNS 失败
export ADB_MDNS="${ADB_MDNS:-0}"

"$ADB" devices | grep -q "device$" || {
  echo "no adb device. Enable Wireless debugging, pair and connect first." >&2
  exit 3
}

echo "===== crash buffer ====="
"$ADB" logcat -d -b crash -v threadtime | tail -n 200 || true
echo
echo "===== main: FATAL / ANR / $PKG ====="
"$ADB" logcat -d -v threadtime | grep -E "FATAL EXCEPTION|AndroidRuntime|ANR in|$PKG|Caused by|signal [0-9]+" | tail -n 200 || true
