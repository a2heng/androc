# Packs

Local, reproducible ARM64 builds of the two large assets that are embedded in
the APK. Nothing here is committed as a binary; only inputs and pins are.

| pack | manifest | builder | installed into |
|---|---|---|---|
| `runtime` | `packs/runtime/manifest.json` | `scripts/build-runtime-pack.py` | `app/src/oc/assets/runtime/rootfs.tar.zst` |
| `android` | `packs/android/manifest.json` | `scripts/build-android-pack.py` | `app/src/apk/assets/android/pack.tar.zst` |

The Android builder also owns `env.sh` (copied into the rootfs as
`/opt/androc/env.sh`). The 20 `android-*` skills are tracked in
`app/src/apk/assets/skills/` and are copied by the app at runtime; they are no
longer inside the toolchain archive.

Build both locally (requires root for chroot):

```sh
sudo scripts/build-all-packs.sh
# 或分别构建（见各 builder 的 --stage/--validate/--install 选项）
sudo python3 scripts/build-android-pack.py --stage all --install --validate
sudo python3 scripts/build-runtime-pack.py --stage all --install --validate
```

Publish for CI (release jobs only download and verify):

```sh
scripts/publish-packs.sh
```
