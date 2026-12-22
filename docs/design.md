# Androc 设计

> 一句话：**一个 UI，一套 proot + Alpine musl 运行时，组件从签名内置组件按需安装。**

Androc 的复杂度集中在宿主：启动、挂载、校验、解压、自愈。用户和 agent 看到的
只有“连接服务器、发消息、开终端、装组件”。

---

## 1. 设计不变量

| # | 不变量 | 机制 |
|---|---|---|
| 1 | **单一运行时** | 所有进程都在 `proot -r <rootfs>` 内：opencode server、agent shell、终端、Gradle。`nativeLibraryDir/libproot.so` + `libproot_loader.so` 是唯一入口；rootfs 是 Alpine musl。 |
| 2 | **单一权威路径** | `$HOME` 只有一个（`files/home` 的 canonical path）；server cwd 是 `$HOME`，会话 cwd 是用户项目；`nativeLibraryDir` 每次启动从 `ApplicationInfo` 读取。proot 把 `$HOME`、`/dev`、`/proc`、`/sys`、`/system`、`hosts`、`resolv.conf` 绑进 rootfs，路径在内外一致。 |
| 3 | **rootfs 单一优先级** | `files/packs/android/<ver>/rootfs` → `files/runtime/<ver>/rootfs` → `files/runtime-core/rootfs`，只由 `MuslRootfs.dir` 实现。 |
| 4 | **组件单一来源** | 内置组件只有 `android`；OpenCode 与 runtime 随 App。`index.json` + `index.json.sig`（Ed25519）；`kind=tar`，`installed.size/sha256` 对应未压缩 tar；全量下载。 |
| 5 | **UI 单一来源** | `ui/` 是唯一 Compose 源码，只依赖 `contracts/` 与 `builtin/`；本机 server、shell、文件根由 `app/` 通过 `LocalRuntimeHost` / `LocalShellSpawner` 注入。行为不变量见 [`mobile-integration.md`](mobile-integration.md)。 |
| 6 | **自愈与续跑** | 内置 rootfs 带 `.installed-v2` 标记；下载写 `.part` 并校验 size/sha256；解压进临时目录后原子改名；启动前清理上一轮残留进程；失败的安装保留已安装版本。 |
| 7 | **启动按需** | App 启动只挂 UI；点“本机 → 启动并登录”才启动 opencode，前台服务负责保活；远程连接只走 HTTP/SSE。 |
| 8 | **版本单一来源** | opencode 版本只写在 `opencode.version`；发版 CI 用 `check-opencode-latest.py --strict` 校验；`RELEASE_NOTES.md` 只保留当前版本。 |

这些约束的实现位置：

| 约束 | 代码 |
|---|---|
| proot 启动、bind、环境 | `app/.../LocalRuntime.java` |
| rootfs 选择 | `app/.../MuslRootfs.java` |
| 内置 rootfs 解压 | `app/.../RuntimeAssets.java` |
| 内置组件签名、下载、解压 | （已移除；组件内置） |
| 组件安装与 skills | `app/.../AndroidAssets.java`、`AppPluginManager.java` |
| 本机对话框与注入 | `ui/.../LocalRuntimeDialog.kt`、`app/.../MobileFrontendActivity.java` |

---

## 2. 结构

```text
             ┌──────────────────────────────┐
             │ :ui  Compose                 │
             │ 连接 / 会话 / 聊天 / 文件 / 终端 │
             └──────────────┬───────────────┘
                            │ RuntimeConnection / PluginManager
             ┌──────────────▼───────────────┐
             │ :app  宿主                    │
             │ 启动、端口、密码、前台服务、自更新 │
             └──────┬───────────────┬───────┘
                    │               │
        ┌───────────▼──────┐  ┌─────▼─────────────┐
        │ proot + rootfs   │  │ :contracts          │
        │ opencode / shell │  │ 索引验签、下载、解压 │
        └───────────┬──────┘  └─────┬─────────────┘
                    │               │
        ┌───────────▼──────┐  ┌─────▼─────────────┐
        │ kernel-opencode  │  │ android            │
        │ 二进制 + 基础用户态 │  │ 工具链 + skills     │
        └──────────────────┘  └───────────────────┘
```

依赖方向：`:ui → :contracts`、`:app → :ui + :contracts`；
`:ui` 不依赖运行时实现。

---

## 3. 运行时的边界

| 层 | 内容 | 归属 |
|---|---|---|
| APK native | proot、proot loader、musl loader、opencode 二进制、libstdc++/libgcc | 随 APK，`nativeLibraryDir` |
| rootfs | Alpine minirootfs、bash/git/python/node、JDK/SDK/Gradle | 内置组件组件或 随 APK 内置 |
| 数据 | `$HOME`：workspace、会话、skills、`.config/opencode` | 应用私有目录，跨组件共享 |

- 组件的可执行文件由 proot 启动；APK native 目录只放“启动器”和随包二进制。
- 终端、agent shell、构建命令共享同一个 rootfs，因此路径、`JAVA_HOME`、
  `ANDROID_HOME` 只有一套。
- Android 包提供带工具链的 Alpine rootfs 与 skills，通过 `/opt/androc/env.sh`
  对上同一套路径约定。

---

## 4. UI 主题：胶囊状态栏与统一卡片

目标：底栏信息紧凑但不挤；卡片头一眼看清「类型 / 摘要 / 命中 / 复制」；详情弹层就是同一张卡片放大。

### 4.1 视觉 token

| 元素 | 值 |
|---|---|
| 卡片底色 | `AndrocColor.Medium`（主题色与背景混合） |
| 卡片圆角 | 10dp（列表卡）/ 12dp（详情弹层） |
| 状态胶囊 | 最小高 32dp，圆角 10dp，左右 8dp；两行：标题 8sp/`lineHeight` 9sp，数值 9sp/11sp |
| 图标胶囊 | 32dp 正方形，圆角 10dp，图标 18dp |
| 操作胶囊（展开/复制） | 圆角 6dp，9sp，水平 7dp、垂直 2dp |
| 卡片头 | 左：类型图标 15dp + 类型名；中：摘要；右：命中% + 复制 |
| 正文预览 | 适中模式统一 4 行 |
| 卡片外边距 | 上下各 2dp；列表项之间不再额外加间距 |
| 表格边框（Markdown） | 浅色 `#9E9E9E`/65%，深色 `#BDBDBD`/45% |

### 4.2 底栏

- 状态胶囊一行居中：左边合并的「上下文圆圈 + 命中」框、显示、Git、文件、终端、花费；左半是进度环，圆圈内直接显示上下文占用百分比，右半上方「命中」下方命中率（文字按命中语义色着色），两半都能打开同一张上下文/命中页；Git/文件/终端是图标胶囊，花费固定最右。
- 不再有 ↑↓ token。
- 已去掉「Excel 表格」分栏；不要恢复纯黑/纯白边框。
- 打开文件 / 终端 / Git / 会话媒体：各自打开独立 Activity（`FilesActivity` / `TerminalActivity` / `GitActivity` / `MediaActivity`，聊天内入口不改变聊天气泡位置），返回由系统 Activity 预测式转场还原。
- 文件页和媒体页点击条目都打开独立 `PreviewActivity`（系统 Activity 级转场，返回手势有预测性动画，底层列表的目录/滚动位置保留），不再在同一个 Activity 里原地替换内容。
- 会话媒体页按服务端顺序直接展示全部资产（图片缩略图 + 视频/音频/文档图标），不再先弹小窗再叠一层预览。
- 从会话进入文件页首次默认当前会话目录；之后按会话记住上次浏览的目录（切会话各用各的），外层「文件」入口才默认 home。
- Markdown 输出里的文件/媒体路径（裸路径、行内代码、`[文字](路径)`、独占行的音频/视频/图片路径）可直接点击；音频如 `.opus` 这类独占行显示为可点击音频卡片，点击文件直接进统一 `PreviewActivity` 播放/查看，点击文件夹直接打开 `FilesActivity` 进入该目录（按会话更新文件路径记忆），返回用 Activity 预测性动画回到聊天。
- 后台任务胶囊**悬浮在正文上、输入栏正上方（右对齐）**，不占布局高度，随输入框/键盘一起上移；单任务显示命令名和已运行时长，多任务显示数量；没有任务或打开子页时隐藏。
- 运行胶囊与 Pending 组成**底部悬浮胶囊栈**（不占布局高度）：运行任务在最上面，Pending 在下面，再下面是输入栏；Pending 为 28dp 胶囊行，左侧撤回、右侧红色 X。
- 有 Pending 时点停止：只结束当前这一轮思考，并让服务端继续发送 Pending（官方 `interrupt?resume=true` 语义）；确认弹窗文案随之变化。
- 「ctx / 命中」已合并为同一张页面（`CacheActivity` + `SessionCacheScreen`），以官方 v2.6.5 Context 面板为主：进度环、比例条、treemap、Session / Setup 明细、原文；唯一差异是不做「新增 / 总计 / 缓存」三态切换，而是把随时间新增、累计增长、缓存命中率三张图卡片直接全展开（窄屏纵向，宽屏三列）。不再保留旧的精简命中面板 / 横向命中卡片 / 逐步文本清单。
- 气泡位置可在设置里切换：底部=右下角对齐，顶部=右上角对齐；从屏幕边缘向内的顺序固定为 **Pending → 后台 Shell → 目标**。
- 目标胶囊在 `active / paused / complete` 三种状态都显示，状态灯：蓝=进行中、黄=已暂停、绿=已完成；点开可暂停、恢复或清除（清除有确认）。
- 手机没有底部导航：文件 / 终端 / 设置从会话列表右上角「⋯」进入，各自是独立 Activity；会话页也是独立 `ChatActivity`，返回由系统做 Activity 预测式转场。
- 平板模式由设置手动开启（默认关闭，关闭时横屏也是手机布局）：开启后左侧 rail + 分栏，文件/终端同样双列；左下圆形双箭头收起，收起后保留侧边栏，会话改走独立 `ChatActivity`。
- 悬浮球在最后一个 Activity 停下时立即显示、任意 Activity 回到前台就隐藏（自己维护 started 计数，不等 `ProcessLifecycleOwner` 约 700ms 的防旋转延迟）；点击用 `moveToFront()` 原样回到之前的页面，桌面图标同理（`singleTop`，不清栈）。图标是桌面图标的极简单色抽象，只有背景色、线条色和透明度，没有状态点/文字。位置按可达区（去掉底栏和四周留白）内的相对坐标记忆，横竖屏切换后保持同一相对位置。

### 4.3 卡片

- 聊天页四角圆形按钮统一 40dp/圆角 20dp/图标 20dp：左上返回、右上会话媒体、左下加号、右下发送/停止（右下会随发送/停止变色变内容）；会话列表顶栏圆形按钮同规格，底部服务器栏左右各留 16dp R 角安全边距，右下 Link 圆形服务器按钮同为 40dp 圆形；完整服务器胶囊手机最多 2 个、宽屏最多 3 个、平板最多 4 个（同时受宽度约束），多出来的服务器显示为只带主机尾数数字的短胶囊（不带图标），排在完整胶囊与右侧圆形按钮之间；完整胶囊拥挤时先去掉来源图标，尽量多显示服务器名字。
- 音频预览新增常驻参数卡片（打开页面即占位，解码前禁用半透明，避免加载完成弹高）：五行依次为 NFFT（256/512/1024/2048/4096）、HOP（按 NFFT 的 50%/75%/87.5%/93.75%，即 HOP=NFFT/2、/4、/8、/16）、Bin（40/80/160/320）、模式（Mel/线性；线性使用 FFT 原生 bin，自动检测有效带宽并让 0..cutoff 铺满完整频谱高度，纵向双线性插值到高分辨率，Bin 行变淡禁用）、恢复默认；横屏右侧列从上到下为返回/横屏/分享三个圆形按钮（固定顶部）、播放/时间卡、窗口选项、参数卡，最下是文件名、文件信息（播放卡与文件名/信息块上下对调）；音频/视频预览一律不自动播放（进入预览、旋转、界面重组都保持暂停在起点，只有点击播放按钮才播放）；每行用 Miuix 风格分段选择 Sub 而不是展开按钮；参数按源采样率分别记忆（SharedPreferences `audio_sub_fft_*` / `audio_sub_hop_div_*` / `audio_sub_bins_*` / `audio_sub_linear_*`），只影响当前采样率，恢复默认清空该采样率覆盖并回到自动分档。
- 音频预览不再重复显示卡片内文件名，直接显示波形 + Mel 频谱（mel bins 跟随 NFFT 分档（256/512/1024/2048/4096 → 40/80/160/320/320）；按源采样率最高 48kHz 分析；自适应 2^n NFFT/HOP：32k-48k 用 2048/256、16k-31.999k 用 1024/256、8k-15.999k 用 512/128），竖屏加高；横屏变左右布局，左侧频谱/波形吃满可用高度，右侧竖排窗口控制卡 + 播放按钮/时间 + 文件信息；竖线在 AudioVisualizer 内独立逐帧更新（不带动整卡重组），去除圆坨；窗口卡提供 `全部/20秒/10秒/5秒/2秒` 窗口长度选项（实际显示 min(选项, 全曲)）和横向滚动滑块——轨道全长代表整段音频，滑块长度与当前窗口占全长比例 1:1（如 10s 音频选 2s 占 1/5），滑块只移动观察窗口不改进度，窗口覆盖全曲（选「全部」或窗口≥时长）时滑块占满轨道并灰色禁用；底部只保留时间 + 圆角矩形播放按钮 + 总时长；预览页新增记住状态的临时横屏开关（仅内容旋转 90° 与横竖布局切换，Activity 保持竖屏，返回正常竖屏）。文件页「上一级 / 新建文件夹 / 创建 / 取消」统一用 Miuix 标准圆角矩形按钮（同一 48dp 高、按钮间距 12dp、上一级带背景），相邻顶部操作按钮同样保留间距。
- 文件列表按扩展名使用经过目视核对的 Miuix 开源符号图标（图像/音频/视频/Markdown/PDF/Office/压缩包/代码/字体/APK 等）配类型色，不再统一用文件图标。
- 卡片头统一：`[图标] 类型  摘要（命令首行 / 字数）  ……  命中%  [复制]`；前台运行中的 shell 在右下角显示主题色「正在运行」，点一下弹确认框选择是否「置于后台」；已移入后台的 shell 用同一角标显示黄色「后台运行」、绿色「后台完成」（不可点）。
- 展开入口只在卡片头（胶囊），正文不再用右下角覆盖式「展开」。
- 点开胶囊后的详情（Git diff / 编辑 / Write / 思考 / 工具详情 / 文件文本）统一使用 `AndrocTextSize` 里的字号变量（`Detail`/`DetailLineHeight`），正文用 `onSurface` 主文字色不再灰蒙蒙；不再各页写死 9~11sp；Git diff、编辑 diff、Write 正文自动换行，不再横向裁切；胶囊卡片正文/标题/角标同样用 `CardBody`/`CardTitle`/`CardBadge` 与 21dp 行高统一放大。
- 完整模式（expanded）不再显示「展开」。
- 思考卡片不显示命中率：它和同一步的 shell 共用同一个请求值，重复显示没有信息量。
- 适中模式正文统一 4 行：思考 4 行；shell 共 4 行（命令最多 2 行，命令只有 1 行时输出 3 行）；其他工具 4 行。
- 适中模式不再单独显示「命中 / in / cache / out」行；只有完整模式在卡片后显示 token 明细。
- 上下文压缩也走同一套卡片头（图标、字数、展开、复制）。
- 对话内图片只显示方形缩略图（消息 104dp、工具 104dp、详情 128dp，圆角 10dp），`Fit` 完整显示整张图、留边不裁切，点一下全屏缩放；精简模式消息缩略图缩到 64dp。多图在同一个全屏查看里左右滑动翻页（缩放时用两侧箭头兜底），输入框附件也一样。
- 输入框上方待发送的附件：点缩略图可以全屏预览，右上角 X 删除。
- 卡片间距统一由卡片自身上下各 2dp 提供；不要按「消息」再加间距（服务端每一步是独立消息，加了会时大时小）。

### 4.4 详情弹层

- 点击卡片打开的弹层 = 同一张卡片的放大版：同样的头（返回 + 图标 + 类型 + 摘要 + 命中 + 复制）、同样的 `AndrocColor.Medium` 底色和 12dp 圆角。
- Git 页（仅本机 Git）分三段：**变更 / 历史 / 分支**。
  - 变更：状态字母以 `git status` 为准（新增 A / 修改 M / 删除 D / 重命名 R），路径省略中段，`+N −N`；点文件弹层看 diff（保留 `-U3` 上下文，新文件没有上下文）。
  - 历史：顶部是分支筛选（全部 / 本地分支），Canvas 车道图 + 提交列表；点提交展开文件列表（每行带 `A/M/D/R`），点文件弹层看该提交对这个文件的 diff；分支/标签用 chip 标在提交上。**只读**，不做切换/提交/暂存（操作留给终端或 AI）。
  - 当前目录是独立空仓库时，历史页会提示并给出「查看上级仓库」，避免 workspace 的嵌套 `.git` 挡住 home 的提交。
  - 远端（OpenCode API 没有 log）仍只有「工作区 / 上一次提交」两段；分支列表走官方 `/api/vcs/branch`，以只读分支条显示，不改成本地历史看板。
- 未检测到 Git 时提供「初始化 Git 仓库 / 重新检测」：初始化走 `POST /api/vcs/init`；重新检测走 `POST /api/location/reload` 重建 location 缓存，用于终端里手动 `git init` 后仍显示空的情况（服务端只在 location 建立时判断有没有 VCS）。
- 子页（文件/终端/Git）顶部不显示返回按钮（用底栏图标或系统返回）。

### 4.5 实现

| 元素 | 代码 |
|---|---|
| 状态栏 | `ChatStatusBar` / `StatusChip2` / `StatusIcon` |
| 卡片头 | `ToolBlock` / `ReasoningBlock` / `ConversationCard` |
| 操作胶囊 | `ActionChip` |
| 详情弹层 | `DetailOverlay` + `ReasoningDetailCard` / `ToolDetailCard` / `GitDiffPopup` |
| 子页 | `ChatScreen.innerPage`（1 文件 / 2 终端 / 3 Git） |
| 独立页面 | `ChatActivity` / `FilesActivity` / `TerminalActivity` / `SettingsActivity` / `CacheActivity` + `StandalonePage` |
| 悬浮球 | `OverlayBubble`（Activity 生命周期即时显示、moveToFront、静态单色图标、背景/透明度、可达区相对位置记忆） |
| 顶栏收纳 | `SessionsScreen`（40dp 统一右对齐，按实测宽度逐级收进「⋯」） |
| Shell 行数 | `ShellBlock.onLines` 回传渲染行数，输出拿剩余行 |
| 平板分栏 | `AppRoot.MainScreen`（`tabletMode` / `sidebarCollapsed`），文件/终端共用左侧列 |
| 目标卡片 | `GoalPill` / `FloatingGoal`（`opencode.goal` RPC + `rpc.opencode.goal.changed`） |
| 暂存回退 | `AppModel.revertTo / clearRevert / commitRevert`（stage 隐藏、发送/切模型时 commit） |

### 4.6 反例

- 在消息之间额外加 10dp 间距（卡片头之间应统一 4dp）。
- 正文右下角覆盖「展开」。
- 完整模式还显示「展开」。
- 状态胶囊固定死高度 + 不给 `lineHeight`（第二行会被顶出胶囊）。
- 详情弹层另起一套头/底色。

---

## 5. 文档索引

| 文档 | 内容 |
|---|---|
| [`handover.md`](handover.md) | 现状、启动链路、60 秒验收、已知缺口 |
| [`series.md`](series.md) | 产品分层、三个发行版、安装更新、内置组件包格式 |
| [`paths.md`](paths.md) | 应用目录、proot 挂载、环境变量、端口 |
| [`commands.md`](commands.md) | 构建、调试、发布与日常命令 |
| [`plugins.md`](plugins.md) | `opencode` / `android` 两个插件条目与安装语义 |
| [`model.md`](model.md) | 默认模型解析与写入 |
| [`connections.md`](connections.md) | 多服务器、排序、记忆、保活 |
| [`android-musl.md`](android-musl.md) | musl rootfs 组成、工具链布局、实测体积 |
| [`packs.md`](packs.md) | 内置组件索引、签名、发布节奏 |
| [`storage.md`](storage.md) | 应用私有目录与外部存储边界 |
| [`integration.md`](integration.md) | 官方 App、其他客户端、API 接入 |
| [`mobile-integration.md`](mobile-integration.md) | UI 行为不变量 |
| [`automation-api.md`](automation-api.md) | 回环自动化 API |

---

## 6. 改动检查

- [ ] 新增路径时，先确认它属于 `$HOME`、rootfs 还是 `nativeLibraryDir`，并写进 [`paths.md`](paths.md)。
- [ ] 新增 rootfs 来源时，同时改 `MuslRootfs.dir` 与本文 §1。
- [ ] 新增内置组件时，同时更新 flavor 资产、`AndroidAssets` 与文档。
- [ ] 新增 UI 行为时，保持 [`mobile-integration.md`](mobile-integration.md) 的不变量；底栏与卡片遵循 §4 的胶囊规范。
- [ ] 改启动链路时，跑完 [`handover.md`](handover.md) §5 的六步验收。
- [ ] 发版前跑 `check-opencode-latest.py --strict`，并确认 `ui` / `oc` / `apk` 三个 APK 都能安装启动。
