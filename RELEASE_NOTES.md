## 0.9.6 - 2026-12-31

- 本地发行构建：新增 `localRelease` 与 `scripts/build-ui.sh`，本地默认只构建 release 压缩的 UI 调试包（`com.a2heng.androc.ui.debug`），体积与正式 release 相当并与正式版共存；更新 AGENTS 与构建文档。
- 启动图标：黑灰底的手机上半部分特写，屏幕内显示伪代码文本（`author = a2heng`、`core = opencode`、`os = android`）；debug 只把代码文字改成红色系，其余与普通版一致；修复图标按 Android adaptive icon 中央 72dp 可见区适配后的显示比例。
- 聊天显示与卡片：新增「更小」无缝马赛克档位（直角方块、0 间距、光影棱边）；所有档位统一非胶囊卡片样式与转圈动画；详情卡片共用统一骨架与固定高度，底部增加一行全部卡片的马赛克条并始终居中显示当前卡片；左右滑动切换全部卡片并使用贝塞尔曲线小位移+淡入淡出；压缩正文统一 Markdown 样式。
- 文件与预览：文件列表第二行只显示体积与修改时间（目录显示「文件夹」），通过 Range 0-0 懒加载元数据；文件页/@ 文件引用/新会话列表字号调大；增加目录列表 30 秒缓存；最近下载显示完成时间；APK 取消下载的错误文字移到按钮下方避免高度跳动；APK 预览支持本地下载文件打开。
- 性能与输入法：Markdown 路径链接并行校验并优先直接探测文件，避免扫描父目录与重复请求；打开卡片/对话框、点击「显示」、切 Activity、下滑时同时清理输入焦点并收键盘，避免键盘上下跳动；统一全应用加载转圈（`AppSpinner()` / `AppProgressRing()`，18dp、2dp 线宽）。
- 运行时：彻底移除 proot 回退，本机统一由 `libsyscall_shim.so` 启动 Alpine musl rootfs；修复 bind/rootfs 路径映射、`openat2`、`readlinkat`/`getcwd` NUL 结尾与 `MAX_BIND` 重执行参数截断，修复首页/File 的 `Location not found` 和项目路径拼进垃圾后缀问题；修复 guest uid passwd 写入。
- 调试接口：`DebugApi`/`AutomationServer`/`DebugState` 只编译进 debug source set，release/localRelease 完全不包含且无 42010/42100 监听；debug 下提供 `/state`、`/sessions`、`/sessions/<id>/messages`、`/conversations`、`/view`、`/screenshot`、`/api/...` 代理、`/git`、`/shell`，不再依赖截图看界面。
- 界面修复：马赛克右下角只保留 shell 运行状态（主题色=正在运行、黄=后台运行、绿=后台完成）；修复右上角百分比被裁剪；工作态改为整卡慢速柔光无圆形边界；新建会话胶囊按本地 `workspace`/远端 `~`/当前任务去重；详情卡底部马赛克条补齐；Markdown 链接统一走内置浏览器；键盘弹出时弹窗按 IME 高度收缩保留底部按钮。
- 文件页：工具栏改为单行 Miuix 图标（上一级、新建文件夹、逆序、上传、下载、刷新）；支持从手机选择文件上传到当前本地/远端目录，下载保留最近下载弹层。
- 工具与文档：固化 Miuix SVG 图标预览脚本 `scripts/render-miuix-icons.py` 与无线 ADB 发现脚本 `scripts/wifi-adb.sh`；更新 docs/AGENTS/Skills 的 syscall-shim 路径、工具实测与精简英文描述；修复 `build.sh` 管道退出码。
- 运行时：修复 syscall-shim 将过长的 AF_UNIX socket 路径截断到 108 字节导致 opencode-pty 绑定后 fchmodat 报 ENOENT、创建终端返回 HTTP 503 的问题；超长路径改用 `/proc/self/fd/<dirfd>/<basename>` 绑定，真实文件仍落在原目录。
- 构建/工具链：CI 与 release 不再在编译时重建任何 pack，统一通过 `scripts/fetch-toolpacks.py` 按 `toolpacks.version` + `toolpacks.sha256` 拉取 `toolpacks-1-0` 预构建资产（opencode 本体、runtime rootfs、android pack、oc-tools、gradle-deps、sdk-meta）；arm64 Action 全量构建实测 7m08s；修复 Gradle seed 脚本使用 pack 内 Gradle 9.9.1；grep/glob 工具优先使用原生 musl rg；启动时预建持久终端状态目录修复终端 503 ENOENT。
- 发版前检查：版本号 0.9.6（versionCode 27），`opencode.version` 为 2.7.0。
