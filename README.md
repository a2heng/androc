# Androc

Androc 是 Android 上的 OpenCode 客户端与本机运行时。它把
[OpenCode](https://github.com/anomalyco/opencode) 跑在手机里的 proot + Alpine musl
沙箱中，不依赖 Termux。

## 三个发行版

| 发行版 | applicationId 后缀 | 内容 | 用途 |
|---|---|---|---|
| **ui** | `.ui` | 只有 UI | 远程客户端：连接电脑或远程 opencode |
| **oc** | （无） | UI + musl runtime + OpenCode | 本机开箱即用 |
| **apk** | `.apk` | oc + Android 工具链 | 本机 OpenCode + Android 构建/调试 |

三个发行版可并存安装；组合关系固定，不复制 UI 或运行时实现。

## 构建

本地默认只构建 release 压缩的 UI 调试发行包（体积小，和正式 release 共存）：

```sh
./scripts/build-ui.sh
# 或构建并安装到真机
./scripts/deploy-debug.sh
```

构建其它 flavor / 正式发布包时再拉取运行时资产：

```sh
python3 scripts/fetch-opencode.py
python3 scripts/fetch-runtime.py
python3 scripts/fetch-android-pack.py
./gradlew :app:assembleUiRelease :app:assembleOcRelease :app:assembleApkRelease
```

发布与真机步骤见 [`docs/development.md`](docs/development.md)。

## 运行时目录

```text
files/
├─ home/                    # $HOME
├─ runtime-core/rootfs/     # oc/apk 内置运行时
├─ packs/android/builtin/   # apk 内置 Android 工具链（skills + rootfs）
└─ logs/
```

完整路径、rootfs 优先级与内置包规范见 [`docs/runtime.md`](docs/runtime.md)。

## 文档

| 文档 | 内容 |
|---|---|
| [`docs/design.md`](docs/design.md) | 设计信条/架构/启动链路、UI/UX 视觉规范与行为不变量 |
| [`docs/runtime.md`](docs/runtime.md) | 发行版、运行时/rootfs、内置包、路径挂载、工具链、存储边界 |
| [`docs/client.md`](docs/client.md) | 连接管理、SSE/保活、模型/Provider/Go 额度、OpenCode API 覆盖 |
| [`docs/development.md`](docs/development.md) | 构建脚本、调试/自动化 API、验收、发布、报错、已知缺口 |
| [`docs/integration.md`](docs/integration.md) | 外部接入、官方 App、API、Console、配对与安全 |

## 许可证

MIT，见 [LICENSE](LICENSE)。第三方声明见 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)。
