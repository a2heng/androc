## 0.7.6 - 2026-11-30

- **本地打包链路：** 新增 `scripts/build-android-pack.py`、`scripts/build-runtime-pack.py`、`scripts/build-all-packs.sh`、`scripts/publish-packs.sh`，用 `qemu-user + chroot` 在 x86_64 主机本地构建 ARM64 工具链/运行时包；输入版本钉在 `packs/android/manifest.json`、`packs/runtime/manifest.json`。
- **包来源切换：** `fetch-android-pack.py` / `fetch-runtime.py` 改为从 androc release 下载 `android-{ver}/pack.tar.zst`、`runtime-{ver}/rootfs.tar.zst` 并校验 sha256；CI 不再依赖旧 market，发布前需先上传 pack 资产。
- **Android 工具链更新：** `android-3-0`（Alpine 3.24.4、JDK 21.0.13.1、Node 24、Python 3.14、Gradle 9.9.1、platform android-37.0、build-tools 36.0.0、静态 aarch64 platform-tools）。预置 SDK license，AGP 端侧构建可直接通过。
- **Runtime 更新：** `runtime-2-0`（Alpine 3.24.4，bash/node/python/git/curl/wget 等常用命令齐全）。
- **真机修复：** `aapt2` 改用静态 aarch64 版本，避免 proot 下 `/apex` linker 不可见导致“not found”；`env.sh`/`LocalRuntime`/profile.d 注入 `LD_PRELOAD=fixexec.so`（仅 Android `/system` 存在时），修复 Java/Gradle `Failed to mark memory page as executable`。
- **工具可用性修复：** build-tools 补齐 `apksigner/d8` 等 jar 与可执行权限；rootfs 写入 `inet4_only = on` 修复 proot 环境 wget DNS 解析问题；AndroidAssets 解压时按 tar mode 保留可读/可执行权限，并对已安装包做权限修复。
- **dexdump 修复：** 替换 lzhiyong 静态 `dexdump`（实际 dump 时 libartpalette dlopen stub 崩溃）为 baksmali dump wrapper，`dexdump` 可正常查看 dex 内容。
- **Skills 解耦：** 20 个 `android-*` skills 从工具链包抽出到 `app/src/apk/assets/skills/`，安装时从 APK assets 复制到 `~/.config/opencode/skills` 和 `~/.config/opencode-android/skills`；修复解耦后 skills 不安装的问题。
- **调试 API：** debug `/shell` 支持 `timeout` 参数并放宽输出上限，便于真机端侧验证。
