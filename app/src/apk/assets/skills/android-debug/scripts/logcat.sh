#!/bin/sh
# Capture logcat for a package after launching it.
# Usage: logcat.sh <package> [seconds] [activity]
set -eu
# Everything runs inside the syscall-shim sandbox; no wrapper/re-exec is needed.
: "${HOME:?HOME is not set}"
: "${OC_ENGINE:=syscall-shim}"
PKG="${1:?usage: logcat.sh <package> [seconds] [activity]}"
SECS="${2:-12}"
ACT="${3:-}"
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

"$ADB" logcat -c
if [ -n "$ACT" ]; then
  "$ADB" shell am start -n "$ACT" >/dev/null
else
  "$ADB" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null
fi
echo "[debug] capturing ${SECS}s for $PKG..."
sleep "$SECS"
"$ADB" logcat -d -v threadtime | grep -E "$PKG|AndroidRuntime|FATAL|ANR in|libc|DEBUG|Choreographer" | tail -n 200 || true
