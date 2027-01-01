---
name: Android Debug
description: Debug Android apps on-device with logcat, crash/ANR analysis, install/launch, and build-failure triage.
---

# Android Debug（设备上）

一切都在手机上运行。adb 用包内的静态 aarch64 版本：`/opt/android-sdk/platform-tools/adb`。

- 固定 `export ADB_MDNS=0`；无线调试端口每次变更时用 `scripts/wifi-adb.sh` 自动发现并验证（优先 `127.0.0.1:<端口>`，不依赖 Wi-Fi 休眠）。
- 脚本会重启脏 adb server、清掉失效连接，并校验 shell 可用；拿到 serial 后可 `export ANDROID_SERIAL="$SERIAL"` 给下面的脚本复用。

## 适用场景

- 应用能安装但一启动就崩溃或黑屏
- ANR / 界面卡死
- 构建成功但应用跑不起来
- 需要某个包的 logcat
- 需要安装并启动刚构建好的 APK

## 1. 让 adb 连到本机

最干净的方式是 Android 的**无线调试**：

1. 开发者选项 → 无线调试 → 打开（只需配对一次；端口变化后不用重新配对）。
2. 首次配对时点“使用配对码配对设备”，在手机上执行：

```sh
adb pair <device-ip>:<pair-port> <6-digit-code>
```

3. 日常直接运行仓库脚本（已自动处理端口、代理、mDNS 与 loopback）：

```sh
SERIAL=$(scripts/wifi-adb.sh)          # 需要快速重连可加 --no-scan
export ANDROID_SERIAL="$SERIAL"
adb -s "$SERIAL" shell echo ok
```

整个 shell 已在 syscall-shim 沙箱里，不需要 wrapper。脚本优先连接
`127.0.0.1:<port>`，避免 Wi-Fi 休眠导致 `device`/`offline` 假死；若连接
中断，重新运行脚本即可自动清理并恢复，不要手猜端口。

## 2. 安装并启动

```sh
bash <skill-dir>/scripts/install-run.sh /path/to/app-debug.apk com.example.app
```

脚本会安装、清空 logcat、启动 launcher activity、等几秒，
然后打印过滤后的日志。

## 3. 抓崩溃

```sh
bash <skill-dir>/scripts/logcat.sh com.example.app 15
bash <skill-dir>/scripts/crash.sh com.example.app
```

重点关注：

- `FATAL EXCEPTION` / `AndroidRuntime`
- `Process: com.example.app`
- `Caused by:` —— 真正的根因通常是最后一个 `Caused by`
- `ANR in com.example.app`
- native 层：`DEBUG`、`libc`、`signal 11 (SIGSEGV)`、`tombstone`

## 4. 构建失败

运行构建脚本，看第一个错误，而不是最后一行：

```sh
bash ~/.config/opencode-android/skills/android-build/scripts/build.sh <project> debug
```

本环境里的常见原因：

- `Failed to find Build Tools revision` → init 脚本强制 36.0.0；检查
  `/opt/android-sdk/build-tools/36.0.0/source.properties`
- `core-lambda-stubs.jar` missing → 工具链包不完整
- `aapt2` exec/format error → ABI 不对，或在 16 KB 设备上用了仅 4 KB 的 aapt2
- `java.io.tmpdir` missing → `$HOME/.cache/tmp` 没有被创建
- 依赖不在离线缓存 → 用 `OC_BUILD_ONLINE=1` 重试

## 5. 修复并验证

1. 读相关源码和完整堆栈。
2. 做最小改动。
3. 用 `android-build` 技能重新构建。
4. 重装，并重跑本技能的 logcat/crash 脚本。
5. 汇报根因、修复和所用命令；没有干净的 logcat/启动结果，
   就不要声称成功。

## 说明

- Android 10+ 限制应用读取其他应用的日志。通过无线调试使用内置 `adb`
  是受支持的路径；不要试图从应用沙箱里读
  `/dev/log/*`。
- logcat 抓取保持短小且带过滤；完整缓冲区非常大。
- 绝不要把日志里的 API key 或 token 贴出来。对 `sk-`、`ghp_`、`Bearer` 做脱敏。

## PC 侧调试 Androc 本体（开发者）

开发 Androc 自己时，用仓库里的调试台比反复装 APK 快：

```sh
scripts/phone-lab.sh doctor          # 设备、包、悬浮窗权限、42010
scripts/phone-lab.sh inventory apk   # PATH/工具/缺失项
scripts/phone-lab.sh view apk        # 当前界面 View 树（不用截图）
scripts/phone-lab.sh shell apk '...' # 在 shim 沙箱里执行
scripts/phone-lab.sh logs apk
```

只有 debug 构建会监听 `127.0.0.1:42010`（源码在 debug source set）；localRelease 和正式 release 都没有监听。
`phone-lab.sh` 会自动释放端口、adb forward、等待 `/health`，并给命令加超时，
避免子进程管道把调试会话挂死。不要用 adb 截屏看应用：用 `/view`、`/screenshot`、`/state`、`/sessions`。
