# 构建、调试、验收与发布

所有命令在仓库根目录执行。路径与运行时细节见 [`runtime.md`](runtime.md)，设计约束见
[`design.md`](design.md)。

## 1. 前置与工具链

| 项 | 要求 |
|---|---|
| JDK | 17+（Gradle 自身）；Android 工具链使用包内 JDK 21 |
| Android SDK | 电脑端默认 `~/Android/Sdk`；手机 apk 环境为 `/opt/android-sdk`（平台 37.0/37.1/37.2，build-tools 36.0.0） |
| 设备 | arm64-v8a，Android 8.0+（minSdk 26）；测试机 OPPO PKB110，Android 17，4 KB 页 |
| 网络 | 首次拉取 opencode / rootfs / Android 包需要访问 GitHub；国内镜像见根 `settings.gradle` 与全局配置 |

Gradle 属性：

| 属性 | 默认 | 说明 |
|---|---|---|
| `-PandrocVersionName` | `app/build.gradle` 中的默认值（当前 `1.0.0-androc`） | 版本名；发版由 tag 推导 |
| `-PandrocVersionCode` | `app/build.gradle` 中的默认值（当前 `10000`） | 版本号；本地默认步进 0.0.1 |
| `-PandrocUiSuffix` | `.ui` | ui flavor applicationId 后缀 |
| `-PandrocApkSuffix` | `.apk` | apk flavor applicationId 后缀 |
| `-PandrocRequireSigning=1` | 关闭 | 没有签名材料时失败 |

## 2. 脚本（`scripts/`）

| 命令 | 作用 | 产物 / 说明 |
|---|---|---|
| `python3 scripts/fetch-toolpacks.py` | 从固定 `toolpacks-<version>` release 下载并校验全部预构建资产（opencode 本体、runtime rootfs、android pack、oc-tools、gradle-deps、sdk-meta）；`--only/--flavor/--verify-only` 可选 | `app/src/oc/...`、`app/src/apk/...` 对应位置 |
| `python3 scripts/fetch-opencode.py` | 单独下载官方 opencode 二进制（`--latest` 更新 `opencode.version`；更新后需重建 toolpacks） | `app/src/oc/jniLibs/arm64-v8a/libopencode2_bin.so` |
| `python3 scripts/fetch-runtime.py` | 兼容旧分开下载：从 `runtime-<ver>` release 下 rootfs（校验 `runtime-pack.sha256`） | `app/src/oc/assets/runtime/rootfs.tar.zst` |
| `python3 scripts/fetch-android-pack.py` | 兼容旧分开下载：从 `android-<ver>` release 下 pack（校验 `android-pack.sha256`） | `app/src/apk/assets/android/pack.tar.zst` |
| `sudo python3 scripts/build-runtime-pack.py --stage all --install --validate` | 本地 ARM64 chroot 构建 runtime rootfs | 同上产物 + `runtime-pack.version/sha256` |
| `sudo python3 scripts/build-android-pack.py --stage all --install --validate` | 本地 ARM64 chroot 构建 Android 工具链包 | 同上产物 + `android-pack.version/sha256` |
| `scripts/build-all-packs.sh` | 两个包一起构建 + 安装 + 验证 | 需要 root（chroot） |
| `scripts/publish-packs.sh` | 把本地包发布到 androc release，供 CI 下载 | GitHub release assets |
| `python3 scripts/check-opencode-latest.py --strict` | 检查 `opencode.version` 是否最新 | 退出码 1 表示落后 |
| `python3 scripts/check-16kb.py <apk…>` / `scripts/check-elf-align.py` | 检查 64 位 ELF 16 KB 页对齐 | 退出码 1 表示不合格 |
| `scripts/build-ui.sh` | 只构建 UI 本地调试发行包 `localRelease`（release 压缩 + debug 身份） | `app/build/outputs/apk/ui/localRelease/app-ui-localRelease.apk` |
| `scripts/deploy-debug.sh [serial] [--launch]` | 构建并安装 UI localRelease APK | 默认第一台在线 adb 设备 |
| `scripts/phone-lab.sh doctor\|inventory\|shell\|view\|shot\|sessions\|logs\|push\|pull\|install` | 真机调试台，走 debug `127.0.0.1:42010`，自动 adb forward + 超时 | 开发排查 |
| `scripts/wifi-adb.sh` | 自动发现并验证无线 ADB（loopback 优先、缓存/mDNS/端口扫描、清理脏 server），输出在线 serial | 开发排查 |
| `scripts/oc-debug.sh [serial] state\|git <dir> <args...>\|shell <cmd...>` | 本机调试 API 便捷脚本 | 需要 debug 构建 |
| `scripts/gen-app-icons.py` | 从 `docs/icons/*.svg` 生成 PNG（需 `RESVG`） | 启动图标 |
| `scripts/render-miuix-icons.py` | 解码 Miuix Symbol 矢量数据并生成内联 SVG 的 H5 图标页（默认 `~/.cache/miuix-icons.html`；`--icons`/`--filter`/`--list`） | Miuix 图标预览 |
| `scripts/vm-test.sh` / `scripts/vm-ui-test.sh` | x86_64 模拟器测试（见 §6） | 默认 AVD `pv34` |

`fetch` 脚本幂等，下载统一走 `scripts/fetch_common.py`：先写 `.part`，支持 HTTP Range 断点续传、自动重试（默认 30 次，`ANDROC_FETCH_RETRIES` 可调）、代理连续失败后尝试直连，并在校验 sha256/sha1 后才原子替换目标文件；`ANDROID_PACK_URL` / `RUNTIME_ROOTFS_URL` 可覆盖 release URL（镜像/调试）。
其他脚本：`make-webview-shims.js` / `test-webview-shims.js`（WebView 兼容垫片）、`scripts/fixtures/`（测试夹具）；
包构建输入与版本钉在 `packs/android/manifest.json`、`packs/runtime/manifest.json`。

## 3. 构建与安装

本地开发默认只构建 **UI 的 `localRelease`**：沿用 release 的 R8 压缩/资源裁剪（体积和 release
相当，约 10 MB），但保留 debug 身份（debug 签名、`.debug` 后缀、图标内部代码文字红色、应用名 `Androc debug`），
app id 为 `com.a2heng.androc.ui.debug`，与正式 release 共存：

```sh
./scripts/build-ui.sh
# 或构建并安装到手机
./scripts/deploy-debug.sh

# 等价于
./gradlew :app:assembleUiLocalRelease
```

在手机内置 Android 工具链环境里，JVM 需要 fixexec 垫片（`LD_PRELOAD=/usr/local/lib/fixexec.so`）；
`build-ui.sh` 在存在该环境时会自动设置并使用包内 Gradle。构建带 Android 环境的完整调试包：

```sh
bash ~/.config/opencode-android/skills/android-build/scripts/build.sh "$PWD" localRelease :app:assembleApkLocalRelease
```

| 任务 | APK |
|---|---|
| `assembleUiLocalRelease` | `app/build/outputs/apk/ui/localRelease/app-ui-localRelease.apk` |
| `assembleUiDebug` | `app/build/outputs/apk/ui/debug/app-ui-debug.apk`（需要 DebugApi/未压缩调试时） |
| `assembleOcDebug` / `assembleApkDebug` | 仅任务需要 oc/apk 调试包时构建 |

需要运行时资产的 flavor / 正式发布包：

```sh
python3 scripts/fetch-toolpacks.py

./gradlew :app:assembleUiRelease :app:assembleOcRelease :app:assembleApkRelease
```

正式发布构建产物名 `androc-<ver>-ui.apk` / `-oc.apk` / `-apk.apk`；`assemble*Release` 保持
正式签名与正式 app id，不受本地 `localRelease` 影响。

真机安装与日志：

```sh
adb install -r app/build/outputs/apk/ui/debug/app-ui-debug.apk
adb shell am start -n com.a2heng.androc.ui.debug/com.a2heng.androc.MobileFrontendActivity

adb logcat -s OpenCodeLocal OpenCodeMusl OpenCodeAndroidAssets OpenCodeRuntimeAssets ThinRuntime NativeRuntime
```

无线 ADB 每次开关端口会变，配对端口和连接端口不同。配对后用设备的局域网 IP 连接：

```sh
adb pair <设备IP>:<配对端口> <6位配对码>
adb connect <设备IP>:<连接端口>
adb devices -l
```

若 adb server 在部分设备上因 mDNS 初始化崩溃（或报 `fdsan`），固定 `ADB_MDNS=0`。
无线调试端口每次重开都会变，用固化脚本发现，不要手猜：

```sh
SERIAL=$(scripts/wifi-adb.sh)        # 已连接快路径 → 缓存/mDNS → 端口扫描
SERIAL=$(scripts/wifi-adb.sh --no-scan)
adb -s "$SERIAL" shell getprop ro.product.model
```

脚本清除代理、固定 `ADB_MDNS=0`，优先连接 `127.0.0.1:<port>`（回环不经过 Wi-Fi，
避免休眠掉线），并对每个候选执行真实 `adb shell` 健康检查后才会缓存；没有可用设备时
会重建 adb server，连上后自动延长息屏/常亮设置。成功 serial 写入
`~/.cache/androc-wifi-adb`。
部分厂商 ROM 会拦截 `adb install`，需要在开发者选项允许通过 USB 安装应用，或改用设备端安装器确认。

## 4. 全量端侧资产（arm64 手动 workflow）

GitHub Actions → `Tool Packs (arm64, manual)`（`ubuntu-24.04-arm` 原生 arm64 runner）→ Run workflow。
留空 tag 使用 `toolpacks-$(cat toolpacks.version)`；最近一次 arm64 全量实测 **7 分 08 秒**
（runtime 1m08s、android pack 2m38s、oc-tools 10s、gradle seed 1m20s、opencode 3s、发布约 50s）。
产物包含：

- `runtime-rootfs.tar.zst`（OC runtime base）
- `android-pack.tar.zst`（APK 的 Android 工具链 base）
- `oc-tools.tar.zst`（rg/fd/jq/gcc/cmake/rsync/openssl/git-lfs 等）
- `gradle-deps.tar.zst`（首次离线构建缓存）
- `sdk-meta.tar.zst`（platform package.xml 补丁）
- `opencode-arm64-musl` + `opencode.version`

验证直接看 workflow 的 `Log asset metadata`（包大小、条目数、工具清单、SHA256SUMS），不要下载大包再验。
命令行触发：`gh workflow run packs.yml -f tag= -f publish=true`。工具/环境变化用它重新出包并更新
`toolpacks.version` / `toolpacks.sha256`；**release/CI 只执行 `scripts/fetch-toolpacks.py` 引用固定 release，
不再在编译时构建 oc-tools / gradle-deps / sdk-meta**。

## 5. 调试接口（仅 debug 构建）

### 5.1 本机调试 API `127.0.0.1:42010`（仅 debug source set）

只存在于 **debug variant**：`app/src/debug/java/com/a2heng/androc/DebugApi.kt`、
`app/src/debug/java/com/a2heng/androc/AutomationServer.kt` 和
`ui/src/debug/java/com/a2heng/androc/ui/data/DebugState.kt` 只在 debug 构建编译；
main 里通过 `if (BuildConfig.DEBUG)` 反射启动，**release/localRelease 连类都没有**，
不存在 42010/42100 监听。localRelease 虽然带 debug 签名和 `.debug` 后缀，但它是 release
变体（R8 压缩），没有调试接口；需要调试接口时构建 `assembleApkDebug` / `assembleOcDebug`。

它让整个应用对调试 API 透明，不需要看手机屏幕（不要再用 adb 截屏）：

```sh
adb forward tcp:42010 tcp:42010
curl http://127.0.0.1:42010/health
curl http://127.0.0.1:42010/state                 # 完整当前状态/消息/parts/文件/Git（不截断、不含密码）
curl http://127.0.0.1:42010/sessions              # 后端全量会话（含归档）
curl http://127.0.0.1:42010/sessions/<id>/messages # 某个会话完整对话（全部分页、全部字段）
curl http://127.0.0.1:42010/conversations         # 所有会话 + 完整消息
curl http://127.0.0.1:42010/view                  # 当前 Activity 的 View 树 + 无障碍语义
curl -o /tmp/androc.png http://127.0.0.1:42010/screenshot   # 应用自身 View 的 PNG（不抓系统屏幕）
curl http://127.0.0.1:42010/api/config              # 任意后端接口原样转发（直接拼 /api/...）
curl -G http://127.0.0.1:42010/git --data-urlencode dir=/path --data-urlencode 'args=log --oneline -5'
curl -G http://127.0.0.1:42010/shell --data-urlencode 'cmd=git status --short'
```

| 方法 | 路径 | 作用 |
|---|---|---|
| GET | `/health` | 存活检查 |
| GET | `/state?pretty=0` | 完整 UI 状态：连接地址、当前会话、全部已加载会话、完整消息/parts（不截断）、Git、文件、下载、shell、目标（不含密码） |
| GET | `/sessions` | 直接向后端拉全量会话（默认+归档，按 id 去重） |
| GET | `/sessions/<id>/messages` | 直接向后端拉该会话全部消息分页（完整字段、按时间正序） |
| GET | `/conversations` | 所有会话及其完整消息 |
| GET | `/view` | 当前 Activity 的 Android View 树（文本、id、bounds、可见性）+ 无障碍根节点 |
| GET | `/screenshot` | 绘制当前 Activity 的 decorView 返回 PNG（应用自身 View，不依赖用户屏幕状态） |
| GET/POST/… | `/api/...` | 带当前连接凭据原样转发到 opencode 后端（任意接口） |
| GET | `/git?dir=&args=` | 在 shim 沙箱里执行 `git -c safe.directory='*' <args>`，返回 stdout+stderr 和 `__RC__` |
| GET | `/shell?cmd=&timeout=` | 在 shim 沙箱里执行任意命令（超时 1s..15min，默认 30s） |

**release/localRelease 必须没有它**：发版前确认 `app/build/outputs/mapping/*Release*/usage.txt`
没有 `com.a2heng.androc.DebugApi`/`DebugState`，release/localRelease APK 里搜不到
`DebugApi`/`debug-api`/`42010`，且 `curl 127.0.0.1:42010/health` 连不上。调试源码保持在
debug source set，不要移回 main；不要为了调试把用户内容接口带进 release。

### 5.2 自动化 API `127.0.0.1:42100`

仅回环，请求头 `X-Androc-Token: androc-local-dev`；只暴露语义动作（连接/启动/更新），不暴露像素坐标；
聊天、文件、终端数据面仍走 opencode HTTP/SSE/PTY。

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
| GET | `/state` | UI 状态、连接、本机组件、已保存连接、更新进度 |
| POST | `/connect?url=&password=` | 连接并保存一个服务器 |
| POST | `/start-local` | 启动本机组件并自动连接 |
| GET | `/local` | 已装版本、是否运行、URL（NativeRuntime） |
| GET | `/logs` | `native-runtime.log` 尾部 |
| GET/POST | `/proxy?path=/api/...` | 带认证转发到本机 opencode（默认 `/api/info`） |
| GET | `/musl?cmd=` | 在 shim rootfs 里跑一次性命令，返回输出 |
| GET | `/plugins` | 内置组件状态（`plugins` 为空，组件随 flavor 内置） |
| POST | `/plugin/install\|uninstall?id=` | 兼容接口：返回“组件随 APK flavor 内置” |
| GET | `/update/check` | 检查自更新，返回发行版与 APK URL |
| POST | `/update/download` | 下载并交给系统安装器 |

设计边界：token 固定、只绑定 loopback；`AutomationBridge` 在 Compose 进程内转发语义动作。

## 6. 真机验收与本地虚拟机

### 真机 60 秒验收（`oc` / `apk` debug）

| # | 操作 | 期望 |
|---|---|---|
| 1 | 安装并打开 App | 直接进 UI（连接页或上次会话）；本机 server 不自动启动 |
| 2 | “本机” → “启动并登录” | 前台通知出现，随后提示 OpenCode 已在本机运行 |
| 3 | 新建会话，发一句话 | 流式回复；选择模型遵循 [`client.md`](client.md) |
| 4 | 打开终端 | `git --version`、`python3 --version`、`node --version` 均有输出 |
| 5 | 打开文件/预览/音频 | 文件列表、图片/音频预览正常；音频/视频不自动播放；临时横屏按内容类别记忆 |
| 6 | 终端构建 | 在 Android 项目里执行 skill 的构建脚本输出 `BUILD SUCCESSFUL` |

辅助检查：

```sh
adb forward tcp:42100 tcp:42100
curl -s -H 'X-Androc-Token: androc-local-dev' http://127.0.0.1:42100/state
```

`/state` 的本机字段应显示 installed/running 与 serverUrl 指向本机端口。

### 本地虚拟机测试（x86_64 模拟器）

```sh
scripts/vm-test.sh                    # ui 版：构建、安装、启动
scripts/vm-test.sh ui --shot /tmp/opencode/shot.png
scripts/vm-test.sh oc                 # 内置运行时在 x86_64 上跑不起来，见下
```

- 默认 AVD `pv34`（x86_64 / Android 14），可用 `AVD=` / `SERIAL=` 覆盖。
- 构建自动带 `-PandrocAbis=arm64-v8a,x86_64`，否则 arm64-only 的 APK 装不进 x86_64 模拟器。
- **限制**：`oc` 版内置运行时是 arm64 二进制（syscall-shim + opencode），x86_64 模拟器执行不了，
  点「启动并连接」只会提示 `Failed to connect to /127.0.0.1:4098`；arm64 AVD 也不能在 x86_64 宿主启动。
- 查看完整界面请用 `ui` 版，在宿主机跑 `opencode serve --hostname 0.0.0.0 --port 4096`，
  App 填 `10.0.2.2:4096`（模拟器访问宿主机的固定地址）。

## 7. 发布流程与版本

1. 确认 `opencode.version` 为最新上游版本：
   `python3 scripts/check-opencode-latest.py --strict`（本地网络失败可核对 GitHub Releases；
   发版 CI 会严格校验）。
2. 本地默认版本号步进 **0.0.1**：改 `app/build.gradle` 的默认 `androcVersionCode` +1、
   `androcVersionName` 更新小版本（当前 `1.0.0` / `10000`）。
3. 用中文重写 `RELEASE_NOTES.md`（只保留当前版本，CI 把它当 Release 正文），并同步文档里的版本号。
4. 分别构建并真机验证 `ui` / `oc` / `apk` release（`./gradlew :app:assembleUiRelease :app:assembleOcRelease :app:assembleApkRelease`）。
5. 打 tag 并推送：`git tag -a vX.Y.Z -m "Androc X.Y.Z"`（或轻量 tag）→ `git push origin vX.Y.Z`，
   触发 `.github/workflows/release.yml` 构建签名 APK（版本号由 tag 推导，并跑 16 KB 静态检查与
   apksigner 校验）并创建 GitHub Release。`workflow_dispatch` 只构建签名 APK，不创建 Release。

`opencode.version` 由 `.github/workflows/bump-opencode.yml` 每天检查上游稳定版，只改
`opencode.version` 并通过 PR 提交；需要仓库开启 **Settings → Actions → General → Workflow
permissions → Allow GitHub Actions to create and approve pull requests**。升级版本号只改该文件，
不要本地下二进制或更新子模块，CI 构建/发版会按版本文件自动下载 arm64 运行时。

CI 上传的 debug artifacts 只保留 1 天并在新构建前清理旧 artifact。

### 已知缺口

| 缺口 | 现状 | 下一步 |
|---|---|---|
| **16 KB 页设备** | 真机只在 4 KB 页（PKB110）验证；`jniLibs` 与 android rootfs 的 ELF 只做静态检查 | 用 16 KB 页 Android 15/16 真机跑完整启动、终端、`assembleDebug`；保留 `ANDROC_16KB_STRICT=1` 的 CI 检查 |
| **android 包体积/首次解压** | 压缩约 300 MB、解压约 607 MB；全量内置，首次启动解压耗时取决于存储 | 首次安装/启动前提示空间；评估更小分层或按需工具层 |

## 8. 报错对照

| 现象 | 原因 | 处理 |
|---|---|---|
| `faltan binarios del runtime syscall-shim` / `syscall shim no disponible` | `nativeLibraryDir` 缺 `libsyscall_shim.so` / opencode / musl 库 | 重装 APK；确认 ABI 是 `arm64-v8a`；运行 `scripts/build-syscall-shim.sh` 重新产物 |
| `Android 插件（musl rootfs）未安装` | 没有可用 rootfs | oc/apk 确认内置 runtime 已解压；ui 无本机运行时 |
| `OpenCode 组件未安装` | 当前是 ui | ui 只做远程客户端，本机能力用 oc/apk |
| `java: cannot execute` / JVM 崩溃 | 没加载 fixexec shim | 先 `. /opt/androc/env.sh` |
| 本机连接一直转圈/失败 | 内置包未解压完、端口被占、健康检查超时 | 查看 `adb logcat -s OpenCodeLocal OpenCodeRuntimeAssets OpenCodeAndroidAssets`；重进或检查 `files/logs/` |
