# 产品分层与内置组件

本文说明 Androc 的产品分层、三个发行版、安装更新流程和内置组件包格式。
运行时与路径见 [`paths.md`](paths.md)，插件条目见 [`plugins.md`](plugins.md)，
musl rootfs 的组成与实测见 [`android-musl.md`](android-musl.md)。

---

## 1. 分层

```text
┌────────────────────────────────────────────┐
│ :ui        Compose：连接/设置、会话、聊天、文件、终端 │
├────────────────────────────────────────────┤
│ :app       宿主：启动链路、proot、内置组件安装、自更新     │
├────────────────────────────────────────────┤
│ proot + Alpine musl rootfs                 │
│   ├─ kernel-opencode：opencode + 基础用户态  │
│   └─ android：JDK/SDK/Gradle/aapt2 + skills │
└────────────────────────────────────────────┘
```

- `:ui` 只依赖 `:contracts`，不启动进程；本机 server、终端、文件根都由宿主注入。
- `:app` 是唯一应用，负责 proot、端口、密码、组件安装和前台服务。
- 组件在打包时直接并入 APK flavor，没有独立的安装/下载模块。
- rootfs 只有一套用户态：Alpine musl；Android 工具链装在自己的 Alpine rootfs 里，
  通过 `/opt/androc/env.sh` 暴露 `JAVA_HOME`、`ANDROID_HOME` 和 `PATH`。

---

## 2. 三个发行版

| 发行版 | 内容 | 体积 | 适用 |
|---|---|---:|---|
| **ui** | UI | 约 8 MB | 远程客户端：连接电脑或远程 opencode，不带内置组件 |
| **oc** | UI + OC + Runtime（`rootfs.tar.zst` + `oc-tools.tar.zst`） | 约 350 MB | 本机开箱即用，不依赖网络装内核 |
| **apk** | UI + OC + Runtime + Android 编译环境（JDK 21、SDK 37、Gradle 9.9.1、静态 aarch64 build-tools、android skills） | 约 1 GB | 手机内直接编译 Android 项目 |

同源规则：

- 同一个 `applicationId`、同一套 `versionCode` / `versionName`；
- 只有打包资源和 flavor 不同，行为代码不复制；
- 自更新按当前发行版取包：ui 只下 ui APK，oc 只下 oc APK，apk 只下 apk APK；
- 内置 rootfs 解压一次后，后续直接使用。

---

## 3. 能力与安装位置

| 能力 | 来源 | 安装位置 |
|---|---|---|
| UI、proot 引擎、启动链路 | 随 APK（`nativeLibraryDir`） | APK 本体 |
| OpenCode server | `assets/runtime/rootfs.tar.zst` | `files/runtime-core/rootfs` |
| Android 构建链 | `android` 包 | `files/packs/android/<ver>/` |
| skills | 对应包的 `skills/` | 安装后复制到 `$HOME/.config/opencode/skills` 与 `$HOME/.config/opencode-android/skills` |

rootfs 优先级固定为：

```text
files/runtime/<ver>/rootfs
→ files/packs/android/<ver>/rootfs
→ files/runtime-core/rootfs
```

`<ver>` 取目录名字典序最大的一版；`MuslRootfs.dir` 是唯一实现。

---

## 4. 安装与首次启动

组件随 APK 打包，首次启动解压一次，之后直接使用：

| 内容 | 解压位置 | 标记 |
|---|---|---|
| `assets/runtime/rootfs.tar.zst` | `files/runtime-core/rootfs` | `.installed-v2` |
| `assets/runtime/oc-tools.tar.zst` | 当前 runtime rootfs（OC 或 APK 的 Android pack） | `.androc-oc-tools-v1` |
| `assets/android/pack.tar.zst` | `files/packs/android/builtin/rootfs` | `.installed-v1` |
| `assets/android/gradle-deps.tar.zst` | `$HOME/.gradle` | `.androc-seed-v1` |
| `assets/android/sdk-meta.tar.zst` | Android pack 的 `platforms/android-37.0` | 按文件是否存在补 |

- App 本体更新只走 GitHub Releases 的同发行版 APK，不做组件热更新。
- 解压失败会清掉半成品，下次启动重试；已安装版本不受影响。

## 5. 内置组件包格式

细节见 [`packs.md`](packs.md)。当前只有四类打包产物：

```text
app/src/oc/assets/runtime/
├─ rootfs.tar.zst          # Alpine musl + opencode 运行环境
└─ oc-tools.tar.zst        # rg/fd/jq/gcc/make/cmake/zip/rsync/openssl/git-lfs 等

app/src/apk/assets/android/
├─ pack.tar.zst            # JDK 21 + SDK 37 + Gradle 9.9.1 + android skills
├─ gradle-deps.tar.zst     # 首次离线构建用的 Gradle 依赖缓存
└─ sdk-meta.tar.zst        # platforms/android-37.0/package.xml 补丁
```

oc/apk 的 rootfs 优先级、解压和 marker 由 `MuslRootfs.dir` / `RuntimeAssets` /
`AndroidAssets` 统一实现。

## 6. 卸载与占用

- 卸载 App 即删除 `files/runtime-core`、`files/packs`、`$HOME/.gradle` 等派生目录；
  会话和项目在 `files/home/workspace`，不要误删。
- 旧的 runtime / pack 目录可以按版本号手动清理；下次启动会重新解压。
- `$HOME/.gradle` 的离线缓存可随时删除，只影响首次离线构建。

## 7. 版本

| 对象 | 例子 | 规则 |
|---|---|---|
| App | `0.8.4` | 一个 `versionCode`，ui/oc/apk 共用 |
| opencode | `2.4.5` | 上游稳定版，写在 `opencode.version` |
| 运行时 rootfs | `2-1` | `fetch-runtime.py` 固定的包版本 |
| Android 工具链 | `3-0` | `fetch-android-pack.py` 固定的包版本 |

构建与发布命令见 [`commands.md`](commands.md)，发布说明只保留当前版本。
