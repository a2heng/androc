package com.a2heng.androc.ui.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.AppBuild
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.ConnectionKind
import com.a2heng.androc.ui.data.Pairing
import com.a2heng.androc.ui.data.SavedConnection
import com.a2heng.androc.ui.data.connectionKindOf

/** 登录页的三种来源；ui 版没有「本机」。 */
private enum class LoginMode(val label: String, val kind: ConnectionKind) {
    Local("本机", ConnectionKind.Local),
    Lan("局域网", ConnectionKind.Lan),
    Remote("远程", ConnectionKind.Remote),
}

@Composable
fun ConnectScreen(model: AppModel) {
    val modes = remember {
        if (AppBuild.thin) listOf(LoginMode.Lan, LoginMode.Remote)
        else listOf(LoginMode.Local, LoginMode.Lan, LoginMode.Remote)
    }
    val initialMode = remember {
        val fromUrl = if (model.serverUrl.isBlank()) null else when (connectionKindOf(model.serverUrl)) {
            ConnectionKind.Local -> LoginMode.Local
            ConnectionKind.Lan -> LoginMode.Lan
            ConnectionKind.Remote -> LoginMode.Remote
        }
        when {
            fromUrl == null -> modes.first()
            fromUrl !in modes -> modes.first()
            else -> fromUrl
        }
    }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    val selected = modes.firstOrNull { it == mode } ?: modes.first()
    val colors = CouiTheme.colors
    val type = CouiTheme.type

    // 地址/密码输入在两种手动模式之间共用一份状态，切换标签不会丢。
    val initial = remember { splitServerUrl(model.serverUrl) }
    val initialKind = remember {
        if (model.serverUrl.isBlank()) ConnectionKind.Lan else connectionKindOf(model.serverUrl)
    }
    var lanHost by rememberSaveable {
        mutableStateOf(if (initialKind == ConnectionKind.Lan) initial.second else "")
    }
    var lanPort by rememberSaveable { mutableStateOf(initial.third.ifBlank { "4096" }) }
    var lanPassword by rememberSaveable {
        mutableStateOf(if (initialKind == ConnectionKind.Lan) model.password else "")
    }
    var lanScheme by rememberSaveable { mutableStateOf(if (initial.first == "https") "https" else "http") }

    var remoteLink by rememberSaveable { mutableStateOf("") }
    var remoteHost by rememberSaveable {
        mutableStateOf(if (initialKind == ConnectionKind.Remote) initial.second else "")
    }
    var remotePort by rememberSaveable { mutableStateOf(initial.third.ifBlank { "4096" }) }
    var remotePassword by rememberSaveable {
        mutableStateOf(if (initialKind == ConnectionKind.Remote) model.password else "")
    }
    var remoteScheme by rememberSaveable { mutableStateOf("https") }
    var manualRemote by rememberSaveable { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val lanUrl = composeServerUrl(lanScheme, lanHost, lanPort)
    val remoteUrl = composeServerUrl(remoteScheme, remoteHost, remotePort)
    val busy = model.connecting || model.pairing

    fun pickClipboard(): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        return cm.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        // COUI 的「凝光」底：非常淡的强调色光斑，不抢内容。
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.accent.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.02f),
                    radius = size.width * 0.9f,
                ),
                radius = size.width * 0.9f,
                center = Offset(size.width * 0.9f, size.height * 0.02f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.accent.copy(alpha = 0.06f), Color.Transparent),
                    center = Offset(size.width * 0.05f, size.height * 0.55f),
                    radius = size.width * 0.7f,
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.05f, size.height * 0.55f),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 30.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(colors.accent, colors.accent.copy(alpha = 0.72f)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    CouiGlyph(CouiIcon.Terminal, tint = colors.onAccent, size = 30)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    CouiText("Androc", style = type.headline)
                    CouiText(
                        "OpenCode，在这个手机和你的电脑之间。",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))

            CouiSegmented(
                labels = modes.map { it.label },
                selectedIndex = modes.indexOf(selected),
                onSelected = { index ->
                    if (busy) model.cancelConnect()
                    mode = modes[index]
                    formError = null
                    if (model.connectionError != null) model.cancelConnect()
                },
            )
            Spacer(Modifier.height(6.dp))
            CouiText(
                when (selected) {
                    LoginMode.Local -> "OpenCode 运行在安卓手机上。"
                    LoginMode.Lan -> "手机和电脑在同一个 Wi-Fi / 局域网。"
                    LoginMode.Remote -> "用配对链接或二维码，连接任意位置的服务器。"
                },
                style = type.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(18.dp))

            when (selected) {
                LoginMode.Local -> LocalPanel(model)
                LoginMode.Lan -> {
                    CouiField(
                        value = lanHost,
                        onValueChange = {
                            formError = null
                            if (model.connecting || model.connectionError != null) model.cancelConnect()
                            lanHost = it
                            model.savedConnectionFor(composeServerUrl(lanScheme, it, lanPort))
                                ?.let { saved -> lanPassword = saved.password }
                        },
                        label = "主机 / IP",
                        placeholder = "192.168.1.100",
                        keyboardType = KeyboardType.Uri,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        CouiSelect(
                            value = lanScheme,
                            options = listOf("http", "https"),
                            onSelect = {
                                if (model.connecting || model.connectionError != null) model.cancelConnect()
                                lanScheme = it
                            },
                            label = "协议",
                            modifier = Modifier.width(92.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        CouiField(
                            value = lanPort,
                            onValueChange = {
                                if (model.connecting || model.connectionError != null) model.cancelConnect()
                                lanPort = it.filter { ch -> ch.isDigit() }.take(5)
                            },
                            label = "端口",
                            placeholder = "4096",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.width(104.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            CouiText(
                                "扫码连接",
                                style = type.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            CouiFieldButton(
                                text = "扫码",
                                onClick = { showScanner = true },
                                icon = CouiIcon.Scan,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    PasswordInput(
                        value = lanPassword,
                        onValueChange = {
                            if (model.connecting || model.connectionError != null) model.cancelConnect()
                            lanPassword = it
                        },
                        visible = showPassword,
                        onToggle = { showPassword = !showPassword },
                    )
                    Spacer(Modifier.height(16.dp))
                    FormError(formError, model.connectionError)
                    ConnectButton(
                        busy = model.connecting,
                        label = "连接局域网服务器",
                        onClick = {
                            formError = null
                            if (lanHost.isBlank()) {
                                formError = "先填写电脑的 IP 或主机名"
                            } else {
                                model.connect(lanUrl, lanPassword, kind = ConnectionKind.Lan)
                            }
                        },
                        onCancel = { model.cancelConnect() },
                    )
                    Spacer(Modifier.height(10.dp))
                    CouiText(
                        "电脑上用 --hostname 0.0.0.0 启动 opencode serve；默认是 http。",
                        style = type.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                    SavedSection(
                        model = model,
                        kind = ConnectionKind.Lan,
                        onPick = { saved ->
                            formError = null
                            model.cancelConnect()
                            model.switchTo(saved)
                        },
                        onDelete = { pendingDelete = it },
                    )
                }

                LoginMode.Remote -> {
                    CouiCard {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CouiGlyph(CouiIcon.Link, tint = colors.accent, size = 20)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                CouiText("配对链接", style = type.label)
                                CouiText(
                                    "电脑上运行 opencode pair，把链接或二维码带过来",
                                    style = type.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    CouiField(
                        value = remoteLink,
                        onValueChange = {
                            formError = null
                            model.clearPairingError()
                            remoteLink = it
                        },
                        label = "链接 / 二维码内容",
                        placeholder = "http://host:4096/auth/connect/…",
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CouiTextButton("扫描二维码", modifier = Modifier.weight(1f)) {
                            showScanner = true
                        }
                        CouiTextButton("粘贴", modifier = Modifier.weight(1f)) {
                            formError = null
                            val text = pickClipboard()
                            if (text == null) {
                                formError = "剪贴板是空的"
                            } else {
                                remoteLink = text
                                if (Pairing.parse(text) != null) model.connectPairingLink(text)
                                else formError = "剪贴板内容不是配对链接"
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    FormError(formError, model.pairingError ?: model.connectionError)
                    ConnectButton(
                        busy = model.pairing || model.connecting,
                        label = if (remoteLink.isBlank()) "兑换并连接" else "兑换配对链接",
                        enabled = remoteLink.isNotBlank(),
                        onClick = {
                            formError = null
                            model.clearPairingError()
                            if (Pairing.parse(remoteLink) == null) {
                                formError = "不是配对链接：应为 …/auth/connect/<code>"
                            } else {
                                model.connectPairingLink(remoteLink)
                            }
                        },
                        onCancel = {
                            model.cancelPairing()
                            model.cancelConnect()
                        },
                    )

                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant.copy(alpha = if (colors.dark) 0.5f else 1f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            CouiText("没有配对链接？", style = type.labelSmall)
                            CouiText(
                                "远程服务器也可以直接用地址 + 密码登录",
                                style = type.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        CouiTextButton("改用地址", filled = false) { manualRemote = !manualRemote }
                    }
                    if (manualRemote) {
                        Spacer(Modifier.height(12.dp))
                        CouiField(
                            value = remoteHost,
                            onValueChange = { remoteHost = it },
                            label = "主机 / 域名",
                            placeholder = "abc.opencode.tunnel",
                            keyboardType = KeyboardType.Uri,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            CouiSelect(
                                value = remoteScheme,
                                options = listOf("https", "http"),
                                onSelect = { remoteScheme = it },
                                label = "协议",
                                modifier = Modifier.width(92.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            CouiField(
                                value = remotePort,
                                onValueChange = { remotePort = it.filter { ch -> ch.isDigit() }.take(5) },
                                label = "端口",
                                placeholder = "4096",
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.width(104.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        PasswordInput(
                            value = remotePassword,
                            onValueChange = { remotePassword = it },
                            visible = showPassword,
                            onToggle = { showPassword = !showPassword },
                        )
                        Spacer(Modifier.height(12.dp))
                        ConnectButton(
                            busy = model.connecting,
                            label = "用地址连接",
                            enabled = remoteHost.isNotBlank(),
                            onClick = {
                                formError = null
                                if (remoteHost.isBlank()) {
                                    formError = "先填写域名或 IP"
                                } else {
                                    model.connect(remoteUrl, remotePassword, kind = ConnectionKind.Remote)
                                }
                            },
                            onCancel = { model.cancelConnect() },
                        )
                    }
                    SavedSection(
                        model = model,
                        kind = ConnectionKind.Remote,
                        onPick = { saved ->
                            formError = null
                            model.cancelConnect()
                            model.switchTo(saved)
                        },
                        onDelete = { pendingDelete = it },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            val version = remember(context) {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull().orEmpty()
            }
            CouiText(
                "Androc $version · " + if (AppBuild.thin) "ui 远程客户端" else "内置 OpenCode",
                style = type.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }

    if (model.pairing) {
        CouiLoadingDialog("正在兑换配对链接…", onCancel = { model.cancelPairing() })
    }
    if (model.connecting && !model.pairing && selected == LoginMode.Local) {
        CouiLoadingDialog("正在启动本机 OpenCode…", onCancel = { model.cancelConnect() })
    }

    if (showScanner) {
        QrScanDialog(
            onDismiss = { showScanner = false },
            onResult = { value ->
                showScanner = false
                remoteLink = value
                formError = null
                if (Pairing.parse(value) == null) {
                    formError = "二维码不是 opencode 配对链接"
                } else {
                    model.connectPairingLink(value)
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AppDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                androidx.compose.material3.Text(
                    "删除这个连接？",
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                androidx.compose.material3.Text(
                    prettyServer(target),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    model.forgetConnection(target)
                    pendingDelete = null
                }) {
                    androidx.compose.material3.Text(
                        "删除",
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDelete = null }) {
                    androidx.compose.material3.Text("取消")
                }
            },
        )
    }
}

@Composable
private fun LocalPanel(model: AppModel) {
    val colors = CouiTheme.colors
    val type = CouiTheme.type
    CouiCard {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                CouiGlyph(CouiIcon.Terminal, tint = colors.accent, size = 24)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                CouiText("本机 OpenCode", style = type.title)
                CouiText(
                    "内置 opencode 与 Alpine 运行时",
                    style = type.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (model.connecting) CouiSpinner(size = 18)
        }
    }
    Spacer(Modifier.height(14.dp))
    CouiCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            CouiText("OpenCode 运行在安卓手机上", style = type.label)
            CouiText(
                "服务和会话都在这台手机里；占用的存储与内存比远程连接多。",
                style = type.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    if (model.connectionError != null) {
        FormError(null, model.connectionError)
        Spacer(Modifier.height(10.dp))
    }
    CouiPrimaryButton(
        text = if (model.connecting) "正在启动本机…" else "启动并连接",
        onClick = {
            if (model.connecting) model.cancelConnect() else model.startLocalNow()
        },
        icon = {
            if (model.connecting) CouiSpinner(size = 16, color = colors.onAccent)
            else CouiGlyph(CouiIcon.Terminal, tint = colors.onAccent, size = 18)
        },
    )
    Spacer(Modifier.height(10.dp))
    CouiText(
        "首次启动会解压内置运行时，之后从本机直接加载。",
        style = type.labelSmall,
        color = colors.onSurfaceVariant,
    )
}

@Composable
private fun PasswordInput(
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggle: () -> Unit,
) {
    CouiField(
        value = value,
        onValueChange = onValueChange,
        label = "密码",
        placeholder = "服务器密码",
        keyboardType = KeyboardType.Password,
        visualTransformation = if (visible) VisualTransformation.None
        else PasswordVisualTransformation(),
        trailing = {
            CouiTextButton(if (visible) "隐藏" else "显示") { onToggle() }
        },
    )
}

@Composable
private fun FormError(local: String?, remote: String?) {
    val message = local ?: remote ?: return
    CouiText(
        message,
        style = CouiTheme.type.bodySmall,
        color = CouiTheme.colors.error,
    )
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun ConnectButton(
    busy: Boolean,
    label: String,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    enabled: Boolean = true,
) {
    CouiPrimaryButton(
        text = if (busy) "取消" else label,
        onClick = { if (busy) onCancel() else onClick() },
        enabled = busy || enabled,
        icon = {
            if (busy) CouiSpinner(size = 16, color = CouiTheme.colors.onAccent)
            else CouiGlyph(CouiIcon.CheckCircle, tint = CouiTheme.colors.onAccent, size = 18)
        },
    )
}

@Composable
private fun SavedSection(
    model: AppModel,
    kind: ConnectionKind,
    onPick: (SavedConnection) -> Unit,
    onDelete: (String) -> Unit,
) {
    val saved = model.savedConnectionsOf(kind)
    if (saved.isEmpty()) {
        Spacer(Modifier.height(18.dp))
        return
    }
    val colors = CouiTheme.colors
    val type = CouiTheme.type
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        CouiText("最近连接", style = type.label, modifier = Modifier.weight(1f))
        CouiTag("${saved.size} 个")
    }
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        saved.forEach { item ->
            CouiCard(onClick = { onPick(item) }) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CouiGlyph(
                            when (kind) {
                                ConnectionKind.Remote -> CouiIcon.Cloud
                                ConnectionKind.Lan -> CouiIcon.Wifi
                                ConnectionKind.Local -> CouiIcon.Phone
                            },
                            tint = colors.accent,
                            size = 17,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        CouiText(prettyServer(item.url), style = type.body, maxLines = 1)
                        CouiText(
                            if (item.password.isBlank()) "无密码" else "已保存凭据 · ${item.kind.label}",
                            style = type.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    CouiText("连接", style = type.labelSmall, color = colors.accent)
                    Spacer(Modifier.width(10.dp))
                    CouiIconButton(CouiIcon.Delete, tint = colors.error) { onDelete(item.url) }
                }
            }
        }
    }
}

private fun prettyServer(url: String): String =
    url.removePrefix("http://").removePrefix("https://").trimEnd('/')

/** "http://host:port" → (scheme, host, port)。 */
private fun splitServerUrl(raw: String): Triple<String, String, String> {
    val text = raw.trim()
    val scheme = if (text.startsWith("https://", ignoreCase = true)) "https" else "http"
    val rest = text.removePrefix("https://").removePrefix("http://").trimEnd('/')
    val host = rest.substringBefore(':')
    val port = rest.substringAfter(':', "").takeWhile { it.isDigit() }
    return Triple(scheme, host, port)
}

/** 三个输入合回一个 URL；主机为空时返回空串。 */
private fun composeServerUrl(scheme: String, host: String, port: String): String {
    val h = host.trim()
    if (h.isEmpty()) return ""
    return if (port.isBlank()) "$scheme://$h" else "$scheme://$h:${port.trim()}"
}

