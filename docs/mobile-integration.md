# 前端集成：内置 `:ui` 模块

Androc 的 Compose 前端现在**直接内置在仓库里**：

```groovy
// settings.gradle
include(":ui")
```

`ui/` 是原来的 `client/` 模块改名而来，包含数据层、全部 Compose 界面、终端、
文件和设置页。`app` 通过 `implementation project(':ui')` 使用它。

完整的产品形态（一个 App、三层能力、pack 下载）见
[`series.md`](series.md)。这里只说明前端结构与行为约定。

## 一个 App，一个 UI 源码

- **Androc（本仓库 `:app`）** 是唯一应用；`ui` / `oc` / `apk` 是三个构建 flavor。
- 原来的 `a2heng/opencode-android-ui` 不再维护，代码并入 `:ui`，不再维护第二份
  源码，也不再用 git submodule。
- `:ui` 只依赖 `:contracts`，不依赖 `:kernel`；它通过 `RuntimeConnection`
  接收服务器地址和凭据，不启动任何进程。
- 需要独立 UI APK 时，从同一个 `:ui` 模块组装，不复制代码。

## 登录和设置

登录页按连接来源分标签：`ui` 只有**局域网 / 远程**，`oc` / `apk` 多一个**本机**。
远程标签支持配对链接、二维码扫描和地址+密码三种入口；保存的连接带来源标签，
登录页与设置页的「管理」共用同一份列表。

- 连接：本机内核 / 局域网 / 远程 / 官方 App 配对链接；
- 能力包：kernel pack、tools pack 的安装、更新、修复、卸载；
- 存储与诊断。

## UI 行为约定

这些是踩过坑的行为，改 `ui/` 时必须保持（不变量，不是“曾经和另一个仓库同步”）：

| 能力 | 位置 | 说明 |
| --- | --- | --- |
| 默认模型 | `SettingsScreen.kt` + `AppModel.updateDefaultModel` | 选择页必须放在滚动 Column **外面**（用 `Box`），否则 `fillMaxSize` 被压成 0 高度，表现为「点默认模型没反应」；新建会话后调 `POST /api/session/{id}/model` 真正落到服务端 |
| 保存连接 | `ConnectScreen.kt` + `AppModel.savedConnections` | 只有 ping 通过才写入；登录页「最近连接」可直接重连、可删除；改地址/密码或取消立即 `cancelConnect()`；每条带 `Local/Lan/Remote` 来源 |
| 远程配对 | `AppModel.connectPairingLink` + `Pairing.kt` + `QrScanDialog.kt` | 与官方一致：`…/auth/connect/<code>` 或 `{code,urls}` JSON；`GET` 兑换出 30 天令牌当密码保存；code 一次性，401 提示过期；多地址逐个尝试；扫码只在本地解码，拒绝相机权限时保留粘贴 |
| 连接重试 | `AppModel.connect` | 登录页第一次连不上停在原地（`hadConnected=false`），用过之后掉线才退避重连；`ON_RESUME` 补一次 |
| 后台保活 | `ConnectionService.kt` + `OpenCodeRoot.kt` | 连上后前台服务保持 SSE；`ON_RESUME` 调 `ensureKeepAlive()` 补启动（宿主在 `onCreate` 自动连接时可能被系统拒绝 FGS） |
| 路径统一 | `Models.kt` → `normPath` / `isAbsolutePath` / `joinPath` | 服务端返回的 `\` 统一成 `/`；`C:` 的上一级是 `C:/` |
| 相对路径 | `AppModel.resolvePath` / `Markdown.resolveFileRef` | 不以 `/` 开头的路径按「会话目录 → HOME → 文件页根」补全，避免 `/api/fs/read` 按服务端 cwd 解析（404/打开错文件） |
| 文件页上一级 | `FilesScreen.kt` / `NewSessionDialog.kt` / `FileMentionDialog.kt` | 根路径（`/`、`C:/`）不再往上；相对 `fsDir` 先补到基准根再切父目录 |
| Git「上一次提交」 | `AppModel.loadGit` | committed 模式传 `base=HEAD~1`；工作区干净时自动切过去 |
| 会话列表去重 | `SessionsScreen.kt` | 时间视图必须用 `groupedRest`（`recent` 已从 `rest` 取走前 3 条），否则同一会话出现两次 |
| 键盘跟随滚动 | `ChatScreen.kt` | 只处理**往下滚**：手指向下滑动 ≥28dp 时 `hide()` 收起键盘；往上滚不做任何事，不再“滑出键盘”。只看用户手势，流式内容/程序滚动不管；系统 IME 不能逐像素跟手 |
| 流式内容不顶行 | `ChatScreen.kt` | 不在底部时冻结 live 气泡（文本/思考），避免生成中的文字不断改变底部 item 高度、把用户正在看的行顶下去；回到底部自动解冻 |
| 远程实时更新 | `OcClient.events` + `AppModel.handleEvent` | 优先 SSE 推送；事件名去掉 `.<数字>` 聚合后缀再匹配；60 秒无心跳（含 `: heartbeat`）视为半开并重连；`scheduleReload` 用 350ms 固定节流，不能取消后重等；后台空闲暂停 SSE，有回合时保持到结束 |
| PTY | `AppModel.createPty` | 远端终端先让服务端用自己的默认 shell（Windows 上是 Git Bash/cmd），旧服务端再退回 `bash`；**Androc 本机终端不走这里**，由宿主注入本机 proot shell |
| 文件预览只此一份 | `FilePreview.kt` + `ImageViewer.kt` | 聊天里的文件卡片、文件页、Markdown 里的文件引用都调 `FilePreviewContent`；图片统一 `ClickableBitmap` → `ZoomableImageDialog`（手势用 Telephoto），不要在各页面里再写一份 |
| Markdown 渲染 | `Markdown.kt` | 表格网格线只有一套 1dp（每格各画 0.5dp 会叠成粗细不齐的接缝）；代码块右上角有复制；独占一行的 `![alt](src)` 渲染成图片卡片，点击全屏缩放 |
| Go 额度 | `GoUsageCard.kt` + `AppModel.loadGoUsage` | 只在 `providerID == "opencode-go"` 时显示：设置页在模型/模式卡片下、对话 `/usage`、以及命中率右侧的消费胶囊（Go 会话 cost=0 时改用本月额度百分比）；Credential 只在内存里用于读 Console 每日用量，不持久化 |
| 页面导航 | `AppRoot.kt` + `ChatActivity/FilesActivity/TerminalActivity/SettingsActivity/CacheActivity` | 会话、文件、终端、设置、命中率都是独立 Activity，返回走系统 Activity 级预测式转场；手机无底栏，统一从会话列表右上角「⋯」进入；`AppModelStore` 让这些 Activity 共用同一份 `AppModel` |
| 平板模式 | `AppRoot.MainScreen` + `AppModel.tabletMode/sidebarCollapsed` | 设置手动开启（默认关）；关闭时横屏也是手机布局；展开侧栏 = 列表 + 内嵌聊天双栏，收起 = rail + 完整手机版（会话走独立 Activity）；窄列按实际宽度把顶栏按钮逐级收进「⋯」，自动隐藏命中率/菜单 |
| 目标 /goal | `AppModel.goal*` + `FloatingShells.GoalPill/FloatingGoal` | 状态取 `opencode.goal` RPC 和 `rpc.opencode.goal.changed`；active/paused/complete 都要显示气泡，暂停/完成也要能点开恢复或清除 |
| 聊天胶囊 | `ChatScreen.kt` | 小/中/大 = 2/4/6 行；严格贪吃蛇按行填满（末尾不足一列留空）；正文单独占一行、前后断开卡片行流；卡片高度按档位固定，横线不等内容就先画；图标在第一行左侧、命中率色点挂在图标右下角。圆角统一 Miuix Card 默认 16dp，卡片内左右 13dp、列表左右 12dp；「无」档把整段摊平成行，工具/思考按名称计数、跨 run 合并成一行（始终显示 ×N），不会先出两行再并成一行 |
| 用户消息 | `ChatMessages.kt` | 所有显示档位下样式完全一致（不随小/中/大/无变化）：主题色实心气泡 + `onPrimary` 文字；窄屏占满整行，宽屏（>600dp）封顶 600dp 后靠右 |
| 子代理任务 | `ChatScreen.kt` + `AppModel.subagentSession` + `SubagentActivity` | `task` / `subagent` / `agent` 派生的子会话不进会话列表（按 `parentID` 过滤）；会话内显示整宽任务卡，点开是只读页（默认小档、无输入框、不能选模型/模式）；定位子会话：工具输出里的 `ses_` id → 父会话 + 标题 |
| 活跃宽限 | `AppModel.isHot` + `SessionsScreen` | 结束 24 小时内仍算「活跃」：分组、排序、行高亮都用同一套判断，不会一结束就掉下去、也不会因为另一个会话停止而互换位置；页面每 15s 刷新一次 |
| 回退 | `AppModel.revertTo/clearRevert/commitRevert` | 和官方一致：只 stage，消息从边界起隐藏、文本回填输入框、可撤销；发送新消息/切模型/切 Agent 时才 commit（永久删除） |

## 0.8 最终确认状态（2026-12-05）

### 页面与返回

- 手机没有底部导航。会话 / 文件 / 终端 / 设置 / 命中率都是独立 Activity：
  `ChatActivity`、`FilesActivity`、`TerminalActivity`、`SettingsActivity`、`CacheActivity`，
  通过 `AppModelStore` 共用同一份 `AppModel`。
- 会话列表右上角「⋯」里是搜索 / 服务器 / 新建 / 文件 / 终端 / 设置；宽度够时直接铺在顶栏，
  放不下的才收进菜单。
- 返回一律交给系统 Activity 预测式转场；会话内的文件 / Git / 终端仍是聊天子页
  （`ChatScreen.innerPage`），返回先回聊天。
- 平板侧栏展开时聊天内嵌在右侧双栏（不跳 Activity）；侧栏收起后会话走 `ChatActivity`。

### 启动、回前台与悬浮球

- `MobileFrontendActivity` 是 launcher，`launchMode=singleTop`：点桌面图标只把任务提到前台，
  **不清栈**。之前停在列表就回列表，停在会话就回会话。
- 悬浮球点击用 `ActivityManager.appTasks.first().moveToFront()`，同样原样恢复栈顶页面；
  不要用 launcher intent 重新进入。
- 悬浮球挂在 `ProcessLifecycleOwner` 上：任意页面退后台显示、回前台隐藏；黑 / 白 / 跟随主题，
  三档透明度，可拖动并记忆位置，限定安全区；状态点 Idle / Running / Done / Error / Offline。

### 顶栏与列表

- 会话列表顶栏所有按钮（含排序）统一 40dp、右对齐；按列表实测宽度
  350 / 300 / 250 / 200 / 150 / 100dp 分档，放不下的从左侧收进「⋯」，外面已显示的不重复。
- 极窄时才只留排序 +「⋯」或仅「⋯」。
- 会话标题显示「项目名 · 会话名」，项目名取 `session.directory` 最后一段。

### 新建文件夹

- 新建会话对话框：点「新建文件夹」后，输入行**原位替换**底栏按钮和「会话将在此目录运行」提示，
  取消恢复，卡片高度不变。
- 文件页：路径与快捷目录之间常驻一行，右侧「新建文件夹」胶囊按钮；点开原地变胶囊输入 +
  创建 / 取消，行高固定 46dp。
- 两处共用 `FolderNameInput`。

### 自更新

- 发行版只有 `ui` / `oc` / `apk`。
- `UpdateClient` / `UpdateCheck` 只按当前 `BuildConfig.FLAVOR` 精确匹配
  `androc-<ver>-ui.apk` / `-oc.apk` / `-apk.apk`。

### 本机运行时网络

- proot 内所有 HTTP(S) 通过 `LocalNetworkProxy`（`LocalRuntime.buildEnv` 注入 `HTTP(S)_PROXY`），
  域名由 App 进程用 Android netd 解析。
- `/etc/hosts` 只固定 `opencode.ai` 和 `models.opencode.ai`；`webfetch`、`curl`、`git`
  访问任意域名走代理，因此可用。

## 构建

```sh
./gradlew :app:assembleDebug
# 不再需要 git submodule update
```

前端在 `ui/`，宿主在 `app/`；`:ui` 的 namespace 是
`com.a2heng.androc.ui`，Androc 的 applicationId 是
`com.a2heng.androc(.debug/.beta)`。

## 已废弃的旧方案

以前用过 `mobile/opencode-mobile` 子模块、`LocalServerInfoProvider`
ContentProvider 自动握手和 mobile 仓库里的 `:client` 模块。ContentProvider
仍保留为同机客户端的可选便利，但不再是跨产品集成契约；官方 OpenCode
Android 走标准 pairing（见 `series.md` §8）。
