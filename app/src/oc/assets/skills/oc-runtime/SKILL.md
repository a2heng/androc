---
name: OC Runtime
description: OC runtime (syscall-shim + Alpine musl rootfs): tool inventory, paths, compilation, and device debugging.
---

# OC Runtime

OC 版把 Alpine 3.24（musl）+ syscall-shim（`libsyscall_shim.so`，seccomp-BPF + SIGSYS）打进 APK，agent 的 shell 直接跑在 rootfs 里；没有 proot 回退。
`$HOME` 是 App 私有目录（不是 `/sdcard`），重启/升级 App 不会丢。

## 固定路径

| 用途 | 路径 |
|---|---|
| 统一环境 | `/opt/androc/env.sh`（`PATH`、`PAGER`、`umask`） |
| 系统工具 | `/usr/bin`、`/usr/sbin`、`/bin`、`/sbin` |
| runtime/shim 库 | `/opt/androc/lib`（bind 到 `nativeLibraryDir`，含 `libsyscall_shim.so`/opencode/依赖库） |
| 用户 home | `$HOME`（`/data/data/<包名>/files/home`） |
| 临时目录 | `/tmp`（rootfs 内，可丢；`$TMPDIR=/tmp`） |

内核是手机内核（aarch64），不要在容器里执行 x86_64 二进制。

## 已内置的工具

基础：bash、coreutils、findutils、grep/sed/awk、git 2.54、curl、wget、openssh
（ssh/scp/sftp）、tar、unzip、xz、zstd、less、tree、file、whois、traceroute。

运行时：python3 3.14 + pip、node 24 + npm/npx、opencode 自带 bun。

扩展（随 APK 的 `runtime/oc-tools.tar.zst` 首次启动解压）：

- 搜索/处理：`rg`、`fd`、`jq`、`yq`、`fzf`、`bat`、`shellcheck`、`zip`、`rsync`
- 编译：`gcc` / `g++` 15.2、`make`、`cmake` 4.2、`ninja`、`pkgconf`
- 运维：`openssl`、`git-lfs`、`htop`、`tmux`、`lsof`

实测（syscall-shim 调试环境，通过调试 API `/shell`）：
- 可用：`python3`（含 ssl/sqlite3/pip/subprocess）、`node`（`node -e`/`npm -v` 正常）、`gcc`/`g++`/`make`/`cmake`/`ninja`、`git`（含 `git-lfs`）、`ssh`、`rg`、`fd`、`jq`、`yq`、`fzf`、`bat`、`shellcheck`、`zip`/`unzip`/`tar`/`xz`/`zstd`/`rsync`、`openssl`、`curl`/`wget`、`adb`、`aapt`/`aapt2`、`apksigner`/`zipalign`、`df`、`htop`、`tmux`、`lsof`、`file`、`less`、`top`（自定义）。
- Java：`java`/`javac`/`jar` 必须带 `LD_PRELOAD=/usr/local/lib/fixexec.so`（`/opt/androc/env.sh` 不导出它；`android-build` 的 `build.sh` 会自动注入）。去掉后报 `Failed to mark memory page as executable`。
- Gradle：带 `LD_PRELOAD` + `JAVA_TOOL_OPTIONS=-Djdk.lang.Process.launchMechanism=FORK` 可用（`build.sh` 已内置）；`--no-daemon` 仍会 fork 一个单次 Gradle/Kotlin 子 JVM，FORK 机制避免 Android seccomp 下 `jspawnhelper` 崩溃。Gradle 构建本身可用，不要再按旧文档直接判定环境不支持。
- BusyBox applet：`tree`、`whois`、`traceroute` 可用基本调用，但不支持 `--version`，`tree` 不支持 `-L`/`-d` 等选项；用 `find`/`fd` 替代高级遍历。
- 旧排查里的 `node/npm`、`git-lfs`、`ssh` 失败已随 syscall-shim 的 `readlinkat`/`getcwd` NUL 修复消失；`node/npm`、`git-lfs` 现可直接用。`/tmp/opencode` 下的临时 JS 引擎/Node21 绕过不属于仓库能力，不要依赖。

常见缺失（不要假设可用）：独立 `bun`、`clang`、`vmstat`、`ss`、`strace`、`gdb`、`tcpdump`、`w`；需要时用替代工具（opencode 内置 bun；网络用 `netstat`/`ip`；调试用 logcat/错误输出）。`/tmp/opencode` 下的临时 JS 引擎/Node21 绕过不属于仓库能力，不要依赖。

自检：

```sh
. /opt/androc/env.sh
for c in git python3 node npm rg fd jq make gcc g++ cmake ninja zip rsync; do
  printf '%-8s %s\n' "$c" "$(command -v "$c" || echo MISSING)"
done
```

## 编译示例

```sh
cat > hello.c <<'EOF'
#include <stdio.h>
int main(void) { puts("hello"); return 0; }
EOF
gcc -O2 hello.c -o hello && ./hello
```

C++ 用 `g++`；CMake 项目：

```sh
cmake -S . -B build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build build
```

Node 原生模块（node-gyp）需要的 `make` / `g++` / `python3` 都已就位。

## 用户与 ssh

App 的 uid 会在启动时写入 `/etc/passwd` / `/etc/group`（用户名 `androc`），
`ssh`、`pip install --user`、`getpwuid` 不再报 `No user exists for uid`。

## 网络

- HTTP(S) 统一走 App 的 `LocalNetworkProxy`（`HTTP(S)_PROXY`），域名由 Android netd 解析；
  `curl` / `git` / `pip` / `npm` 以及 OpenCode 的 `fetch`（旧名 `webfetch`，权限名仍为 `webfetch`）访问任意域名可用。
- `/etc/hosts` 只固定 `opencode.ai` / `models.opencode.ai`，不影响其它域名。
- 不要直接改 `/etc/resolv.conf`；它由 App 每次启动重写。

## 真机调试

本地终端打开时会自动 `source /opt/androc/env.sh`，`PATH`、`JAVA_HOME` 等已经就绪，
不需要先手输 source。在 App 内直接跑最直接。PC 侧需要配合时：

```sh
# 设备已 adb 连接（debug 版才开 127.0.0.1:42010）
scripts/phone-lab.sh doctor
scripts/phone-lab.sh inventory oc
scripts/phone-lab.sh shell oc 'uname -a; echo $PATH'
```

`phone-lab.sh` 会自动释放 42010、转发端口、等待 `/health`，并给命令加超时，
避免子进程管道把会话挂死。调试 API 只在 debug 构建的 debug source set 中编译；
localRelease / 正式 release 没有 42010、42100 监听。

## 注意

- **不要用 `apk add` 扩工具**：运行时没有联网仓库索引，扩展工具应打进 APK 的
  `runtime/oc-tools.tar.zst`（见 `scripts/build-oc-tools.sh`）。
- `/sdcard` 在 shim 里按 `SyscallShimRuntime` 的绑定可见；项目放 `$HOME/workspace`，需要共享时用 App 的文件页。
- 根路径按 DSH 风格绑定 `/data/data`、`/data/user`、`/data`、`/storage/emulated/0`、`/storage`、`/sdcard`；`$HOME` 同时保留 `/data/data` ↔ `/data/user/0` 别名。
- 下载大文件用 `curl -L -C -`，不要假设有桌面浏览器。
