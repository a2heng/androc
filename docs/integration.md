# 外部接入、API 与 Console

原则只有一条：

> **公开契约是标准 opencode HTTP + pairing。**
> ContentProvider、系统分享、二维码只是同机便利，不是协议。

`ui` / `oc` / `apk` 都能作为客户端连接局域网/远程 opencode；只有 `oc` / `apk`
能在本机启动 opencode。

## 1. 连接方式矩阵

| 客户端 | 方式 | 需要什么 | 备注 |
|---|---|---|---|
| **Androc UI** | 本机注入 `RuntimeConnection`；远程/局域网走 HTTP+SSE | 本机 `oc`/`apk`，或服务器地址 + Basic 密码 | 所有连接最终都是同一个 `OcClient` |
| **官方 OpenCode App** | pairing 链接 / 二维码 | 目标 opencode server 可达 | 官方 App 走标准 `/auth/connect/<code>` |
| **同机其他 App** | ContentProvider（可选）或分享链接 | 声明 `LOCAL_SERVER_INFO` 权限 / 用户分享 | 仅 `oc`/`apk` 暴露；见 §4 |
| **局域网/远程客户端** | `http://<服务器IP>:<端口>` + Basic auth | 目标 opencode 监听可达地址 | 手机本机 server 默认只绑 `127.0.0.1`；电脑上用 `--hostname 0.0.0.0` |
| **浏览器 Console** | 浏览器打开服务器 `/`，先走 pairing 链接 | 服务可达 | 手机内保留 WebView `MainActivity` 兜底 |
| **脚本 / CI** | `curl -u opencode:$PASS` | URL + 密码 | 标准 HTTP API |

## 2. 本机 server 与局域网

- `oc` / `apk` 的本机 server 由 `LocalRuntime.start` 启动为
  `opencode serve --hostname 127.0.0.1 --port 4096（debug 4098）`，Basic 用户名 `opencode`，
  密码每次安装随机生成并保存在 App 私有偏好 `local_server_password`。
- 手机本机 server 默认不监听局域网；要从其它设备连接，在目标服务器（电脑/终端）改用
  `opencode serve --hostname 0.0.0.0 --port <端口>` 并确保网络可达。明文 HTTP 只用于可信局域网，
  公网用 VPN/Tailscale/隧道。
- 切 hostname 需要重启服务器；Androc 的局域网标签页就是普通 URL + 密码连接。

## 3. Pairing 配对

服务端一次性配对码流程（与官方客户端一致）：

```sh
# 电脑上生成链接 / 二维码
opencode pair            # 远程场景：opencode pair --remote

# 或直接探测本机 server
curl -u opencode:$PASS http://127.0.0.1:4096/api/pair
# {"code":"…","expires_in":300}
# 链接：http://host:4096/auth/connect/<code>
```

- code 只能用一次、5 分钟过期；`GET /auth/connect/<code>` 返回 30 天会话令牌 `{"token":"…"}`。
- Androc 客户端在登录页「远程」支持粘贴链接或扫描二维码（CameraX + ZXing 本地解码），
  随后用令牌作为密码保存；`urls` 有多个地址时按顺序尝试，401 提示 code 已过期/已用。
- 令牌只进 `SharedPreferences`，不进日志/分享内容。
- 兼容探测：不同 opencode 版本路径可能是 `/api/pair` 或 `/server/pair`，客户端应探测两者。

## 4. 同机 App：LocalServerInfoProvider 与安全

`oc` / `apk` 的 manifest 暴露只读 ContentProvider（`ui` 版本移除）：

```text
content://com.a2heng.androc.local-server/info   （debug/ flavor 包名带对应后缀）
permission: <applicationId>.permission.LOCAL_SERVER_INFO
```

返回 JSON：`url`、`port`、`username`、`password`、`running`、`pid`、`app`。
它只是同机便利，不要求也不传播给官方 App。

当前实现的权限是 `normal`、`exported=true`；任何在清单里声明该权限的 App 都可查询。
安全建议/后续收紧方向：

1. 默认不把密码交给任意 App，优先用“分享配对链接”；
2. 改为 `signature` 权限或增加设置开关（默认关闭）；
3. 每次查询校验调用方 package + 用户授权时间窗；
4. 永远不要通过 Intent extra / URL query 传密码。

## 5. API 接入

任何能发 HTTP 的客户端都能接入，不需要 Androc SDK，也不要新增 `/androc/...` 私有 API：

```sh
BASE=http://127.0.0.1:4096
AUTH="-u opencode:$PASS"

curl $AUTH $BASE/global/health
curl $AUTH $BASE/api/session
curl $AUTH -X POST $BASE/api/session -H 'Content-Type: application/json' -d '{}'
```

- Basic auth 用户名固定 `opencode`；
- pairing 兑换的是 30 天会话令牌（Web 端用 cookie）；
- 流式输出走服务端原有 SSE/WebSocket；移动端封装的接口清单见 [`client.md`](client.md) §6。

## 6. Console（Web UI / TUI）与分享

- **Web Console**：opencode server 自带 Web UI（`/`）。本机 `MainActivity` 保留为 WebView 兜底：
  得到 `LocalRuntime.pairingUrl` 后先 `webLoad(pairing)` 设 cookie，再进 `/`。
  外部浏览器用 `http://<服务器IP>:<端口>/` 或 pairing 链接；Basic auth 浏览器兼容性不一，优先 pairing。
- **TUI**：在 proot 终端里可直接运行 `opencode` TUI；手机输入体验有限，作为高级能力保留。
- **系统分享**：文件/图片预览通过 `ACTION_SEND` + `FileProvider` 导出；`MainActivity` 保留
  `ACTION_SEND` / `ACTION_SEND_MULTIPLE`（文本/图片/音频/视频/文档）入口。
- **深链**：不建议把密码放 URL；真正的接入用 pairing 链接或用户手动输入。

## 7. 代码位置

| 工作 | 文件 |
|---|---|
| 本机启动、配对链接、密码 | `app/src/main/java/com/a2heng/androc/LocalRuntime.kt` |
| 同机 ContentProvider | `app/src/main/java/com/a2heng/androc/LocalServerInfoProvider.kt` |
| WebView 兜底 / 分享入口 | `app/src/main/java/com/a2heng/androc/MainActivity.kt` |
| 客户端配对解析与兑换 | `ui/src/main/java/com/a2heng/androc/ui/data/Pairing.kt`、`ConnectScreen.kt` |
| HTTP / SSE / WebSocket 客户端 | `ui/src/main/java/com/a2heng/androc/ui/data/OcClient.kt` |
| 共享契约（`RuntimeConnection` / `RuntimeController`） | `contracts/src/main/java/com/a2heng/androc/contracts/` |
