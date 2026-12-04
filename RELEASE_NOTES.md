## 0.8.2 - 2026-12-05

- 修复 OC / APK 版 `webfetch`、`curl`、`git` 等访问任意域名失败：proot 运行时接入 `LocalNetworkProxy`，由 App 进程通过 Android netd 解析 DNS（模型域名仍走 hosts 固定）。
- 其余内容同 0.8.1。
