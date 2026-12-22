# 连接管理

## 1. 连接模型

| 字段 | 说明 |
|---|---|
| `url` | `http://host:port`；规范化后作为唯一键 |
| `password` | Basic auth 密码，可为空；远程配对时是 30 天会话令牌 |
| `username` | 固定 `opencode` |
| `kind` | `Local` / `Lan` / `Remote`，登录页按来源分区展示 |
| `lastUsedAt` | 用列表顺序表示，最近成功连接在最前 |

保存的连接只有 URL + 密码 + 来源，最多 12 条。本机连接始终排在最前，其余按最近使用排序。

### 1.1 三种来源

| 来源 | 判定 | 登录方式 |
|---|---|---|
| 本机 | 回环地址（`127.0.0.1` / `localhost` / `::1`） | App 启动 proot + `opencode serve`，凭据自动注入 |
| 局域网 | 私网 IPv4、`*.local`、单标签主机名 | 地址 + 端口 + 密码；可扫码配对 |
| 远程 | 其余公网域名 / IP | 配对链接 / 二维码，或地址 + 密码 |

登录页按发行版显示标签页：

| 发行版 | 标签页 |
|---|---|
| `ui` | 局域网、远程 |
| `oc` / `apk` | 本机、局域网、远程 |

标签页只影响展示与默认项，不复制连接逻辑；底层仍是 `connect(url, password)`。


## 2. 本机连接

| 项 | 值 |
|---|---|
| 地址 | `http://127.0.0.1:<port>`；oc/apk 默认 4096，ui 在 4098–4199 选可用端口并记住 |
| 密码 | 首次使用本机服务时随机生成 32 字节（base64url），存本机偏好 |
| 启动 | `LocalRuntimeLauncher` 启动 proot + `opencode serve`；健康检查通过后回调 URL + 密码 |
| 登录 | 与远程相同，走 URL + Basic auth；凭据由 App 注入 |

## 3. 启动与恢复

| 上次连接 | 启动行为 |
|---|---|
| 远程 | 直接恢复该地址，不被宿主注入的本机 URL 覆盖 |
| 本机 | 使用宿主启动的本机 URL + 密码 |
| 没有记录 | 显示登录页；可手填地址或点“本机” |

## 4. 新建、切换、删除

### 新建

在登录页填地址和密码，点连接；成功后写入保存列表。输入地址时若命中已保存项，自动回填密码。

| 输入 | 处理 |
|---|---|
| 没有协议 | 自动补 `http://` |
| 末尾 `/` | 去掉 |
| `https://` 且对方是纯 HTTP、地址在私有网段 | 自动降级为 `http://` 并提示 |
| 密码 | 只从密码框读取 |

### 远程配对

远程标签页有两条路：配对链接 / 二维码，或手动地址 + 密码。协议与官方客户端一致。

| 形状 | 例子 |
|---|---|
| 链接 | `http://host:4096/auth/connect/<code>` |
| 二维码 JSON | `{"code":"…","urls":["http://192.168.1.5:4096","https://abc.example"]}` |

流程：

1. 电脑上运行 `opencode pair`（远程场景加 `--remote`），得到链接或二维码；
2. 手机点「扫描二维码」（CameraX + ZXing，本地解码）或「粘贴」；
3. `GET <url>/auth/connect/<code>`，成功返回 `{"token":"…"}`；
4. 令牌直接作为 Basic auth 密码保存，`kind = Remote`，有效期 30 天；
5. 二维码里有多个 `urls` 时按顺序尝试，任一成功即停；`401` 表示 code 已过期或已被使用。

| 规则 | 说明 |
|---|---|
| 一次性 | code 只能用一次；服务端 5 分钟过期，令牌 30 天 |
| 不落日志 | 链接和令牌只进 `SharedPreferences`，不进日志/分享内容 |
| 相机 | `CAMERA` 权限按需申请；拒绝或无相机时保留粘贴路径 |
| 手动兜底 | 公网地址 + 密码仍可直接登录，不强制配对 |

### 切换

| 步骤 | 行为 |
|---|---|
| 1 | `disconnect()`：取消连接与事件流，停止保活服务 |
| 2 | 清空当前会话、消息、会话列表、缓存、PTY |
| 3 | 保留保存的连接、项目文件、主题与设置 |
| 4 | 用新地址连接；成功后更新当前地址与按服务器隔离的 `recent` |

### 删除

- 登录页「最近连接」卡片右侧的删除按钮移除单条记录。
- 删除只影响保存列表；服务器数据与当前已建立的连接保持不变。

## 5. 自动重连与保活

| 场景 | 行为 |
|---|---|
| 已连接过、之后掉线 | 5 秒后重试，间隔翻倍，上限 60 秒 |
| 首次连接失败 | 停在登录页显示错误，不自动重试 |
| 回到前台 | 已连接则补启保活；前台间隔后重启 SSE，并同步一次消息、运行状态、队列、表单与 Shell（有缺口时整页补齐） |
| 事件流（SSE）断开 | 服务端每 15 秒发 `: heartbeat`；45 秒无任何字节视为半开，主动断开后 1 秒起重连，连续失败退避到 10 秒；重连后整页同步，屏蔽缺口期间的增量，等整页或全文结束事件补齐 |
| 后台空闲 | 暂停 SSE，只保留前台保活通知；回到前台或开始新一轮对话时恢复 |
| 后台有回合在跑 | 保持 SSE 到回合结束，再按空闲规则暂停 |
| 前后台判定 | 用已 started 的 Activity 实例集合（弱引用），不是整数计数：AppModel 可能晚于首个 Activity onStart 创建，独立 ChatActivity 叠上来时根 Activity onStop 不能把可见的聊天页误判成后台（否则 SSE 被暂停且 5 秒对账跳过，消息列表会停在刚发出的那条） |
| 流式刷新 | 事件驱动，`scheduleReload` 固定 350ms 节流而不是“取消上一次再等”，避免连续事件把刷新饿死；发送后用户消息事件直接落地；合并整页时保留比服务端副本更新的流式文本 |

通知栏提供“断开”操作，点击通知回到 App。

## 6. 安全

| 项 | 处理 |
|---|---|
| 保存的密码 | Base64 存在 `SharedPreferences`，不放日志、不放分享内容 |
| 本机密码 | 随机生成，仅 App 与本机进程使用 |
| 日志 | 不输出密码 |
| 远程地址 | 只连接用户填写的地址；自动降级仅限私有网段 |
| 保活通知 | 只显示连接状态，不显示密码与会话内容 |

## 7. 代码位置

| 责任 | 文件 |
|---|---|
| 连接状态、保存列表、重连、配对兑换 | `ui/src/main/java/com/a2heng/androc/ui/data/AppModel.kt` |
| 配对链接解析与令牌兑换 | `ui/src/main/java/com/a2heng/androc/ui/data/Pairing.kt` |
| URL 规范化、HTTP 客户端 | `ui/src/main/java/com/a2heng/androc/ui/data/OcClient.kt` |
| 登录页、三类标签页、已保存连接 | `ui/src/main/java/com/a2heng/androc/ui/ui/ConnectScreen.kt` |
| 二维码扫描（CameraX + ZXing） | `ui/src/main/java/com/a2heng/androc/ui/ui/QrScanDialog.kt` |
| 本机组件启动与凭据注入 | `ui/src/main/java/com/a2heng/androc/ui/ui/LocalRuntimeDialog.kt`、`app/src/main/java/com/a2heng/androc/ThinRuntimeLauncher.java`、`app/src/main/java/com/a2heng/androc/MobileFrontendActivity.java` |
| 前台保活 | `ui/src/main/java/com/a2heng/androc/ui/ConnectionService.kt` |
| 本机密码 | `app/src/main/java/com/a2heng/androc/LocalRuntime.java` |
