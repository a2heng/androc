## 0.9.6 - 2026-12-25

- 修复本机 OpenCode 卡在「正在启动」：在 Kirin 960 / 内核 4.9 等旧设备上，opencode 2.6.7 的 fff 文件索引库首次初始化会死锁、整个服务不再响应；启动环境变量固定 `OPENCODE_DISABLE_FFF=1` 绕开。
- 修复锁屏/后台拉起本地服务时闪退：`ForegroundServiceStartNotAllowedException` 不再让进程崩溃，改为记录待启动并在回到前台后自动补启动（会话页、主界面 `onResume` 与启动健康检查都会重试）。
- 首次启动解压提速：整包共用 256 KB 读缓冲、路径安全校验改为纯词法检查，去掉每个条目的 `canonicalPath`；输入缓冲提升到 256 KB。
- 启动更稳：hosts 固定项解析加 24 小时缓存和 800 ms 超时，弱网或离线时不再阻塞 opencode 启动。
- 发版前检查：`opencode.version` 为最新稳定版 2.6.7（`check-opencode-latest.py --strict` 通过）；版本号 0.9.6（versionCode 27）。