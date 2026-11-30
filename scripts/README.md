# 构建脚本

这些脚本生成被 git 忽略的大资源，或做发版校验。

```text
app/src/oc/jniLibs/arm64-v8a/libopencode2_bin.so   # fetch-opencode.py
app/src/oc/assets/runtime/rootfs.tar.zst           # build-runtime-pack.py / fetch-runtime.py
app/src/apk/assets/android/pack.tar.zst            # build-android-pack.py / fetch-android-pack.py
app/src/apk/assets/skills/<id>/                    # 从旧包抽出的 20 个 android-* 技能
```

## 本地构建包（推荐，ARM64 用户态）

包在 **本机** 的 Alpine aarch64 chroot 里构建，执行的是真正的 aarch64
`apk` / JDK / SDK 工具 / Gradle；x86_64 主机靠 `qemu-user` + binfmt 翻译，
不依赖市场，也不依赖 CI。需要 root（chroot）：

```sh
sudo scripts/build-all-packs.sh   # 两个包一起构建 + 安装 + 验证
# 或分别构建：
sudo python3 scripts/build-android-pack.py --stage all --install --validate
sudo python3 scripts/build-runtime-pack.py --stage all --install --validate
```

输入版本和 sha256 钉在 `packs/android/manifest.json` 与
`packs/runtime/manifest.json`。产物在 `.cache/packs/<pack>/<version>/`，
`--install` 会复制到 assets 并更新 `*-pack.version` / `*-pack.sha256`。

把本地产物发布给 CI 发版用：

```sh
scripts/publish-packs.sh   # 上传到 androc release: android-<ver> / runtime-<ver>
```

## CI / 其他机器只下载

```sh
python scripts/fetch-opencode.py           # 按 opencode.version 下载官方二进制
python scripts/fetch-runtime.py            # 从 androc release 下载 runtime rootfs
python scripts/fetch-android-pack.py       # 从 androc release 下载 Android 工具链包
python scripts/fetch-opencode.py --latest  # 升到最新并改写 opencode.version
python scripts/check-opencode-latest.py --strict
./gradlew :app:assembleUiDebug :app:assembleOcDebug :app:assembleApkDebug
```

`ANDROID_PACK_URL` / `RUNTIME_ROOTFS_URL` 可覆盖 release URL（镜像/调试）。
所有 fetch 脚本校验 sha256，幂等。

其它：

- `check-16kb.py`、`check-elf-align.py`：检查 ELF / APK 的 16 KB 对齐。
- `make-webview-shims.js`、`test-webview-shims.js`：WebView 兼容垫片。
- `fixtures/`：测试夹具。
