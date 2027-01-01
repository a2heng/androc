## 1.0.1 - 2027-01-01

- 运行时与构建：移除 proot 回退，统一由 `libsyscall_shim.so`（seccomp-BPF + SIGSYS）启动 Alpine musl rootfs；修复路径翻译、`openat2`、`readlinkat`/`getcwd` NUL、`MAX_BIND` 重执行、guest uid 写入；修复长 AF_UNIX socket 路径截断导致 `opencode-pty` ENOENT/终端 503，并在启动时预建终端状态目录；修复 aarch64 `accept(202)` 转 `accept4(242)` 解决 Gradle/JVM `Operation not permitted`，`android-build` 的 `build.sh` 注入 `LD_PRELOAD` 与 `JAVA_TOOL_OPTIONS=-Djdk.lang.Process.launchMechanism=FORK` 后 Gradle 构建恢复可用。
- 构建与发布：CI/release 不再在编译时重建任何 pack，统一按 `toolpacks.version` + `toolpacks.sha256` 拉取预构建 `toolpacks-1-0`（含 opencode 本体与各环境包）；arm64 Action 全量构建实测 7m08s；Gradle seed 使用 pack 内 Gradle 9.9.1；`grep`/`glob` 工具优先原生 musl `rg`；toolpacks 自动检测 opencode 更新并回写版本与校验和；launcher 图标版本随 tag 自动生成；自更新下载校验 GitHub 提供的 APK SHA-256；清理旧下载/发布脚本与历史 CI 产物。
- 调试隔离：`DebugApi`/`AutomationServer`/`DebugState` 只存在于 debug source set；release/localRelease 不包含调试接口，也不监听 42010/42100。
- 界面与文件：马赛克卡片柔光与百分比/Shell 角标收敛，更小档图标与命中率顶部水平居中成组；新建会话胶囊去重；详情卡与悬浮卡底部状态；文件页单行 Miuix 图标工具栏、上一级细箭头、上传/下载；弹窗按 IME 高度收缩；Markdown 链接走内置浏览器；思考详情统一使用 `MemoryFunction` 图标。
- Git 与详情卡：diff 行号精简为单列并收紧弹层/补丁行左右内边距；提交详情使用 `git show --format=` 去掉 commit 头与说明，修复 diff 第 1 行前出现伪上下文/行号的问题；修复长会话底部卡片条被父宽度压缩导致不显示的问题（马赛克条改为不限宽布局）。
- 技能与运维：无线 ADB 连接脚本固定 `ADB_MDNS=0`，优先 `127.0.0.1:<port>`，带真实 shell 健康检查、脏 server 清理、mDNS/端口扫描与自动保持亮屏；技能 description 精简为英文，同步 Gradle/JDK/FORK 与工具实测到 Skill、AGENTS 和文档。
- 发版前检查：版本号 1.0.1（versionCode 10001），`opencode.version` 为 2.7.0。
