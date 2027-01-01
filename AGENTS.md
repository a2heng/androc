# Androc 仓库规则

**设计信条：** 复杂度由机制承担，用户/代理保持透明。只有一个运行时（syscall-shim + Alpine musl rootfs），
每样东西只有一个权威路径，任何失败都能自愈或续跑。如果某个改动让用户必须了解
内部细节，它大概率是错的。

## 文档索引

| 文档 | 看什么 |
|---|---|
| [`README.md`](README.md) | 项目简介、三个发行版、快速构建入口 |
| [`docs/design.md`](docs/design.md) | 设计信条/架构/启动链路、UI/UX 视觉规范、页面与行为不变量 |
| [`docs/runtime.md`](docs/runtime.md) | 发行版、运行时/rootfs、内置包、路径挂载、工具链、存储边界 |
| [`docs/client.md`](docs/client.md) | 连接管理、SSE/保活、模型/Provider/Go 额度、OpenCode API 覆盖 |
| [`docs/development.md`](docs/development.md) | 构建脚本、调试/自动化 API、真机验收、发布、报错、已知缺口 |
| [`docs/integration.md`](docs/integration.md) | 官方 App、同机 App、HTTP API、Console、配对与安全 |
| [`docs/icons/`](docs/icons/) | 启动图标 SVG 源（`scripts/gen-app-icons.py` 生成 PNG） |
| [`RELEASE_NOTES.md`](RELEASE_NOTES.md) | 当前版本发布文案（增量，CI 当 Release 正文） |

## 准则

1. **先读文档：** 按任务读上方索引里的对应文档，不要只凭记忆改行为；行为改动同步更新对应文档。
2. **运行时只有一套：** syscall-shim（`libsyscall_shim.so`，seccomp-BPF + SIGSYS，无 ptrace/namespace/proot）+ Alpine musl rootfs。Android 工具在同一个 rootfs 里通过 `/opt/androc/env.sh` 使用。
   没有 proot 回退，也没有 `libproot*.so`。
3. **rootfs 优先级唯一：** `files/packs/android/builtin/rootfs` →
   `files/packs/android/<ver>/rootfs` → `files/runtime/<ver>/rootfs` →
   `files/runtime-core/rootfs` → `files/packs/runtime-core/<ver>/rootfs`。
   新增来源时同步 `MuslRootfs.dir` 与 `docs/runtime.md`。
4. **路径用运行时值：** `$HOME`（`files/home`）、`$PWD`、`nativeLibraryDir` 在运行时
   生成；脚本里写死包名或 JDK/SDK 路径会让 App 换签名后失效。
5. **组件内化到 APK flavor，组合关系固定：**
   - `ui` = **UI**
   - `oc` = **UI + OC + Runtime**
   - `apk` = **UI + OC + Runtime + Android 编译环境**

   因此 `apk` 必须同时具备 OC 的运行时/工具层和 Android 工具链（JDK/SDK/Gradle/aapt2/adb
   + android skills），不能只带 Android 工具链；`oc` 必须带完整 Runtime；`ui` 只有界面。
   新增工具或环境层时先按这个组合关系判断它该进哪一层。
6. **本地编译默认只用 release 压缩的 UI 包：**

   ```sh
   ./scripts/build-ui.sh          # 只构建 UI localRelease（release 压缩体积 + debug 身份）
   ./scripts/deploy-debug.sh      # 构建并安装到真机（可选 --launch）
   ```

   `localRelease` = release 的 R8 压缩/资源裁剪 + debug 身份（debug 签名、`.debug` 后缀、
   图标内部代码文字为红色（背景同普通版）、应用名 `Androc debug`），包体与正式 release 相当，app id 为
   `com.a2heng.androc.ui.debug`，与正式 release 共存。**不要默认再打
   `assembleUiDebug` / `assembleOcDebug` / `assembleApkDebug` 或 oc/apk 大包**；只有任务明确
   需要其它 flavor、正式发布或调试接口时才按需构建，不要顺手把三个 debug/release 全打一遍。

   正式发布/校验仍用固定工具链：

   ```sh
   python3 scripts/check-opencode-latest.py --strict
   ./gradlew :app:assembleUiRelease :app:assembleOcRelease :app:assembleApkRelease
   ```

   需要运行时资产时执行 `python3 scripts/fetch-toolpacks.py`（统一按 `toolpacks.version` + `toolpacks.sha256` 拉取预构建资产，并校验 `opencode.version` 与仓库一致）。

6.1 **全量端侧资产由 arm64 workflow 自动维护：** `.github/workflows/packs.yml` 在原生 arm64 runner 上构建 runtime rootfs、
   android pack、oc-tools、gradle-deps、sdk-meta 和 opencode，发布 `toolpacks-<opencode.version>-<run>`（或手动 tag）
   Release，并自动把 `toolpacks.version` / `toolpacks.sha256` 写回 `main`。触发条件：每日检查 opencode 更新、
   `opencode.version`/`packs/**`/构建脚本变化，或手动 `workflow_dispatch`。验证看 workflow 的构建日志；不要下载大包再验。
   CI/release 只 fetch 预构建结果，**禁止编译时重建这些 pack**。

6.2 **升级 opencode 版本：** 平时无需手工操作；`packs.yml` 每天检测最新稳定版并自动更新
   `opencode.version` + 重建 toolpacks + 回写 pins。只有需要立即升级时才手动触发 workflow 或改
   `opencode.version` 后提交（push 会自动触发）。确实需要查阅上游源码时用 `reference/opencode`、
   `reference/miuix` 两个只读参考子模块（按需浅克隆）。

7. **发版前：** `check-opencode-latest.py --strict` 通过，`opencode.version` 是最新
   上游版本且 toolpacks 已同步；release workflow 会按 tag 自动重生成 launcher 图标版本，
   并校验 16 KB/签名后创建或覆盖同名 Release 资产。
8. **改行为时同步文档和技能。** 文档给仓库评审；技能和
   `$HOME/.config/*/AGENTS.md` 才是代理启动时加载的内容。
9. **`ui/` 是唯一的 UI 来源。** 不引入第二份 UI 拷贝；保持
   [`docs/design.md`](docs/design.md) 的行为不变量。
10. **相对路径先补全。** `normPath` 只修分隔符；不以 `/` 开头的路径必须先经
    `AppModel.resolvePath` / `Markdown.resolveFileRef`，再发给 `/api/fs/read`。
11. **`RELEASE_NOTES.md` 是增量的。** 只保留当前要发的版本，用中文写，不写历史
    章节。CI 会把整个文件当作 Release 正文。
12. **提交信息：ASCII 头之后全部用中文。** 格式 `type(scope): 中文摘要`，正文中文。
    `type` 只用：`feat`、`fix`、`perf`、`refactor`、`docs`、`test`、`build`、
    `ci`、`chore`、`revert`。`scope` 只用：`ui`、`app`、`server`、`shim`、
    `toolbox`、`plugin`、`skill`、`model`、`conn`、`chat`、`fs`、`build`、
    `release`（可省略）。
13. **调试接口只存在于 debug source set，release/localRelease 必须完全没有。**
    `DebugApi`（`127.0.0.1:42010` + `adb forward`）和 `AutomationServer` 在
    `app/src/debug/java/`，`DebugState` 在 `ui/src/debug/java/`；只有 debug variant
    会编译它们。它让整个应用对调试 API 透明：`/state`（完整当前会话/消息/parts/文件/Git）、
    `/sessions`（全量会话）、`/sessions/<id>/messages`（完整对话）、`/conversations`、
    `/view`（View 树）、`/screenshot`（应用自身 View 截图 PNG）、`/api/...`（带凭据转发到当前
    opencode 后端）、`/git`、`/shell`。规则：
    - 保持 `DebugApi`/`DebugState`/`AutomationServer` 只在 debug source set；main 里只能通过
      `if (BuildConfig.DEBUG)` 反射启动，不能让 release 编译或直接引用这些类。
    - 禁止监听 `0.0.0.0`，禁止暴露密码；只绑定 `127.0.0.1`。
    - 发版前检查 `app/build/outputs/mapping/*Release*/usage.txt` 没有 DebugApi/DebugState，
      release/localRelease APK 里搜不到 `debug-api`/`42010`/`DebugApi` 类，且
      `curl 127.0.0.1:42010/health` 连不上。localRelease 是 release 变体：不能有调试接口。
    - 不要再用 adb 截屏看应用（用户会占用手机）；用 `/view`、`/screenshot`、`/state`
      或 `scripts/render-miuix-icons.py` 渲染图标。
14. **命名直白，路径即提示词：** 文件名、目录、脚本、二进制、类和环境变量都要一眼说明用途，禁止黑话、缩写、来源代号（例如 `ikernel`、`dsh_alpine`）；路径和内容要互相印证。改动组件行为时同步修改路径、内容和文档/skills，保持双保险一致。
