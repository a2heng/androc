---
name: Android Build
description: Build, sign, and locate Android APKs on-device with Gradle, JDK 21, and the bundled Android SDK.
---

# Android Build（设备上）

这台手机就是构建机：JDK、SDK、Gradle、aapt2 全在 android 包里，构建在本地完成。

## 一次构建

```sh
bash ~/.config/opencode-android/skills/android-build/scripts/build.sh <项目目录> debug
```

脚本会设置 `JAVA_HOME`、`ANDROID_HOME`、`PATH`、`LD_PRELOAD` 与
`JAVA_TOOL_OPTIONS=-Djdk.lang.Process.launchMechanism=FORK`（避免 Android seccomp 下
JDK spawn helper 崩溃），强制 `buildToolsVersion 36.0.0` 和包内 `aapt2`，然后用包内
Gradle 直接启动 GradleMain；项目不需要 `gradlew`。

产物位置随 flavor/buildType 不同，例如 `app/build/outputs/apk/<flavor>/<buildType>/app-<flavor>-<buildType>.apk`，不要固定找 `app-debug.apk`。
构建 Androc 自己默认用 `localRelease`（release 压缩 + debug 身份），需要调试 API 时才打 `debug`；JVM 必须带 `LD_PRELOAD=/usr/local/lib/fixexec.so`。

## 环境

| 项 | 路径 |
|---|---|
| JDK 21 | `/usr/lib/jvm/java-21-openjdk` |
| SDK | `/opt/android-sdk`（platform 37、build-tools 36.0.0） |
| Gradle 9.9.1 | `/opt/gradle/gradle-9.9.1` |
| 环境脚本 | `/opt/androc/env.sh`（`PATH` 等；**不导出 `LD_PRELOAD`**，`build.sh` 会自动补 `/usr/local/lib/fixexec.so`） |
| Gradle 缓存 | `$HOME/.gradle`，所有项目共享 |

AGP 9 从 Maven 取自己的 x86_64 aapt2；脚本已用
`-Pandroid.aapt2FromMavenOverride` 指向包内静态 aarch64 `aapt2`。

## 依赖缓存

APK 版首次启动会把预置的 Gradle 依赖缓存解压到 `$HOME/.gradle/caches/modules-2`
（AGP 9.5.1 + 最小 Java 项目依赖）。如果项目需要更新版本的 AGP/Kotlin/Compose（如 Androc 需要 AGP 9.5.3、Kotlin 2.5.0），第一次构建仍需联网下载：

```sh
OC_BUILD_ONLINE=0 bash ~/.config/opencode-android/skills/android-build/scripts/build.sh . debug
```

只有新增了预置缓存里没有的库、或换用其它 AGP 版本时，才需要联网跑一次，
之后继续离线。缓存由 `android/gradle-deps.tar.zst` 提供，升级 APK 时整体替换。

缓存目录较大时：

```sh
bash <skill-dir>/scripts/clean-caches.sh            # 临时文件
bash <skill-dir>/scripts/clean-caches.sh --builds   # 再清项目 build/.gradle
bash <skill-dir>/scripts/clean-caches.sh --all      # 再清依赖缓存
```

## 16 KB 对齐

构建脚本会调用 `check-16kb.py` 审核产物。native `.so` 的对齐由依赖本身决定；
最终 APK 用 `zipalign -P 16` 对齐。严格模式：`ANDROC_16KB_STRICT=1`。

## 常见错误

| 现象 | 处理 |
|---|---|
| `Failed to find target android-37.0` | 确认 `/opt/android-sdk/platforms/android-37.0` 下有 `android.jar`、`source.properties`、`build.prop`、`core-for-system-modules.jar` |
| `Failed to find Build Tools revision 36.0.0` | 确认 build-tools 目录里有 `source.properties` |
| `Installed Build Tools ... corrupted` | 确认 `core-lambda-stubs.jar` 存在 |
| `Failed to mark memory page as executable` | 确认 `LD_PRELOAD=/usr/local/lib/fixexec.so`（`env.sh` 不导出它，用 build.sh 或手动 export） |
| `Failed to exec spawn helper` / `Could not start .../java` | 缺少 `JAVA_TOOL_OPTIONS=-Djdk.lang.Process.launchMechanism=FORK` 或 `LD_PRELOAD=/usr/local/lib/fixexec.so`；用 `build.sh` 会自动设置，不要手拼 Gradle 命令 |
| `Could not accept remote connection: Operation not permitted` | 旧版 shim 未把 aarch64 `accept(202)` 转成 `accept4(242)`；升级到包含该修复的运行时 |
| `SDK location not found` | 脚本会写 `local.properties`；删掉项目里旧的 `sdk.dir` |
| `AAPT2 Daemon startup failed` | 用脚本的 `-Pandroid.aapt2FromMavenOverride`，不要手拼 Gradle 命令 |
| Gradle 被系统杀掉 | 降低 `-Xmx`、关掉其它重负载应用后重试 |
