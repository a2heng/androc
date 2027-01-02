# 运行时、路径与内置包

Androc 只有一个运行时：**syscall-shim（`libsyscall_shim.so`，seccomp-BPF + SIGSYS）+ Alpine musl rootfs**。
没有 proot、ptrace 或 namespace。所有目录都在 App 私有目录内，`files/home` 就是 `$HOME`；
shim 把 `$HOME` 按原绝对路径 bind 进 rootfs，宿主和沙箱里看到的是同一路径。
Android 工具链在同一个 rootfs 内通过 `/opt/androc/env.sh` 使用。

## 1. 三个发行版

| 发行版 | applicationId 后缀 | APK 内容 | 体积（约） | 用途 |
|---|---|---|---:|---|
| `ui` | `.ui` | 只有 UI | 8 MB | 远程客户端：连接电脑/局域网/远程 opencode，不带 runtime |
| `oc` | （无） | UI + OpenCode 二进制 + musl rootfs + oc-tools | 350 MB | 本机开箱即用，首次启动解压 rootfs |
| `apk` | `.apk` | `oc` + Android 工具链（JDK 21、SDK 37、Gradle 9.9.1、静态 aarch64 build-tools、android skills） | 1 GB | 手机内直接编译 Android 项目 |

组合关系固定：`ui` = UI；`oc` = UI + OC + Runtime；`apk` = UI + OC + Runtime + Android 编译环境。
新增工具或环境层时先判断属于哪一层；三个 flavor 可并存安装，共用代码，数据目录按 applicationId 隔离。
`applicationId` 为 `com.a2heng.androc`（debug `.debug`，beta `.beta`，ui/apk 再加 flavor 后缀）。

## 2. `files/`、`$HOME` 与挂载

`<files>` = `Context.getFilesDir()`；`LocalRuntime.homeDir()` 返回 `<files>/home` 的 canonical path。

| 路径 | 内容 / 作用 |
|---|---|
| `<files>/home` | `$HOME`，workspace、会话、配置、skills |
| `<files>/runtime-core/rootfs/` | oc/apk 内置 runtime，只解压一次；marker `.installed-v2` |
| `<files>/packs/android/builtin/` | apk 内置 Android 包：`skills/` + `rootfs/`；marker `.installed-v1` |
| `<files>/packs/<id>/<ver>/` | 兼容旧安装的目录包 |
| `<files>/logs/androc.log` | 应用与运行时日志，512 KB 轮转；`native-runtime.log` 为原生运行时日志 |
| `<files>/lib/` | loader 库目录 |
| `cache/tmp` | `TMPDIR`（缓存目录，可丢） |

`$HOME` 布局：

| 路径 | 作用 |
|---|---|
| `$HOME/workspace` | 默认项目根 |
| `$HOME/.config/opencode` | `opencode.jsonc`、`tools/`、`skills/` |
| `$HOME/.config/opencode-android` | `OPENCODE_CONFIG_DIR`：`opencode.json` + `skills/` |
| `$HOME/.local/share` / `.cache` / `.local/state` / `.run` | XDG 目录 |
| `$HOME/.oc-etc/hosts`、`resolv.conf` | 每次启动重写并 bind 到 `/etc/hosts`、`/etc/resolv.conf` |
| `$HOME/.gitconfig` | 启动时追加 `[safe] directory = *` |

`nativeLibraryDir` 是唯一允许 `exec` 的目录，随安装/升级变化，只能运行时读取。

### rootfs 来源与优先级

`MuslRootfs.dir(ctx)` 按顺序取第一个存在的 rootfs：

| 顺序 | 路径 | 来源 |
|---:|---|---|
| 1 | `<files>/packs/android/builtin/rootfs` | apk flavor 内置 Android 包 |
| 2 | `<files>/packs/android/<ver>/rootfs` | 兼容旧安装（`<ver>` 取字典序最大） |
| 3 | `<files>/runtime/<ver>/rootfs` | 兼容旧运行时目录 |
| 4 | `<files>/runtime-core/rootfs` | oc/apk 内置 runtime |
| 5 | `<files>/packs/runtime-core/<ver>/rootfs` | 兼容旧包 |

### syscall-shim 挂载与环境

`SyscallShimRuntime.command` 按“更具体优先、根最后”的顺序生成 `-m guest:host` 绑定：

| 沙箱路径 | 宿主路径 |
|---|---|
| `/` | rootfs |
| `$HOME` | `$HOME`（绝对路径保持一致，并同时提供 `/data/data` ↔ `/data/user/0` 别名） |
| `/opt/androc/lib` | `nativeLibraryDir`（shim loader + opencode + 依赖库） |
| `/opt/androc/bin` | 运行时工具目录（如与 `nativeLibraryDir` 不同） |
| `/system` | 同名（只读工具偶尔需要） |
| `/etc/hosts`、`/etc/resolv.conf` | `$HOME/.oc-etc/hosts`、`$HOME/.oc-etc/resolv.conf` |
| `/data/data`、`/data/user`、`/data` | 同名宿主目录（DSH 风格，保证 `realpath`/`lstat` 祖先存在） |
| `/storage/emulated/0`、`/storage`、`/sdcard` | 同名宿主目录 |

挂载点目录会在 rootfs 内预先 `mkdirs`（文件绑定则建父目录），否则 musl `realpath()` 逐段 `lstat`
会因为父级不存在把 `$HOME` 判成 `Location not found`。`/dev`、`/proc`、`/sys` 在 Android 上
由系统提供或按需透传，shim 只翻译路径相关 syscall，其余 syscall 原生执行。

`openat2`、`readlinkat`、xattr（set/get/list/remove 及 l* 变体）、`fchmodat2` 等路径 syscall
也做 guest↔host 双向映射；在 rootfs 内无法解析的绝对路径可按 DSH 方式回落到宿主根路径。AF_UNIX 的 `sun_path` 上限 108 字节：翻译后的宿主路径
过长时通过 `/proc/self/fd/<dirfd>/<basename>` 绑定/连接，避免截断导致 `opencode-pty` 建 socket
后 `fchmodat` 报 ENOENT（终端 HTTP 503）。

`PATH` 包含 `/opt/android-sdk/*`、`/opt/gradle/gradle-9.9.1/bin` 和常规系统路径；
`JAVA_HOME=/usr/lib/jvm/java-21-openjdk`，`ANDROID_HOME=/opt/android-sdk`；
`OPENCODE_SERVER_USERNAME=opencode`，密码随机生成存 prefs。
端口固定：release `4096`，debug/beta `4098`；开发用自动化 API `127.0.0.1:42100`，
debug 调试 API `127.0.0.1:42010`（均见 [`development.md`](development.md)）。

### 启动与自愈

`LocalServerService` → `RuntimeAssets.ensure` → `AndroidAssets.ensure`（apk）→ `LocalRuntime.start`：

1. 清理遗留 git/缓存/半成品 rootfs；
2. 建 `$HOME` 目录与配置；
3. 写 `opencode.jsonc`、`opencode-android/opencode.json`、skills、hosts/resolv；
4. 用 `libsyscall_shim.so -m guest:host ... <rootfs> <interp>` 启动 guest 程序
   `opencode serve --hostname 127.0.0.1 --port <SERVER_PORT>`；没有 proot 回退分支。

## 3. 内置组件与包

组件随 APK flavor 打包，首次启动解压一次，之后直接使用；没有独立的组件市场、下载安装或签名索引。

| 内容 | APK 内位置 | 解压位置 | marker |
|---|---|---|---|
| OpenCode musl rootfs（oc/apk） | `app/src/oc/assets/runtime/rootfs.tar.zst` | `files/runtime-core/rootfs` | `.installed-v2` |
| OC 工具层（rg/fd/jq/gcc/make/cmake/zip/rsync/openssl/git-lfs 等） | `app/src/oc/assets/runtime/oc-tools.tar.zst` | 当前 runtime rootfs（OC 或 Android pack） | `.androc-oc-tools-v1` |
| Android 工具链包（JDK/SDK/Gradle/build-tools + skills） | `app/src/apk/assets/android/pack.tar.zst` | `files/packs/android/builtin/` | `.installed-v1` |
| APK 离线 Gradle 缓存（AGP 9.5.1 等） | `app/src/apk/assets/android/gradle-deps.tar.zst` | `$HOME/.gradle` | `.androc-seed-v1` |
| SDK 补丁层 | `app/src/apk/assets/android/sdk-meta.tar.zst` | Android pack 的 `platforms/android-37.0/package.xml` | 按文件是否存在补 |

- App 本体更新只走 GitHub Releases 的同发行版 APK，不做组件热更新。
- 解压失败会清掉半成品，下次启动重试；已安装版本不受影响。
- `oc` 和 `apk` 的 `rootfs` 解压由 `RuntimeAssets` / `AndroidAssets` 的 `LOCK` 串行化，防止并发解压。
- Android 包的 skills 随包解压后在启动时复制到 `$HOME/.config/opencode/skills` 和
  `$HOME/.config/opencode-android/skills`。

### 包格式与新增内置包

- **大包单文件**：rootfs/工具链打成一个 `tar.zst`（兼容 `tar.xz`），保留 Unix 权限/symlink/可执行位；
  不要在 assets 里散放成千上万小文件。
- **已压缩不再二次压缩**：`.tar.zst` / `.zst` / `.tar.xz` / `.xz` 在 `app/build.gradle` 的
  `androidResources.noCompress` 中声明。
- **小文件直接 assets**：小型配置、文本、脚本、`*.so`（放 `jniLibs/`）不额外压缩。
- **顶层结构固定**：runtime 顶层 `rootfs/...`；android 顶层 `skills/` + `rootfs/...`；解压必须做
  canonical path 检查，拒绝绝对路径/`..`/设备文件。
- **版本固定**：`opencode.version`、`toolpacks.version` + `toolpacks.sha256`（CI/release 引用的统一预构建资产 release，含 opencode 本体、runtime rootfs、android pack、oc-tools、gradle-deps、sdk-meta，以及用于一致性校验的 `opencode.version` 资产）、
  `packs/android/manifest.json`、`packs/runtime/manifest.json`；仓库不提交大产物。
- 本地构建用 `scripts/build-*-pack.py`（ARM64 Alpine chroot）；CI 用 `packs.yml` 自动构建、发布并回写
  `toolpacks.version/sha256`，其他机器只执行 `fetch-toolpacks.py` 下载校验；命令见 [`development.md`](development.md)。

新增内置包至少补齐：版本固定文件、`fetch-*.py`、assets 放置约定、`*Assets.kt` 的
`ensure()/rootfs()/hasBundled()/marker/LOCK/安全解压`、`noCompress`、文档与 RELEASE_NOTES。

### 工具链布局与已知限制

| 项 | 路径 |
|---|---|
| JDK 21 | `/usr/lib/jvm/java-21-openjdk` |
| SDK | `/opt/android-sdk`（platform 36 / 37.0、build-tools 36.0.0） |
| Gradle | `/opt/gradle/gradle-9.9.1` |
| 环境脚本 | `/opt/androc/env.sh` |
| JVM shim | `/usr/local/lib/fixexec.so`（`LD_PRELOAD`，JVM `mprotect` 重映射） |

`aapt2`、`aidl`、`adb`、`zipalign` 用静态 aarch64 构建直接执行。实测（真机 OPPO PKB110，
Android 17）：本机 opencode 启动、对话、Python、终端、手机内 `assembleDebug` 均正常。
OpenCode runtime 压缩约 128 MB、解压约 410 MB；Android 包压缩约 300 MB、解压约 607 MB。

已知限制：

- 4 KB 页设备已验证；16 KB 页设备需要重新确认内置 ELF 对齐（CI 保留 `check-16kb.py` 静检）。
- 当前 syscall-shim 沙箱实测（调试 API `/shell`）：Python/C/C++/CMake/Ninja/Make/Git/ssh/Node/npm/git-lfs/rg/fd/jq/yq/zip/tar/xz/zstd/rsync/openssl/curl/wget/adb/aapt2/apksigner 正常；`java`/`javac`/`jar`/`gradle` 需要 `LD_PRELOAD=/usr/local/lib/fixexec.so`，Android 构建使用 `JAVA_TOOL_OPTIONS=-Djdk.lang.Process.launchMechanism=FORK` 避开 seccomp 下 JDK spawn helper 崩溃（`android-build/scripts/build.sh` 自动设置），Gradle 构建可用；shim 在 aarch64 上也把 `accept(202)` 转成 `accept4(242)`，避免 musl accept/accept4(flags=0) 在 App seccomp 下返回 EPERM。`/etc/passwd` 的 guest uid 条目由 `ensureGuestUser` 维护。
- Node/JS 脚本不要作为工具链必需依赖（改用 Python）；遇到上述已知限制不要反复重试或改系统文件。
- root-only 系统调用（mount/chroot/unshare/ptrace 宿主进程等）、Android App seccomp 屏蔽的
  `io_uring`/`fanotify` 返回 EPERM；内核 6.6 没有 `xattrat` 系列（ENOSYS）。这些是系统边界，
  不是路径翻译缺漏。
- Android 包首次安装耗时取决于网络与存储写入速度。
- `/etc/resolv.conf` 优先当前网络 DNS，再追加 `223.5.5.5` / `119.29.29.29` 兜底
  （`options timeout:1 attempts:1`），不写死 `1.1.1.1` / `8.8.8.8`。
- 每次启动幂等写入手机场景全局提示词到 `~/.config/opencode-android/AGENTS.md` 和
  `~/.config/opencode/AGENTS.md`（`<!-- androc-mobile:start/end -->` 标记块，保留用户内容）。
- 沙箱内 HTTP(S) 走 `LocalNetworkProxy`（`LocalRuntime.buildEnv` 注入 `HTTP(S)_PROXY`），
  域名由 App 进程用 Android netd 解析；`/etc/hosts` 只固定 `opencode.ai` 和 `models.opencode.ai`。

## 4. 存储边界

结论：**运行时、JDK/SDK/Gradle、内置包必须留在应用私有目录；外部目录只做“入口/出口”，不做运行时。**

| 方案 | 典型路径 | 权限 | 能直接 exec | 卸载保留 | 适合 |
|---|---|---|---|---|---|
| 内部私有 | `/data/data/<pkg>/files` | 无 | 仅 `nativeLibraryDir`；其余经 shim | 否 | `$HOME`、runtime、packs |
| 外部私有 | `/sdcard/Android/data/<pkg>/files` | 无 | 否 | 否 | 大文件缓存、日志中转 |
| SAF 目录树 | 用户选目录 | 用户授权 + persistable | 否 | 是 | 项目导入/导出 |
| MediaStore | `Downloads/`、`Documents/` | 按集合 | 否 | 是 | 导出 APK/图片/日志 |
| OBB | `/sdcard/Android/obb/<pkg>` | 无 | 否 | 否 | 大只读资源 |
| 全盘访问 | `/sdcard` | `MANAGE_EXTERNAL_STORAGE` | 否 | 是 | 不作为默认 |

- 共享存储通常 `noexec`，SELinux 也不允许从 `/sdcard` 执行 ELF；还缺完整 POSIX 权限、symlink 语义。
- 当前 manifest 未申请 `MANAGE_EXTERNAL_STORAGE`；workspace 默认在私有 `$HOME/workspace`。
- 任何外部文件先复制到私有目录，再交给 shim/构建；导出用 SAF/MediaStore。
- 文件页支持手机文件上传（SAF 选择后写入当前本地/远端目录）和下载；工具栏保持单行图标。

## 5. 组件状态与管理入口

| 能力 | 就绪判定 | 版本 | 入口 |
|---|---|---|---|
| UI / syscall-shim | 随 APK | `versionName` | App 本体 |
| OpenCode（oc/apk） | `RuntimeAssets.rootfs(ctx) != null` 或可解压 | `BuildConfig.OPENCODE_VERSION` | 登录页“本机”启动并登录 |
| Android 工具链（apk） | `AndroidAssets.rootfs(ctx) != null`，含 skills | `builtin`（`PACK_VERSION`） | 设置页只显示服务端扩展/技能列表；工具链通过文件/终端使用 |

代码位置：

| 责任 | 文件 |
|---|---|
| rootfs 定位 | `app/src/main/java/com/a2heng/androc/MuslRootfs.kt` |
| shim loader bind/argv | `app/src/main/java/com/a2heng/androc/SyscallShimRuntime.kt` |
| 原生 shim 源码 | `third_party/linux-syscall-shim/syscall_shim.c`、`scripts/build-syscall-shim.sh` |
| runtime 解压 / oc-tools | `app/src/main/java/com/a2heng/androc/RuntimeAssets.kt` |
| Android pack / sdk-meta / skills | `app/src/main/java/com/a2heng/androc/AndroidAssets.kt` |
| 本机启动、环境、终端、密码 | `app/src/main/java/com/a2heng/androc/LocalRuntime.kt`、`LocalServerService.kt` |
| Gradle 离线缓存 | `app/src/main/java/com/a2heng/androc/GradleSeed.kt` |
| 原生 musl 启动器（兼容路径） | `app/src/main/java/com/a2heng/androc/NativeRuntime.kt` |
