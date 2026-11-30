# 内置技能（oc 包）

`oc` flavor 只内置 `skill-installer`：从 git、zip 或本地目录安装/列出/删除技能。

Android 工具链相关的 20 个 `android-*` 技能**不在 oc 包**，它们随 `apk`
flavor 的 `assets/android/pack.tar.zst` 分发，首次启动由 `AndroidAssets`
复制到：

```text
~/.config/opencode/skills/
~/.config/opencode-android/skills/
```

更新 APK 后请新建会话（或重启服务端），让 OpenCode 重新发现它们。
