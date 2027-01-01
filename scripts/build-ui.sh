#!/usr/bin/env bash
# 本地只构建 UI 调试发行包（localRelease）：release 压缩、体积小，debug 签名与
# `.debug` 后缀，和真正 release 共存；不构建 oc/apk 大包。
set -euo pipefail

cd "$(dirname "$0")/.."

if [[ -z "${ANDROID_HOME:-}" ]]; then
  if [[ -d /opt/android-sdk ]]; then ANDROID_HOME=/opt/android-sdk; else ANDROID_HOME="$HOME/Android/Sdk"; fi
fi
export ANDROID_HOME
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"

# 手机 apk 环境：JVM 需要 fixexec 垫片；优先用包内 Gradle 9.9.1 直接启动，
# 避免 gradle wrapper 去网上拉 9.9.4 和缺少 aapt2 override 的问题。
if [[ -f /usr/local/lib/fixexec.so && -z "${LD_PRELOAD:-}" ]]; then
  export LD_PRELOAD=/usr/local/lib/fixexec.so
fi
# Android seccomp 下 JDK posix_spawn helper 会崩；FORK 让 Gradle/Java 子进程稳定启动。
case " ${JAVA_TOOL_OPTIONS:-} " in
  *-Djdk.lang.Process.launchMechanism=*) ;;
  *) export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Djdk.lang.Process.launchMechanism=FORK" ;;
esac

GRADLE_MAIN=/opt/gradle/gradle-9.9.1/lib/gradle-gradle-cli-main-9.9.1.jar
JAVA=/usr/lib/jvm/java-21-openjdk/bin/java
AAPT2="$ANDROID_HOME/build-tools/36.0.0/aapt2"
if [[ -f "$GRADLE_MAIN" && -x "$JAVA" && -x "$AAPT2" ]]; then
  TMPDIR_BUILD="$HOME/.cache/tmp"
  mkdir -p "$TMPDIR_BUILD" "$HOME/.cache" 2>/dev/null || true
  export TMPDIR="$TMPDIR_BUILD"
  if [[ ! -f local.properties ]]; then
    printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties
  fi
  INIT="$HOME/.cache/androc-init.gradle"
  cat > "$INIT" <<'EOF'
allprojects { p ->
    ['com.android.application', 'com.android.library'].each { id ->
        p.plugins.withId(id) {
            def a = p.extensions.findByName('android')
            if (a != null) {
                a.buildToolsVersion = '36.0.0'
            }
        }
    }
}
EOF
  "$JAVA" \
    -Djdk.lang.Process.launchMechanism=FORK \
    -Djava.io.tmpdir="$TMPDIR_BUILD" \
    -classpath "$GRADLE_MAIN" \
    org.gradle.launcher.GradleMain \
    --no-daemon --console=plain \
    -I "$INIT" \
    -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8 -Djava.io.tmpdir=$TMPDIR_BUILD -Djdk.lang.Process.launchMechanism=FORK" \
    -Pandroid.suppressUnsupportedCompileSdk=37 \
    -Pandroid.aapt2FromMavenOverride="$AAPT2" \
    :app:assembleUiLocalRelease "$@"
else
  ./gradlew :app:assembleUiLocalRelease --console=plain "$@"
fi

APK=app/build/outputs/apk/ui/localRelease/app-ui-localRelease.apk
if [[ -f "$APK" ]]; then
  echo "UI localRelease APK: $APK"
fi
