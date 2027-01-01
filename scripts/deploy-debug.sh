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
# 无线调试端口每次开关都会变：连不上时用
#   nmap -Pn -p 30000-65000 --open -T4 192.168.0.101
# 无线调试端口每次开关会变：用无线调试页显示的端口或扫描设备局域网 IP 的监听端口，
# 再 `adb connect <设备IP>:<端口>`；部分环境可设置 ADB_MDNS=0 规避 mDNS 启动问题。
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
  SERIAL="$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')"
fi
if [[ -z "$SERIAL" ]]; then
  echo "没有在线的设备：先 adb connect <ip:port>（无线端口每次会变）" >&2
  exit 1
fi
if [[ "$SERIAL" == *:* ]]; then
  adb connect "$SERIAL" >/dev/null 2>&1 || true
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
