## 1.0.1 - 2027-01-01

- 运行时：移除 proot 回退，本机统一由 `libsyscall_shim.so`（seccomp-BPF + SIGSYS）启动 Alpine musl rootfs；修复路径翻译、`openat2`、`readlinkat`/`getcwd` NUL、`MAX_BIND` 重执行与 guest uid 写入；修复长 AF_UNIX socket 路径被截断导致 `opencode-pty` 报 ENOENT/终端 503，并在启动时预建终端状态目录。
- 构建与工具链：CI/release 不再在编译时重建 pack，统一按 `toolpacks.version` + `toolpacks.sha256` 拉取预构建 `toolpacks-1-0`（opencode、runtime rootfs、android pack、oc-tools、gradle-deps、sdk-meta）；arm64 Action 全量构建实测 7m08s；修复 Gradle seed 使用 pack 内 Gradle 9.9.1；`grep`/`glob` 优先调用原生 musl `rg`。
- 调试隔离：`DebugApi`/`AutomationServer`/`DebugState` 只存在于 debug source set；release/localRelease 不包含调试接口，也不监听 42010/42100。
- 界面与文件：马赛克卡片柔光与百分比/Shell 角标收敛；新建会话胶囊去重；详情卡与悬浮卡底部状态；文件页单行 Miuix 图标工具栏、上一级细箭头、上传/下载；弹窗按 IME 高度收缩；Markdown 链接走内置浏览器。
- 技能与运维：无线 ADB 连接脚本固定 `ADB_MDNS=0`，优先 `127.0.0.1:<port>`，带真实 shell 健康检查、脏 server 清理、mDNS/端口扫描与自动保持亮屏；技能 description 精简为英文并同步工具实测与文档。
- 发布与更新：launcher 图标内的版本号随发版 tag 自动生成；Release 支持覆盖同 tag 资产；自更新下载校验 GitHub 提供的 APK SHA-256；CI 清理旧脚本并把 toolpacks/opencode 版本同步自动化。
- 运行时与构建：修复 aarch64 上 musl `accept`/`accept4(flags=0)` 走老号 `accept(202)` 被 Android seccomp 拒绝导致 Gradle/JVM 服务端 `Operation not permitted`；`android-build` 的 `build.sh` 增加 `JAVA_TOOL_OPTIONS=-Djdk.lang.Process.launchMechanism=FORK` 规避 JDK spawn helper 崩溃，实测 Gradle 构建恢复可用。
- 界面：更小档马赛克卡片的图标与命中率改为顶部水平居中成组排列；思考详情/缩略图统一使用 MemoryFunction 图标并保持 icon 在「思考」标题前。
- Git diff：行号精简为单列（新增/上下文用新行号、删除用旧行号），并收紧弹出层与补丁行左右内边距，给代码正文留更多宽度。
- Git diff：提交详情使用 `git show --format=` 去掉 commit 头与提交说明，修复 diff 第 1 行前出现 6~7 行伪上下文/行号的问题；同时修复会话很长时底部卡片条被父宽度压缩导致不显示的问题（马赛克条改为不限宽布局）。
- 发版前检查：版本号 1.0.1（versionCode 10001），`opencode.version` 为 2.7.0。
