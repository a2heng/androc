#!/bin/sh
# Install and launch an APK, then print the first log lines for its package.
# Usage: install-run.sh <apk> <package> [activity]
set -eu
# Everything runs inside the syscall-shim sandbox; no wrapper/re-exec is needed.
: "${HOME:?HOME is not set}"
: "${OC_ENGINE:=syscall-shim}"
APK="${1:?usage: install-run.sh <apk> <package> [activity]}"
PKG="${2:?usage: install-run.sh <apk> <package> [activity]}"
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
  echo "  $ADB pair <device-ip>:<pair-port> <code>" >&2
  echo "  $ADB connect <device-ip>:<connect-port>" >&2
  exit 3
}

echo "[debug] installing $APK"
"$ADB" install -r -t "$APK"
"$ADB" logcat -c
if [ -n "$ACT" ]; then
  "$ADB" shell am start -n "$ACT"
else
  "$ADB" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null
fi
sleep 4
echo "[debug] logcat for $PKG"
"$ADB" logcat -d -v threadtime | grep -E "$PKG|AndroidRuntime|FATAL|ANR in|libc|DEBUG" | tail -n 120 || true
