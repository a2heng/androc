#!/usr/bin/env bash
# 本地只构建 UI 调试发行包（localRelease）：release 压缩、体积小，debug 签名与
# `.debug` 后缀，和真正 release 共存；不构建 oc/apk 大包。
set -euo pipefail

cd "$(dirname "$0")/.."

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"

./gradlew :app:assembleUiLocalRelease --console=plain "$@"

APK=app/build/outputs/apk/ui/localRelease/app-ui-localRelease.apk
if [[ -f "$APK" ]]; then
  echo "UI localRelease APK: $APK"
fi
