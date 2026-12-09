# 构建、调试与发布命令

所有命令在仓库根目录执行。路径细节见 [`paths.md`](paths.md)。

## 1. 前置

| 项 | 要求 |
|---|---|
| JDK | 17（Gradle 自身）；`JAVA_HOME` 指向它 |
| Android SDK | 平台 34 / 36 / 37.0，build-tools 34.0.0 / 36.0.0 |
| 设备 | arm64-v8a，Android 8.0+（minSdk 26） |
| 网络 | 首次拉取 opencode/rootfs/Android 包需要访问 GitHub |

## 2. 脚本（`scripts/`）

| 命令 | 作用 | 产物 |
|---|---|---|
| `python scripts/fetch-opencode.py` | 按 `opencode.version` 下载官方 linux-arm64-musl 二进制 | `app/src/oc/jniLibs/arm64-v8a/libopencode2_bin.so` |
| `python scripts/fetch-opencode.py --latest` | 取上游最新稳定版并改写 `opencode.version` | 同上 |
| `python scripts/fetch-runtime.py` | 从 androc release 下载 oc 内置 musl rootfs（校验 `runtime-pack.sha256`） | `app/src/oc/assets/runtime/rootfs.tar.zst` |
| `python scripts/fetch-android-pack.py` | 从 androc release 下载 apk 内置 Android 工具链包（校验 `android-pack.sha256`） | `app/src/apk/assets/android/pack.tar.zst` |
| `sudo python3 scripts/build-runtime-pack.py --stage all --install --validate` | 本地构建 ARM64 runtime rootfs | 同上产物 + `runtime-pack.version/sha256` |
| `sudo python3 scripts/build-android-pack.py --stage all --install --validate` | 本地构建 ARM64 Android 工具链包 | 同上产物 + `android-pack.version/sha256` |
| `scripts/publish-packs.sh` | 把本地包发布到 androc release，供 CI 下载 | GitHub release assets |
| `python scripts/check-opencode-latest.py --strict` | 检查 `opencode.version` 是否最新 | 退出码 1 表示落后 |
| `python scripts/check-16kb.py <apk…>` | 检查 APK 内 64 位 ELF 16 KB 页对齐 | 退出码 1 表示不合格 |

`fetch` 脚本幂等：产物已存在且可用时复用缓存。

## 3. 构建

```sh
python scripts/fetch-opencode.py
python scripts/fetch-runtime.py

./gradlew :app:assembleUiDebug
./gradlew :app:assembleOcDebug
./gradlew :app:assembleApkDebug
```

| 任务 | APK |
|---|---|
| `assembleUiDebug` | `app/build/outputs/apk/ui/debug/app-ui-debug.apk` |
| `assembleOcDebug` | `app/build/outputs/apk/oc/debug/app-oc-debug.apk` |
| `assembleApkDebug` | `app/build/outputs/apk/apk/debug/app-apk-debug.apk` |

Gradle 属性：

| 属性 | 默认 | 说明 |
|---|---|---|
| `-PandrocVersionName` | `0.7.0-androc` | 版本名 |
| `-PandrocVersionCode` | `10` | 版本号 |
| `-PandrocUiSuffix` | `.ui` | ui flavor applicationId 后缀 |
| `-PandrocApkSuffix` | `.apk` | apk flavor applicationId 后缀 |
| `-PandrocRequireSigning=1` | 关闭 | 没有签名材料时失败 |

## 4. 真机安装与日志

```sh
adb install -r app/build/outputs/apk/ui/debug/app-ui-debug.apk
adb install -r app/build/outputs/apk/oc/debug/app-oc-debug.apk
adb install -r app/build/outputs/apk/apk/debug/app-apk-debug.apk

adb logcat -s OpenCodeLocal OpenCodeMusl OpenCodeAndroidAssets OpenCodeRuntimeAssets ThinRuntime
```

| 日志标签 | 来源 |
|---|---|
| `OpenCodeLocal` | proot 启动、挂载、配置写入 |
| `OpenCodeMusl` | rootfs 选择、调试通道 |
| `OpenCodeRuntimeAssets` | oc/apk 内置 runtime 解压 |
| `OpenCodeAndroidAssets` | apk 内置 Android 包解压 |
| `NativeRuntime` | 原生运行时启动器 |

## 5.1 手动构建全量端侧资产（arm64）

GitHub Actions → `Tool Packs (arm64, manual)` → Run workflow。留空 tag 会生成
`toolpacks-<日期>-<run>`；产物包含：

- `runtime-rootfs.tar.zst`（OC runtime base）
- `android-pack.tar.zst`（APK 的 Android 工具链 base）
- `oc-tools.tar.zst`（rg/fd/jq/gcc/cmake/rsync/openssl/git-lfs…）
- `gradle-deps.tar.zst`（首次离线构建缓存）
- `sdk-meta.tar.zst`（platform package.xml 补丁）
- `opencode-arm64-musl` + `opencode.version`

验证直接看构建日志里的 `Log asset metadata`（大小、tar 条目数、工具数量），
不要下载产物。命令行触发：

```sh
gh workflow run packs.yml -f tag= -f publish=true
```

## 5. 调试 API（仅 debug）

绑定 `127.0.0.1:42100`，请求头 `X-Androc-Token: androc-local-dev`。

```sh
adb forward tcp:42100 tcp:42100
H='X-Androc-Token: androc-local-dev'
B=http://127.0.0.1:42100
curl -s -H "$H" "$B/ping"
curl -s -H "$H" "$B/state"
curl -s -H "$H" "$B/local"
```

| 方法 | 路径 | 作用 |
|---|---|---|
| GET | `/ping` | 存活 |
| GET | `/state` | UI 状态、连接、本机组件 |
| GET | `/local` | 已装版本、是否运行、URL |
| GET | `/logs` | `native-runtime.log` 尾部 |
| POST | `/connect?url=&password=` | 连接并保存一个服务器 |
| POST | `/start-local` | 启动本机组件并自动连接 |
| GET | `/proxy?path=/api/info` | 带认证转发到本机 server |
| GET | `/musl?cmd=` | 在 musl rootfs 里跑一次性命令 |
| GET | `/plugins` | 组件状态 |

## 6. 发布

```sh
python scripts/check-opencode-latest.py --strict
python scripts/fetch-opencode.py
# 本地开发：用 build-*-pack.py 构建；CI：用 fetch-*.py 从 release 下载
sudo python3 scripts/build-runtime-pack.py --stage all --install --validate
sudo python3 scripts/build-android-pack.py --stage all --install --validate
./gradlew :app:assembleUiRelease :app:assembleOcRelease :app:assembleApkRelease
```

发布前至少确认：三个 APK 都能装；oc/apk 能离线起本机 server；apk 能在设备内完成一次 Android 构建。

### CI 自动更新 opencode

`.github/workflows/bump-opencode.yml` 每天检查上游稳定版，只改 `opencode.version`
并通过 PR 提交。它依赖仓库设置：

- Settings → Actions → General → Workflow permissions；
- 勾选 **Allow GitHub Actions to create and approve pull requests**。

没开这一项时，分支能推上去，但 `gh pr create` 会报
`GitHub Actions is not permitted to create or approve pull requests`。也可以手动触发：
`gh workflow run bump-opencode.yml`。合并 PR 后本地 `git pull --rebase`，再跑
`python scripts/fetch-opencode.py` 取对应二进制。

`opencode.version` 由 `.github/workflows/bump-opencode.yml` 每天检查上游并开 PR。
该工作流要求仓库开启 **Settings → Actions → General → Workflow permissions →
Allow GitHub Actions to create and approve pull requests**，否则
`gh pr create` 会报 `GitHub Actions is not permitted to create or approve pull requests`。

## 7. 报错对照

| 现象 | 原因 | 处理 |
|---|---|---|
| `faltan binarios del runtime proot` | `nativeLibraryDir` 缺 proot/loader/musl 库 | 重装 APK；确认 ABI 是 `arm64-v8a` |
| `Android 插件（musl rootfs）未安装` | 没有可用 rootfs | oc/apk 确认内置 runtime 已解压；ui 无本机运行时 |
| `OpenCode 组件未安装` | 当前是 ui | ui 只做远程客户端，本机能力用 oc/apk |
| `java: cannot execute` / JVM 崩溃 | 没加载 fixexec shim | 先 `. /opt/androc/env.sh` |

## 本机调试 API（开发期）

仅 **debug 构建** 才有：App 进程内有一个只监听 `127.0.0.1:42010` 的只读调试服务，不需要看截图。release 不启动、R8 会移除：

```sh
adb -s 192.168.0.101:43203 forward tcp:42010 tcp:42010
curl http://127.0.0.1:42010/state
curl -G http://127.0.0.1:42010/git \
  --data-urlencode dir=/data/data/com.a2heng.androc/files/home/workspace \
  --data-urlencode 'args=log --oneline -5'
curl -G http://127.0.0.1:42010/shell --data-urlencode 'cmd=git status --short'
```

- `/state`：连接地址、当前会话、Git 页状态/诊断、后台 shell、最近 40 条消息和 parts（不含密码）。
- `/git?dir=&args=`：在 proot 里执行 `git -c safe.directory='*' <args>`，返回 stdout+stderr 和 `__RC__`。
- `/shell?cmd=`：在 proot 里执行任意命令。
- `/health`：存活检查。
- 便捷脚本：`scripts/oc-debug.sh [serial] state|git <dir> <args...>|shell <cmd...>`。
- 真机调试台：`scripts/phone-lab.sh doctor|inventory [oc|apk]|shell <oc|apk> '<cmd>'|logs|push|pull|install`。
- 仅 loopback，不监听局域网；不暴露服务端密码。
- **release 必须没有它**：发版前确认 `usage.txt` 里 `DebugApi` 被移除，并实测 `42010` 连不上；开发结束后按 `AGENTS.md` 第 13 条删除。

## 本地虚拟机测试（x86_64 模拟器）

```sh
scripts/vm-test.sh                    # ui 版：构建、安装、启动
scripts/vm-test.sh ui --shot /tmp/opencode/shot.png
scripts/vm-test.sh oc                 # oc 版（内置运行时见下方限制）
```

- 默认 AVD `pv34`（x86_64 / Android 14），可用 `AVD=` / `SERIAL=` 覆盖。
- 构建自动带 `-PandrocAbis=arm64-v8a,x86_64`，否则 arm64-only 的 APK 装不进 x86_64 模拟器。
- **限制**：`oc` 版的内置运行时是 arm64 二进制（proot + opencode），x86_64 模拟器执行不了，点「启动并连接」只会提示 `Failed to connect to /127.0.0.1:4098`；arm64 AVD 也不能在 x86_64 宿主上启动。
- 要在虚拟机上查看完整界面：用 `ui` 版，在宿主机跑
  `opencode serve --hostname 0.0.0.0 --port 4096`，App 里填 `10.0.2.2:4096`（模拟器访问宿主机的固定地址）。
