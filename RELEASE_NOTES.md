## 1.0.0 - 2027-01-01

- 运行时：移除 proot 回退，本机统一由 `libsyscall_shim.so`（seccomp-BPF + SIGSYS）启动 Alpine musl rootfs；修复路径翻译、`openat2`、`readlinkat`/`getcwd` NUL、`MAX_BIND` 重执行与 guest uid 写入；修复长 AF_UNIX socket 路径被截断导致 `opencode-pty` 报 ENOENT/终端 503，并在启动时预建终端状态目录。
- 构建与工具链：CI/release 不再在编译时重建 pack，统一按 `toolpacks.version` + `toolpacks.sha256` 拉取预构建 `toolpacks-1-0`（opencode、runtime rootfs、android pack、oc-tools、gradle-deps、sdk-meta）；arm64 Action 全量构建实测 7m08s；修复 Gradle seed 使用 pack 内 Gradle 9.9.1；`grep`/`glob` 优先调用原生 musl `rg`。
- 调试隔离：`DebugApi`/`AutomationServer`/`DebugState` 只存在于 debug source set；release/localRelease 不包含调试接口，也不监听 42010/42100。
- 界面与文件：马赛克卡片柔光与百分比/Shell 角标收敛；新建会话胶囊去重；详情卡与悬浮卡底部状态；文件页单行 Miuix 图标工具栏、上一级细箭头、上传/下载；弹窗按 IME 高度收缩；Markdown 链接走内置浏览器。
- 技能与运维：无线 ADB 连接脚本固定 `ADB_MDNS=0`，优先 `127.0.0.1:<port>`，带真实 shell 健康检查、脏 server 清理、mDNS/端口扫描与自动保持亮屏；技能 description 精简为英文并同步工具实测与文档。
- 发布与更新：launcher 图标内的版本号随发版 tag 自动生成；Release 支持覆盖同 tag 资产；自更新下载校验 GitHub 提供的 APK SHA-256；CI 清理旧脚本并把 toolpacks/opencode 版本同步自动化。
- 发版前检查：版本号 1.0.0（versionCode 10000），`opencode.version` 为 2.7.0。
