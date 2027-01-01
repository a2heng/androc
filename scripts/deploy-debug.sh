#!/usr/bin/env bash
# 构建 UI 本地调试发行包（localRelease：release 压缩 + debug 身份/图标内部红色代码文字）
# 并安装到手机（默认安装到唯一在线的设备）。它只打 UI 包，与正式 release 共存。
#
# 用法：
#   scripts/deploy-debug.sh                  # 构建 + 安装到第一台在线设备
#   scripts/deploy-debug.sh 192.168.0.101:36439
#   scripts/deploy-debug.sh --no-build        # 只安装已有 APK
#   scripts/deploy-debug.sh 192.168.0.101:36439 --launch
#
# 无线调试用 scripts/wifi-adb.sh 自动发现/重连（loopback 优先，固定 ADB_MDNS=0）。
set -euo pipefail

cd "$(dirname "$0")/.."

SERIAL=""
BUILD=1
LAUNCH=0
for arg in "$@"; do
  case "$arg" in
    --no-build) BUILD=0 ;;
    --launch) LAUNCH=1 ;;
    -*) echo "未知参数：$arg" >&2; exit 2 ;;
    *) SERIAL="$arg" ;;
  esac
done

if [[ -f /opt/androc/env.sh ]]; then
  export ADB_MDNS="${ADB_MDNS:-0}"
fi
if [[ -z "${ANDROID_HOME:-}" ]]; then
  if [[ -d /opt/android-sdk ]]; then ANDROID_HOME=/opt/android-sdk; else ANDROID_HOME="$HOME/Android/Sdk"; fi
fi
export ANDROID_HOME
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"

if [[ -z "$SERIAL" ]]; then
  if [[ -x scripts/wifi-adb.sh ]]; then
    SERIAL="$(scripts/wifi-adb.sh 2>/dev/null || true)"
  fi
  if [[ -z "$SERIAL" ]]; then
    SERIAL="$(adb devices 2>/dev/null | awk 'NR>1 && $2=="device" {print $1; exit}')"
  fi
fi
if [[ -z "$SERIAL" ]]; then
  echo "没有在线的设备：运行 scripts/wifi-adb.sh 连接无线调试" >&2
  exit 1
fi

if (( BUILD )); then
  ./scripts/build-ui.sh
fi

APK=app/build/outputs/apk/ui/localRelease/app-ui-localRelease.apk
if [[ ! -f "$APK" ]]; then
  echo "找不到 $APK，先不带 --no-build 跑一次" >&2
  exit 1
fi

adb -s "$SERIAL" install -r "$APK"
echo "已安装到 $SERIAL"

if (( LAUNCH )); then
  adb -s "$SERIAL" shell am start -n \
    com.a2heng.androc.ui.debug/com.a2heng.androc.MobileFrontendActivity
fi
