## 0.8.4 - 2026-12-05

- 修复快速返回再打开会话（A→A / A→B）时会话被旧 Activity 清空、页面空白或不打开的问题；会话列表点击改为直接创建 Activity。
- 修复工具表单弹窗（Form）因嵌套滚动导致的闪退。
- 修复本地 OpenCode 发消息后停在第一条、重新进入才更新：兼容本地事件名并自动补拉最新一页。
- 聊天底部「Git / 文件 / 终端」改为独立 Activity，与外部入口一致；Git 页会自动加载当前目录状态。
- 文件页重排为三级：快捷目录胶囊 / 新建文件夹 / 文件标题 +「上一级」胶囊 + 可点击路径面包屑；外部打开默认 Home，会话内打开默认会话目录；每行支持重命名。
- 文件预览扩展：PDF、ZIP/JAR/Office/EPUB、APK 信息、字体、HTML/SVG、JSON 格式化、二进制十六进制；原有图片/音视频/文本/Markdown 保留。
- 修复设置 / 文件 / 终端页在浅色主题下状态栏区域变黑。
- APK 版按「UI + OC + Runtime + Android 编译环境」打包：除 JDK/SDK/Gradle 外，同样带 OC 工具层（rg/fd/jq/gcc/make/cmake 等）。
- 新增 `/opt/androc/bin` 扩展工具目录（PATH 最前）；内置 Android 友好的 `top`，并提供 `tool-maker` Skill 用于按需创建 Python/shell 工具及其 Skill。
- 内置 OpenCode 更新到 2.4.5。
- OC 运行环境扩充 rg、fd、jq、yq、fzf、bat、shellcheck、gcc/g++、make、cmake、ninja、zip、rsync、openssl、git-lfs 等工具，统一 `/opt/androc/env.sh` 与路径。
- APK 版内置 Gradle 依赖缓存，首次即可离线编译最小 Android 项目；运行时补齐 SDK 元数据。
