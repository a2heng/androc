## 0.7.9 - 2026-12-03

- **登录页大改版：** 按连接来源分标签页 —— `ui` 是「局域网 / 远程」，`oc` / `apk` 多一个「本机」；切换标签不丢已填地址，最近连接按来源分开展示，点一下就能重连。
- **远程配对：** 支持官方 `opencode pair` 的配对链接和二维码。扫码用 CameraX + ZXing 在本地解码，也可以直接粘贴；兑换出的 30 天会话令牌当作密码保存，二维码里的多个地址会逐个尝试，过期/已用会明确提示。仍然保留「域名 + 密码」的手动入口。
- **COUI 同步到 alpha25：** 新的胶囊分段选择器、加载弹窗、悬浮输入栏、扫码/链接/云/相机图标，以及 0.0.1-alpha12 之后的色板（页面底色、卡片半透明、容器分层）。
- **OpenCode：** 内置运行时升到 2.4.4。
- **依赖升级：** AGP 9.5.3、Kotlin 2.5.0、Compose BOM 2026.12.00、CameraX 1.7.0、OkHttp 5.5.1、kotlinx-serialization 1.13.0、Telephoto 1.0.0-alpha02、termlib 0.3.16、zxing 3.5.4、xz 1.12、commons-compress 1.28.0、zstd-jni 1.6.0-1、Gradle 9.9.1；compileSdk 升到 37.1，构建优先走大陆 Maven 镜像。
- **CI：** 保留 `bump-opencode`（每天检查 opencode 新版本）；不再使用额外的自动依赖升级。
