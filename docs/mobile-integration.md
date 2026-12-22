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
| 后台保活 | `ConnectionService.kt` + `AppModel` | 连上后前台服务保持 SSE；`AppModel` 用进程内 Activity 生命周期计数统一驱动前后台（独立 Activity 切上来不会把根页面 `onStop` 误判成退后台），回前台补保活、同步消息/运行状态/表单/队列并重启半开 SSE |
| 路径统一 | `Models.kt` → `normPath` / `isAbsolutePath` / `joinPath` | 服务端返回的 `\` 统一成 `/`；`C:` 的上一级是 `C:/` |
| 相对路径 | `AppModel.resolvePath` / `Markdown.resolveFileRef` | 不以 `/` 开头的路径按「会话目录 → HOME → 文件页根」补全，避免 `/api/fs/read` 按服务端 cwd 解析（404/打开错文件） |
| 文件页上一级 | `FilesScreen.kt` / `NewSessionDialog.kt` / `FileMentionDialog.kt` | 根路径（`/`、`C:/`）不再往上；相对 `fsDir` 先补到基准根再切父目录。文件页顶部不再显示「文件」标题：上一级移到新建文件夹同一行左侧左对齐，有正常按钮背景；上一级后面新增「逆序」按钮（切换列表正/逆序并高亮选中态，SharedPreferences `files_reverse_order` 持久化记忆）；进入新建文件夹时隐藏上一级，只留输入框 + 创建/取消；两者都使用 Miuix 标准圆角矩形（16dp squircle）按钮，控件统一 48dp 高，创建/取消与其它圆角按钮之间都保留 12dp 间距 |
| Git「上一次提交」 | `AppModel.loadGit` | committed 模式传 `base=HEAD~1`；工作区干净时自动切过去 |
| 会话列表去重 | `SessionsScreen.kt` | 时间视图必须用 `groupedRest`（`recent` 已从 `rest` 取走前 3 条），否则同一会话出现两次 |
| 键盘跟随滚动 | `ChatScreen.kt` | 只处理**往下滚**：手指向下滑动 ≥28dp 时 `hide()` 收起键盘；往上滚不做任何事，不再“滑出键盘”。只看用户手势，流式内容/程序滚动不管；系统 IME 不能逐像素跟手 |
| 流式内容不顶行 | `ChatScreen.kt` | 不在底部时冻结 live 气泡（文本/思考），避免生成中的文字不断改变底部 item 高度、把用户正在看的行顶下去；回到底部自动解冻 |
| 远程实时更新 | `OcClient.events` + `AppModel.handleEvent` | 优先 SSE 推送；事件名去掉 `.<数字>` 聚合后缀再匹配；45 秒无任何字节（服务端每 15 秒 `: heartbeat`）视为半开并重连；`scheduleReload` 用 350ms 固定节流，不能取消后重等；后台空闲暂停 SSE，有回合时保持到结束。发送后用户消息事件直接落地，合并整页时保留比服务端副本更新的流式文本；断流/回前台先整页同步并按 1.2s 补页封住缺口；回合中每 5 秒对账一次兜底；`/session/active` 结果不被读取期间到达的 SSE 起停事件覆盖 |
| 停止与 Pending | `AppModel.interrupt` + `OcClient.interrupt` | Stop 调 `POST /api/session/:id/interrupt?resume=true`：只停止当前回合，等待中的 steer / Pending 由服务端继续发送（和官方一致；如果是普通 queue 下一轮消息仍留在队列里） |
| 上下文 / 命中面板 | `SessionCacheScreen.kt` + `ContextAnalysis.kt` + `ContextUsage`/`ContextRaw` | 合并为一张以官方 v2.6.5 Context 面板为主的页面：数据对齐 `/context/usage`、`/context/raw` 全字段（window.measured、compactionTrigger、cache last/session/misses、media、prompt、buckets(items)、steps）。进度环、比例条、treemap、Session/Setup 明细、原文全部保留；官方原「新增 / 总计 / 缓存」三态切换直接平铺成三张图表卡片（窄屏纵向、宽屏并排），因此旧的精简命中面板已删除。底部合并框左半圆内显示上下文百分比，右半上方「命中」下方命中率（文字按语义色着色），左右都进这张页；顶栏「原文 / 刷新」是标准文字按钮 |
| 会话列表命中率 | `SessionsScreen.kt` + `CacheActivity` | 点命中率进入同一张上下文/命中页；会话级命中率仍用 `session.tokens.cache.read / (input + cache.read)` 口径 |
| 终端 PTY | `AppModel.loadPtys/createPty/attachPty` + `TerminalScreen.kt` | 仅走官方 v2.6.x 持久终端 `/api/experimental/session/:id/terminal`（服务端需声明 `capabilities.persistentPty`）；从列表进入且没开会话时借用最近顶层会话并在 UI 明示，不再回退经典 `/api/pty`。**手机端布局（物理宽度/高度 + 字号缩放后的行列数）是唯一尺寸标准**：只有 Compose 布局驱动的 emulator resize 才更新 `ptyViewCols/Rows` 并发控制帧；`attached`/`resized` 回包应用给 emulator 时加 `ptyApplyingServerSize` 守卫，不反推回控制帧；控制器已有布局尺寸时忽略滞后的 `resized` 广播与旧 checkpoint，观察者/布局未测量时才跟随服务端规范尺寸。snapshot `head==0` 从 cursor=0 全量回放，否则回放 checkpoint + `tail`；socket 等 `attached`/`replay_complete` 后再发 framed binary 输入与 resize 控制帧，`resized` 的 checkpoint 重置屏幕；回前台检测断线自动重连；列表/创建失败如实显示错误，创建期间按钮显示「创建中…」防连点。`persistent-pty.*` 事件刷新列表；**Androc 本机终端不走这里**，由宿主注入本机 proot shell |
| 会话媒体 / 资产 | `MediaPanel.kt` + `MediaActivity` + `AppModel.openSessionAssets/openSessionAsset` | 聊天顶栏图片按钮像 Git/文件/终端一样打开独立 `MediaActivity`（不再弹小窗/叠层）：列表按服务端返回顺序（`order=desc&distinct=true&counts=true&limit=24`，最近/引用使用在前）直接铺开，图片行带缩略图（blob 优先、路径回退），视频/音频/文档用语义图标并显示类型、MIME、大小、时长、时间、来源；分类过滤走 `type=`，游标分页保留「较新 / 加载更早」（游标栈 64）。点任意条目打开独立 `PreviewActivity`（系统 Activity 级打开/退出转场 + 返回手势预测性动画），返回回列表继续看别的；（`PreviewTarget`：blob 失败回退路径，旧消息无 blob/path 时从单条消息原文的 data: URI 按 sha256 key 匹配，无路径但有文本可直接显示），返回回列表；503 `Session assets are off` 明确提示服务端未开启 `session_asset`，失败可重试；`session.asset.*` 与 revert 事件刷新当前分类 |
| 服务端管理 | `SettingsScreen.kt` + `ServerManagementDialogs.kt` | 设置页提供 MCP 服务器（列表/连接/断开/添加/删除）、插件（列表/检查更新/按 package target 更新）、技能（列表/查看 SKILL.md）、已保存权限（列表/编辑/删除，按当前会话目录 location 查询） |
| 会话列表搜索/分页/归档 | `SessionsScreen.kt` + `AppModel` | `search/archived/cursor` 走服务端（输入 260ms 防抖）；分页只做懒加载：滑到旧端（顶部）自动用游标取上一页，不显示「加载更早」按钮/底部空占位；刷新/过滤变化丢弃旧分页；归档/恢复后重新拉列表；「显示已归档 / 导入 / 统计」始终在「⋯」菜单里，宽屏也不丢 |
| 压缩状态隔离 | `AppModel.compactSession/openSession` | 压缩状态条/运行状态只在所属会话显示；切换或关闭会话时清空 `statusNotice/statusLine/流式状态`，压缩请求返回后若已切走也丢弃结果，不会显示到另一个对话；压缩中/压缩完成既不弹顶部 `statusNotice` 卡片（仅失败时提示），也不占用「思考中」状态行（`session.compaction.*` 不写 `statusLine/sending`，避免跨会话残留），结果由消息里的上下文压缩产物卡片展示 |
| 临时 / 无项目会话 | `NewSessionDialog.kt` + `AppModel.createScratchSession` | 服务端 flags 的 `no_project` 为真时，新建会话弹窗显示「临时（无项目）」胶囊；先 `POST /api/experimental/location/scratch` 拿持久 scratch 目录，再用它创建会话 |
| Git 本地 / 远端 | `GitScreen.kt` + `AppModel.loadGit` + `LocalGit.kt` | 本机保留独立完整的 LocalGit：变更、历史（Canvas 车道图、分支筛选、提交文件与 diff）、分支标签三段；远端只走官方 `/api/vcs`：工作区 / 上一次提交（`context=3`、工作区 `untracked=files`、committed `base=HEAD~1`）并显示 `/api/vcs/branch` 分支条。VCS 读取并发执行且不自动重试；5xx/4xx/网络错误如实显示在 Git 页，不再静默成空列表或回退旧请求参数 |
| 表单增强 | `ChatScreen.kt FormDialog` + `Models.kt` | 按官方 `Form` 语义求值：`when` 条件只引用前面字段、未回答视为不满足；`hidden` 字段不展示但把默认值带入答案；`external` 字段展示链接并可打开（提交需确认）；字符串支持 `format` 键盘；必填 / 数字校验；取消时填可选原因并调 `session.form.cancel?message` |
| 后台任务 / 自动化 | `ServerManagementDialogs.kt JobsDialog/AutomationsDialog` + `AppModel` | 后台任务显示 `/api/experimental/job` 状态、进度、阶段/ETA，可取消运行中任务，并用 `experimental.job.updated` 增量合并；自动化支持 `/api/experimental/automation` 列表、创建（at/every/cron + prompt/shell/code）、暂停/恢复/立即运行/删除（删除有确认，创建需当前会话归属） |
| Context 原文懒加载 | `AppModel.loadContextRawMessage` + `SessionCacheScreen.kt` | `/context/raw?includePrompt=true` 已含 system/tools 原文；`message`/`part`/`compaction` 片段展开时按 `ref.messageID` 懒加载 `/api/session/:id/message/:id` 并按 part 过滤渲染，结果按会话 + ref 缓存，失败可重试 |
| 文件列表图标 | `FileTypeIcon.kt` + `FilesScreen.kt` | 按扩展名使用 Miuix 可变符号图标（Apache-2.0，已逐图标目视核对）：图像/音频/视频/Markdown（Book）/PDF/Word/表格/演示/压缩包/代码/HTML/字体/APK/文本/未知文件，每种配浅底圆角块与类型色（深色背景提亮 34%）；文件夹用主题色 Folder；不加载图片缩略图 |
| 音频预览可视化 | `AudioVisual.kt` + `Components.MediaPreview` | 音频/视频预览一律禁止自动播放（进入预览、旋转或界面重组都保持暂停在起点，只有点播放按钮才播）；去掉音频卡片内重复文件名头，上来直接是波形 + Mel 频谱（mel bins 跟随 NFFT 分档：256/512/1024/2048/4096 → 40/80/160/320/320；Hann 窗、radix-2 FFT 预计算旋转因子/位反转、帧间多核并行；三角滤波器按 FFT bin 坐标积分采样并在线性插值功率谱上取归一化权重，避免 8k 下窄带权重为 0 出现黑线；渲染时纵向在相邻 mel bin 间线性插值，减少 400+px 高度下的分档感；按源采样率自适应 2^n NFFT/HOP：32k-48k 用 2048/256、16k-31.999k 用 1024/256、8k-15.999k 用 512/128；经 8k/16k/24k/32k/44.1k/48k 重采样语音看频谱图对比选定：24k 下 512 频点太粗保留 1024/256，32k-48k 用 2048/256 时间帧更密且保持 2048 窗清晰度）；按源采样率最高 48kHz 解码分析（不再先降到 16k），位图 2048×512；竖屏图高 220dp；横屏时音频页隐藏顶栏：左侧只有频谱/波形并吃满整个高度，右侧 168dp 从上到下依次是返回/横屏/分享三个圆形按钮（固定顶部）、播放/时间卡（播放按钮/左右时间，左右时间各占一半、按钮固定在中线不随时间字宽移动）、窗口选项卡（第一行全宽「全部」，下面 20秒/10秒、5秒/2秒 两行各二分之一宽，再滑块）、参数卡，最下是文件名、文件信息（播放卡与文件名/文件类型信息块上下对调）；播完自动停在起点（时间/竖线归零，按钮回到播放态，再点可从 0 重播）；播放竖线改为纯帧间隔单调匀速推进（只在开始/暂停/seek/长帧中断时读取播放器位置，不再每帧读取 currentPosition 也不做周期性纠偏）并放在独立 graphicsLayer，静态位图缓存为独立层不随竖线重绘，时间文字单独小 composable 只刷新自己，避免整卡重组与卡帧；点按/拖动波形或频谱按当前显示窗口换算时间 scrubbing；窗口取 min(选项秒数, 全曲时长)，窗口滚动滑块为自定义 `WindowScrollSlider`：轨道全长代表整段音频，滑块长度 = 当前窗口占全长比例（10s 音频选 2s 滑块占 1/5，位置按 `scroll*(1-visible)` 移动），只滚动观察窗口不改播放进度；全部/音频短于等于窗口时滑块占满且灰色禁用；加载时显示「正在分析波形与频谱…」；横屏右侧顺序：返回/横屏/分享按钮（顶部）、播放/时间卡、窗口选项卡、参数卡、文件名/文件类型信息（底部）；参数卡片默认常驻并从页面打开就占位显示（解码完成前半透明禁用，避免加载完成后弹出导致高度变化），五行依次为 NFFT（256/512/1024/2048/4096）、HOP 相对 NFFT 的 hop 比例（50%/75%/87.5%/93.75%，即 HOP=NFFT/2,/4,/8,/16）、Bin（40/80/160/320）、模式（Mel/线性；线性直接用 FFT 原生 bin 并自动检测有效带宽，0..cutoff 均匀铺满整个频谱高度，纵向双线性插值，Bin 行变淡禁用）、恢复默认；每行用 Miuix 风格分段选择 Sub（选中块像滑块平移），不做展开/收起；横屏右侧整体压缩卡片内边距、行高和间距，窗口选项也改为单行 Sub，控件超高时仍可滚动兜底；参数按源采样率分别持久化到 SharedPreferences `audio_sub_*_$sampleRate`，改某个采样率不会影响其它采样率 |
| 预览临时横屏 | `PreviewPage` + `AppModel.previewLandscape` | 预览页头部增加临时横屏按钮（Remembered 持久化开关 `preview_landscape`）：只在 Compose 内把整页内容旋转 90° 并交换宽高进入横屏布局，Activity 保持竖屏、不重建不闪动；实际屏幕方向变化也不闪（manifest configChanges 保留）；返回直接回到正常的竖屏页面；预览页头按钮统一 40dp 圆形；物理横屏时禁用/隐藏旋转按钮且始终只走横屏布局（不会反转到竖屏），但保留旋转设置记忆，切回竖屏后旋转按钮恢复并沿用记忆状态；旋转后只给右侧分享/导出按钮额外加物理 R 角安全边距，返回按钮保持普通边距与标题栏对齐 |
| 四角圆形按钮 | `ChatScreen.kt` + `SessionsScreen.kt` | 聊天页左上返回/右上会话媒体/左下加号/右下发送或停止统一 40dp 圆形、圆角 20dp、图标 20dp、左右边距 6dp；右下保留变色/变内容；会话列表顶栏圆形按钮同规格（普通 surfaceContainerHigh + onSurface，新建会话用主题色）；列表底部服务器栏左右各 16dp 安全 padding、右下 Link 圆形服务器按钮 40dp；完整服务器胶囊手机最多 2 个、宽屏最多 3 个、平板最多 4 个且受实际宽度约束；放不下的服务器显示为极简短胶囊（只显示主机尾数数字，永远不带图标），排在完整胶囊与右侧按钮之间；完整胶囊拥挤时先隐藏来源图标把宽度让给名字，宽度计算扣除左右 pad、间距和圆形按钮 |
| 文件/资产预览只此一份 | `FilePreview.kt` + `PreviewActivity` + `AppModel.openPreviewTarget` + `ImageViewer.kt` + `MediaPanel.kt` | 文件页、媒体页点击条目、聊天里 Markdown 文件/媒体链接都打开独立 `PreviewActivity`（系统 Activity 打开/退出转场，系统返回手势有预测性动画；底层列表保留目录/滚动位置）；`PreviewActivity` 带 `activePreviewToken`，旧预览页晚销毁不会 `closeFile` 清掉新预览；加载中明确显示「正在下载/读取 …」转圈，完成后再落预览，不再出现空白「未选择要预览的内容」；全部经 `PreviewTarget` → `openPreview` 统一读字节（会话资产 blobID 优先失败回退路径，旧消息无 blob/path 时从单条消息原文的 data: URI 按 sha256 key 匹配，无路径文本兜底），再渲染 `FilePreviewContent`（独立预览页用 `PreviewPage`）；加载中有标题，失败有明确错误 + 重试。查看器：图片 Telephoto 双指缩放/双击 + 全屏查看器的分享、保存相册（Android 10+ MediaStore）、尺寸信息；视频/音频用 Media3 ExoPlayer（缓冲、拖动、播放/暂停、进度/错误回传）；文本/代码有行号、换行切换、可选中和复制；PDF 惰性逐页渲染；头部统一提供复制/保存/分享，不重复写第二份预览 |
| 会话文件目录记忆 | `AppModel.sessionFsDir/rememberSessionFsDir` + `FilesActivity` + `FilesScreen` | 从会话进入文件页首次默认 `session.directory`；之后按会话记住上次浏览目录（SharedPreferences 持久化，切会话各用各的），离开预览/返回再打开该会话文件回到上次目录；外层「文件」入口仍默认 home |
| Markdown 渲染 | `Markdown.kt` + `AppModel.pathExists` | 表格网格线只有一套 1dp（每格各画 0.5dp 会叠成粗细不齐的接缝）；代码块右上角有复制；独占一行的 `![alt](src)` 渲染成图片卡片，点击全屏缩放。路径识别对齐官方：① 显式 `[label](href)` / `![alt](href)` 的 href 按链接处理（`#`/mailto/tel/URL 除外，UNC 拒绝，`file://`、相对、绝对、`~/`、盘符都进文件预览）；② 行内代码先按官方 `reads_as_path` 形状判断（无外层空格/特殊代码字符/URL scheme，根路径或常见文件名或含 `.` `/` `\` + ASCII 字母），再异步调 `AppModel.pathExists`（列父目录校验存在性，命中缓存 60s、未命中 5s）确认存在后才变成可点击链接；③ 普通正文不再把所有裸路径变成链接，只把经存在性校验、扩展名在官方白名单（图片 png/jpeg/jpg/gif/webp/svg/avif/bmp/ico、视频 mp4/m4v/mov/webm/ogv、音频 mp3/wav/ogg/opus/m4a/aac/flac）里的媒体路径做成链接，独占一行的媒体路径经存在性校验后渲染成媒体卡片（如 `.opus` 音频卡片 → 音频播放器）；`text/plain`、`and/or`、`文本/文本` 等不会被误判，URL/邮箱不误识别，支持 `#L12`/`:12` 等行号后缀清理；点击经 `resolveFileRef` 解析后：文件打开统一 `PreviewActivity`，文件夹（`AppModel.resolveFsPathInfo` 判定 `isDirectory`）直接用 `FilesActivity` 打开该目录并记住为会话路径，不再报“无法读取文件夹”；使用 Compose `LinkAnnotation.Clickable`，保留长按选择/复制 |
| Go 额度 | `GoUsageCard.kt` + `AppModel.loadGoUsage` | 只在 `providerID == "opencode-go"` 时显示：设置页在模型/模式卡片下、对话 `/usage`、以及命中率右侧的消费胶囊（Go 会话 cost=0 时改用本月额度百分比）；Credential 只在内存里用于读 Console 每日用量，不持久化 |
| 页面导航 | `AppRoot.kt` + `ChatActivity/FilesActivity/TerminalActivity/SettingsActivity/CacheActivity` | 会话、文件、终端、设置、命中率都是独立 Activity，返回走系统 Activity 级预测式转场；手机无底栏，统一从会话列表右上角「⋯」进入；`AppModelStore` 让这些 Activity 共用同一份 `AppModel` |
| 平板模式 | `AppRoot.MainScreen` + `AppModel.tabletMode/sidebarCollapsed` | 设置手动开启（默认关）；关闭时横屏也是手机布局；展开侧栏 = 列表 + 内嵌聊天双栏，收起 = rail + 完整手机版（会话走独立 Activity）；窄列按实际宽度把顶栏按钮逐级收进「⋯」，自动隐藏命中率/菜单 |
| 目标 /goal | `AppModel.goal*` + `FloatingShells.GoalPill/FloatingGoal` | 状态取 `opencode.goal` RPC 和 `rpc.opencode.goal.changed`；active/paused/complete 都要显示气泡，暂停/完成也要能点开恢复或清除 |
| 聊天胶囊 | `ChatScreen.kt` | 小/中/大 = 2/4/6 行（正文 14.5sp、标题 16sp、角标 14sp 且高度占满一行 21dp，均由 `AndrocTextSize` 变量控制）；严格贪吃蛇按行填满（末尾不足一列留空）；正文单独占一行、前后断开卡片行流；卡片高度按档位固定，横线不等内容就先画；图标在第一行左侧、命中率色点挂在图标右下角。圆角统一 Miuix Card 默认 16dp，卡片内左右 13dp、列表左右 12dp；「无」档把整段摊平成行，工具/思考按名称计数、跨 run 合并成一行（始终显示 ×N），不会先出两行再并成一行。点开后的详情统一取 `AndrocTextSize` 变量，Git diff/编辑/Write/思考等正文放大并自动换行（输入框底下状态栏因空间不足保持小字） |
| shell 后台状态 | `ChatCapsules.kt` + `ChatDetails.kt` + `AppModel.watchBackgroundShell/backgroundShellStates` + `OcClient.shellInfo` | 前台运行中的 shell 胶囊右下角显示主题色「正在运行」，点击弹确认框「置于后台」；被移到后台（确认后手动、Pending 自动、模型 `background=true`、超时转后台）后同一角标显示黄色「后台运行」，运行结束显示绿色「后台完成」。按 `metadata.shellID` 跟踪 `/api/shell/:id` 与 `/api/shell/:id/output`，并解析服务端 synthetic 完成通知（`metadata.source=shell`，含最终结果文本）回填；即使 shell 已因保留上限 404 也能切到完成并更新真实输出，聊天胶囊/详情不把工具结果里的「Command moved to the background…」当输出；切换会话/关闭/断开时停止轮询，重进会重新接上 |
| shell 后台胶囊浮窗 | `FloatingShells.kt` + `AppModel.refreshShells` | 只显示当前会话且仍在运行的后台 shell；单任务显示命令与时长，多任务显示数量；展开卡片直接铺开所有 shell 的真实尾部输出并可停止 |
| 用户消息 | `ChatMessages.kt` | 所有显示档位下样式完全一致（不随小/中/大/无变化）：主题色实心气泡 + `onPrimary` 文字；窄屏占满整行，宽屏（>600dp）封顶 600dp 后靠右 |
| 子代理任务 | `ChatScreen.kt` + `AppModel.subagentSession` + `SubagentActivity` | `task` / `subagent` / `agent` 派生的子会话不进会话列表（按 `parentID` 过滤）；会话内显示整宽任务卡，点开是只读页（默认小档、无输入框、不能选模型/模式）；定位子会话：工具输出里的 `ses_` id → 父会话 + 标题 |
| 活跃宽限 | `AppModel.isHot` + `SessionsScreen` | 结束 24 小时内仍算「活跃」：分组、排序、行高亮都用同一套判断，不会一结束就掉下去、也不会因为另一个会话停止而互换位置；页面每 15s 刷新一次 |
| 回退 | `AppModel.revertTo/clearRevert/commitRevert` | 和官方一致：只 stage，消息从边界起隐藏、文本回填输入框、可撤销；发送新消息/切模型/切 Agent 时才 commit（永久删除） |

## OpenCode API 覆盖（对齐 v2.6.5）

- `opencode.version` 固定 `2.6.7`（构建时由 `scripts/fetch-opencode.py` 按此下载官方 arm64 运行时）；参考子模块 `reference/opencode` 用于查阅上游协议，当前固定在 `v2.6.4`。
- v2.6.3 新增接口均已进 `OcClient`：`session.asset`、`location.scratch`、`automation.update`、
  `generate.speech`、`generate.transcription`；2.6.4/2.6.5 保持接口兼容。
- 同时补齐了 v2.5 时代就已有但移动端没封装的接口：会话分页/过滤、单条消息与活跃上下文、
  上下文 usage/raw 参数（`topItems`、`includeText`、`includePrompt=true`）、diff 回合范围、
  统计时间范围、消息 type 过滤、session inbox 投递方式、permission saved/session 接口、
  表单 create/get/cancel、配置 shells/update/flags、provider/agent 单个查询、skills、
  MCP、plugins、websearch、credentials、integrations external/command、VCS branches/diff context、
  PTY location 参数与 persistent PTY、Blob/Media、Job、Voice 等。
- 已有移动端 UI 的 v2.6.3+ 能力：会话媒体/资产（`MediaPanel`）、无项目 scratch 会话
  （`NewSessionDialog`，受 `no_project` flag 控制）、持久终端（`TerminalScreen`，只走官方持久终端 API）、
  MCP / 插件 / 技能 / 已保存权限、后台 Job 进度与取消、自动化管理、服务端搜索/分页/归档、
  表单条件/隐藏/外部链接/取消原因、Context 原文消息懒加载。
- 桌面/实验性面（artifacts、machines、space、worktree、browser-tunnel、debug 等）没有移动端入口，
  不强行加入 UI；需要时按官方协议继续在 `OcClient` 补薄封装即可。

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
- 悬浮球在最后一个 Activity 停下时立即显示、回到前台立即隐藏（自己的 started 计数，
  不走 `ProcessLifecycleOwner` 的 700ms 延迟）；图标是桌面图标的极简单色抽象，
  没有状态点/文字，只有背景色、线条色和三档透明度可调，可拖动并记忆位置，限定安全区。
  位置按「可达区（屏幕去掉底栏和四周留白）内的相对坐标」记忆，留白按屏幕比例计算，
  横竖屏两个矩形保持同一比例：旋转后最右侧仍在最右侧，DisplayManager 尺寸变化时立即重映射，
  来回旋转也不会漂移。

### 顶栏与列表

- 会话列表顶栏所有按钮（含排序）统一 40dp、右对齐；按列表实测宽度
  350 / 300 / 250 / 200 / 150 / 100dp 分档，放不下的从左侧收进「⋯」，外面已显示的不重复。
- 极窄时才只留排序 +「⋯」或仅「⋯」。
- 会话标题显示「项目名 · 会话名」，项目名取 `session.directory` 最后一段。

### 新建文件夹

- 新建会话对话框：底部操作行左侧是「新建文件夹」，右侧是「新建会话」（相当于确认，
  不再单独放「取消」；返回键/点外面即可关闭），窄屏时中间提示「会话将在此目录运行」自动让位；
  点「新建文件夹」后整行变成 输入框 + 创建 / 取消，取消恢复，卡片高度不变。
- 横竖屏是同一套上下结构：横屏时列表高度按屏幕收缩、目录行行距压紧；竖屏列表固定 360dp。
- 文件页：路径与快捷目录之间常驻一行，右侧「新建文件夹」标准 Miuix 按钮（48dp 高）；点开原地变
  同高圆角输入框 + 创建 / 取消，按钮间距 12dp，行高固定 56dp；预览页/连接错误条等相邻圆角按钮也统一保留间距。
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
