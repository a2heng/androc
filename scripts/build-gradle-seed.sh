#!/usr/bin/env bash
# Generate the APK flavor's offline Gradle dependency cache:
#   app/src/apk/assets/android/gradle-deps.tar.zst
#
# Contents only include caches/modules-2 (AGP 9.5.1 + minimal Android project
# deps), extracted to mobile $HOME/.gradle so `--offline` builds work.
# Requires Android SDK (platform 37.0/build-tools 36.0.0) and Gradle 9.9.1
# (bundled in the Android pack; `GRADLE_BIN` can override).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FIXTURE="$ROOT/scripts/fixtures/offline-apk"
OUT="$ROOT/app/src/apk/assets/android/gradle-deps.tar.zst"
WORK="$ROOT/build/gradle-seed"
SDK="${GRADLE_SEED_SDK:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
AAPT2="${AAPT2_OVERRIDE:-$SDK/build-tools/36.0.0/aapt2}"

GRADLE_BIN="${GRADLE_BIN:-}"
if [ -z "$GRADLE_BIN" ]; then
  for cand in \
    "$(dirname "$SDK")/gradle/gradle-9.9.1/bin/gradle" \
    "/opt/gradle/gradle-9.9.1/bin/gradle"; do
    if [ -x "$cand" ]; then GRADLE_BIN="$cand"; break; fi
  done
fi
if [ -z "$GRADLE_BIN" ]; then
  GRADLE_BIN="$(command -v gradle || true)"
fi

[ -d "$FIXTURE" ] || { echo "missing fixture $FIXTURE" >&2; exit 2; }
[ -n "$GRADLE_BIN" ] && [ -x "$GRADLE_BIN" ] || { echo "Gradle 9.9.1 binary not found (set GRADLE_BIN or GRADLE_SEED_SDK)" >&2; exit 2; }
[ -x "$AAPT2" ] || { echo "aapt2 not found: $AAPT2" >&2; exit 2; }

rm -rf "$WORK"
mkdir -p "$WORK"

echo "[1/3] warm cache (online) with $GRADLE_BIN"
rm -rf "$FIXTURE/.gradle" "$FIXTURE/app/build"
( cd "$FIXTURE" &&
  GRADLE_USER_HOME="$WORK" ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK" \
    "$GRADLE_BIN" --no-daemon --console=plain \
      -Pandroid.aapt2FromMavenOverride="$AAPT2" assembleDebug >"$WORK/build.log" 2>&1 ) ||
  { tail -40 "$WORK/build.log" >&2; exit 2; }

echo "[2/3] pack modules-2"
mkdir -p "$WORK/pack/.gradle/caches"
cp -a "$WORK/caches/modules-2" "$WORK/pack/.gradle/caches/"
mkdir -p "$(dirname "$OUT")"
tar --zstd -cf "$OUT" -C "$WORK/pack" .gradle
ls -lh "$OUT"

echo "[3/3] self-check: extract + offline build"
CHECK="$WORK/check"
mkdir -p "$CHECK"
tar --zstd -xf "$OUT" -C "$CHECK"
rm -rf "$FIXTURE/.gradle" "$FIXTURE/app/build"
( cd "$FIXTURE" &&
  GRADLE_USER_HOME="$CHECK/.gradle" ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK" \
    "$GRADLE_BIN" --offline --no-daemon --console=plain \
      -Pandroid.aapt2FromMavenOverride="$AAPT2" assembleDebug >"$WORK/offline.log" 2>&1 ) ||
  { tail -40 "$WORK/offline.log" >&2; exit 2; }
echo "offline build ok: $FIXTURE/app/build/outputs/apk/debug/app-debug.apk"
