package com.a2heng.androc.ui.ui

import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Ok

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.connectionKindOf

@Composable
fun SettingsScreen(model: AppModel) {
    // 在设置页里断开服务器后直接进入登录页；否则会停在设置页，按返回才看到登录页。
    if (!model.connected) {
        ConnectScreen(model)
        return
    }
    var showModelPicker by remember { mutableStateOf(false) }
    var showAgentPicker by remember { mutableStateOf(false) }
    var showServers by remember { mutableStateOf(false) }
    var showProviderConnect by remember { mutableStateOf(false) }
    // 强调色先选中草稿，在卡片里预览后再应用。
    var pendingTheme by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(Unit) {
        model.loadMeta()
    }
    // Go 额度只对 opencode-go 模型显示；选到其它模型时不占位置。
    val goModel = resolvedModel(model)?.providerID == "opencode-go"
    LaunchedEffect(goModel, model.serverUrl) {
        if (goModel) model.loadGoUsage()
    }
    // 选择页必须放在滚动 Column 外面：verticalScroll 给子项无限高度，
    // fillMaxSize 的选择页会被压成 0 高度，表现就是「点默认模型没反应」。
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 2.dp),
        ) {
            // 紧凑页头：只用一行 18sp 标题，不再额外占一条顶栏的高度。
            Text(
                "设置",
                style = MiuixTheme.textStyles.title4,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 18.dp, top = 4.dp, bottom = 4.dp),
            )
            // ------------------------------------------------------------ 连接
            SettingGroup(title = "连接") {
                ServerMenu(
                    model = model,
                    expanded = showServers,
                    onDismiss = { showServers = false },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    top.yukonga.miuix.kmp.basic.BasicComponent(
                        title = // 标题就是当前连接类型（会随连接变化），地址单独一行，不再挤在一起。
                        connectionKindOf(model.serverUrl).label + "服务器",
                        summary = model.serverUrl,
                        onClick = { showServers = !showServers },
                        endActions = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (model.password.isNotBlank()) {
                                    top.yukonga.miuix.kmp.symbol.Symbol(
                                        MiuixIcons.Symbol.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                                    )
                                }
                                if (model.serverVersion.isNotBlank()) {
                                    Box(
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MiuixTheme.colorScheme.onSurfaceSecondary.copy(alpha = 0.12f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        "v${model.serverVersion}",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                        maxLines = 1,
                                    )
                                }
                                }
                                Chevron()
                            }
                        },
                    )
                }
                SettingsDivider()
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "连接 Provider / API",
                    summary = "API Key、OAuth 或环境变量",
                    onClick = { showProviderConnect = true },
                    endActions = { Chevron() },
                )
            }

            // -------------------------------------------------- 模型与模式
            SettingGroup(title = "模型与模式") {
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "模型",
                    summary = resolvedModelLabel(model) + " · " + resolvedModelSource(model),
                    onClick = {
                        model.loadMeta()
                        showModelPicker = true
                    },
                    endActions = { Chevron() },
                )
                SettingsDivider()
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "模式",
                    summary = agentTitle(resolvedAgentId(model)),
                    onClick = {
                        model.loadMeta()
                        showAgentPicker = true
                    },
                    endActions = { Chevron() },
                )
            }
            if (goModel) {
                GoUsageCard(model, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }

            // ------------------------------------------------------------ 外观
            SettingGroup(title = "外观") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppearanceTile("跟随系统", "system", model.appearance == "system", Modifier.weight(1f)) { model.updateAppearance("system") }
                    AppearanceTile("浅色", "light", model.appearance == "light", Modifier.weight(1f)) { model.updateAppearance("light") }
                    AppearanceTile("深色", "dark", model.appearance == "dark", Modifier.weight(1f)) { model.updateAppearance("dark") }
                }
                SettingsDivider()
                // 当前真正生效的强调色（dynamic 时就是系统取到的色）。
                val accent = MiuixTheme.colorScheme.primary
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "强调色",
                    summary = when (model.themeMode) {
                        "dynamic" -> "跟随系统取色"
                        "mono" -> "黑白灰 · ${accent.hex()}"
                        "custom" -> accent.hex()
                        else -> "${themePresetLabel(model.themeMode)} · ${accent.hex()}"
                    },
                    onClick = { pendingTheme = accent },
                    endActions = {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(accent)
                                .border(1.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(7.dp)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Chevron()
                    },
                )
            }

            // ------------------------------------------------------------ 聊天
            SettingGroup(title = "聊天") {
                SettingLabel("运行中发送消息时")
                top.yukonga.miuix.kmp.basic.TabRow(
                    minWidth = 0.dp,
                    tabs = listOf("引导", "排队", "中断"),
                    selectedTabIndex = when (model.sendMode) {
                        "queue" -> 1
                        "interrupt" -> 2
                        else -> 0
                    },
                    onTabSelected = {
                        model.updateSendMode(
                            when (it) {
                                1 -> "queue"
                                2 -> "interrupt"
                                else -> "steer"
                            },
                        )
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
        backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        selectedBackgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
        selectedContentColor = MiuixTheme.colorScheme.primary,
    ),
                )
                SettingsDivider()
                SettingLabel("聊天显示")
                top.yukonga.miuix.kmp.basic.TabRow(
                    minWidth = 0.dp,
                    tabs = listOf("小", "中", "大"),
                    selectedTabIndex = when (model.detailLevel) {
                        "compact" -> 0
                        "full" -> 1
                        else -> 2
                    },
                    onTabSelected = {
                        model.updateDetailLevel(
                            when (it) {
                                0 -> "compact"
                                1 -> "full"
                                else -> "expanded"
                            },
                        )
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
        backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        selectedBackgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
        selectedContentColor = MiuixTheme.colorScheme.primary,
    ),
                )
                SettingsDivider()
                SettingLabel("气泡位置")
                top.yukonga.miuix.kmp.basic.TabRow(
                    minWidth = 0.dp,
                    tabs = listOf("底部", "顶部"),
                    selectedTabIndex = if (model.bubblePosition == "top") 1 else 0,
                    onTabSelected = { model.updateBubblePosition(if (it == 1) "top" else "bottom") },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
        backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        selectedBackgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
        selectedContentColor = MiuixTheme.colorScheme.primary,
    ),
                )
            }

            // ------------------------------------------------------------ 界面
            SettingGroup(title = "界面") {
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "平板模式（分栏）",
                    summary = "横屏时启用分栏：左侧列表 + 右侧聊天",
                    onClick = { model.updateTabletMode(!model.tabletMode) },
                    endActions = {
                        top.yukonga.miuix.kmp.basic.Switch(
                            checked = model.tabletMode,
                            onCheckedChange = { model.updateTabletMode(it) },
                        )
                    },
                )
                SettingsDivider()
                val overlayContext = LocalContext.current
                var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(overlayContext)) }
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    overlayAllowed = Settings.canDrawOverlays(overlayContext)
                }
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "会话悬浮窗",
                    summary = when {
                        !overlayAllowed -> "需要悬浮窗权限，点此授权"
                        model.overlayBubble -> "已开启，桌面显示"
                        else -> "关闭"
                    },
                    onClick = { model.updateOverlayBubble(!(model.overlayBubble && overlayAllowed)) },
                    endActions = {
                        top.yukonga.miuix.kmp.basic.Switch(
                            checked = model.overlayBubble && overlayAllowed,
                            onCheckedChange = { checked ->
                                if (checked && !overlayAllowed) {
                                    model.updateOverlayBubble(true)
                                    overlayContext.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${overlayContext.packageName}"),
                                        ),
                                    )
                                } else {
                                    model.updateOverlayBubble(checked)
                                }
                            },
                        )
                    },
                )
                if (model.overlayBubble && overlayAllowed) {
                    SettingsDivider()
                    SettingLabel("透明度")
                    val opacityKeys = listOf("very", "semi", "solid")
                    top.yukonga.miuix.kmp.basic.TabRow(
                        minWidth = 0.dp,
                        tabs = listOf("极透明", "半透明", "不透明"),
                        selectedTabIndex = opacityKeys.indexOf(model.overlayOpacity).let { if (it < 0) 1 else it },
                        onTabSelected = { model.updateOverlayOpacity(opacityKeys[it]) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        colors = top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
        backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        selectedBackgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
        selectedContentColor = MiuixTheme.colorScheme.primary,
    ),
                    )
                    SettingLabel("颜色")
                    val styleKeys = listOf("black", "white", "follow")
                    top.yukonga.miuix.kmp.basic.TabRow(
                        minWidth = 0.dp,
                        tabs = listOf("黑色", "白色", "跟随主题"),
                        selectedTabIndex = styleKeys.indexOf(model.overlayStyle).let { if (it < 0) 2 else it },
                        onTabSelected = { model.updateOverlayStyle(styleKeys[it]) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        colors = top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
        backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        selectedBackgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
        selectedContentColor = MiuixTheme.colorScheme.primary,
    ),
                    )
                }
            }

            // ------------------------------------------------------------ 更新
            SettingGroup(title = "更新") {
                top.yukonga.miuix.kmp.basic.BasicComponent(
                    title = "检查更新",
                    summary = model.updateMessage ?: "当前 v${model.appVersion}",
                    onClick = { model.checkUpdate() },
                    endActions = {
                        if (model.checkingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Symbol(
                                MiuixIcons.Symbol.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                    },
                )
                val info = model.updateInfo
                if (info != null && com.a2heng.androc.ui.data.UpdateClient.isNewer(model.appVersion, info.tag)) {
                    SettingsDivider()
                    top.yukonga.miuix.kmp.basic.BasicComponent(
                        title = "下载并安装 ${info.tag}",
                        summary = if (model.downloadingUpdate) "下载中 ${model.updateProgress}%"
                        else "APK 来自 GitHub Release（${info.tag}）",
                        onClick = { model.downloadUpdate() },
                        endActions = {
                            if (model.downloadingUpdate) {
                                CircularProgressIndicator(
                                    progress = model.updateProgress / 100f,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Chevron()
                            }
                        },
                    )
                }
            }

            // ------------------------------------------------------------ 关于
            SettingGroup(title = "关于") {
                Text(
                    "Androc v${model.appVersion}（内置 Androc UI，MIT）\n" +
                        "数据全部来自局域网 opencode 服务，App 只在内存里做聚合。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            Spacer(Modifier.height(24.dp))
        }

        if (showModelPicker) {
            ModelPickerSheet(
                model = model,
                title = if (model.current != null) "当前会话模型" else "最近使用 / 新会话模型",
                selected = resolvedModel(model, model.current),
                allowNone = false,
                onPick = { ref -> if (ref != null) model.chooseModel(ref) },
                onDismiss = { showModelPicker = false },
            )
        }
        if (showAgentPicker) {
            AgentPickerSheet(
                agents = agentOptions(model.agents),
                selectedId = resolvedAgentId(model, model.current),
                onPick = { id ->
                    model.chooseAgent(id)
                    showAgentPicker = false
                },
                onDismiss = { showAgentPicker = false },
            )
        }
        if (showProviderConnect) {
            ProviderConnectDialog(model) { showProviderConnect = false }
        }
        pendingTheme?.let { initial ->
            ThemeColorDialog(
                initial = initial,
                onApply = { color ->
                    model.updateThemeCustomColor(color.toArgb().toLong() and 0xFFFFFFFFL)
                    pendingTheme = null
                },
                onDismiss = { pendingTheme = null },
            )
        }
    }
}

/** 一组设置：Miuix Card + 可选的小标题。 */
@Composable
private fun SettingGroup(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (title != null) {
            top.yukonga.miuix.kmp.basic.SmallTitle(title)
        }
        top.yukonga.miuix.kmp.basic.Card(content = content)
    }
}

/** 组内的行分隔线。 */
@Composable
private fun SettingsDivider() {
    top.yukonga.miuix.kmp.basic.HorizontalDivider()
}

/** 组内的小标题（例如「透明度」），缩进和行内容一致。 */
@Composable
private fun SettingLabel(text: String) {
    Text(
        text,
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.onSurfaceSecondary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
    )
}

@Composable
private fun Chevron() {
    top.yukonga.miuix.kmp.symbol.Symbol(
        MiuixIcons.Symbol.ChevronForward,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = MiuixTheme.colorScheme.onSurfaceSecondary,
    )
}

/** 外观磁贴：整块铺满对应外观的颜色（用户嫌小圆点太小气），文字压在底部遮罩上。 */
@Composable
private fun AppearanceTile(
    label: String,
    mode: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val brush = when (mode) {
        "light" -> Brush.linearGradient(listOf(Color(0xFFFAFAFA), Color(0xFFD9DCE1)))
        "dark" -> Brush.linearGradient(listOf(Color(0xFF2B3038), Color(0xFF0C0F14)))
        else -> Brush.linearGradient(
            0f to Color(0xFFFAFAFA),
            0.5f to Color(0xFFFAFAFA),
            0.5f to Color(0xFF0C0F14),
            1f to Color(0xFF0C0F14),
        )
    }
    Box(
        modifier
            .height(58.dp)
            .clip(shape)
            .background(brush)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
                shape,
            )
            .clickableNoRipple(onClick),
    ) {
        // 底部压一层黑→透明的遮罩，浅色/深色/对半三种底上白字都能读。
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                    ),
                ),
        )
        Text(
            label,
            style = MiuixTheme.textStyles.footnote2,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 7.dp),
        )
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                top.yukonga.miuix.kmp.symbol.Symbol(
                    MiuixIcons.Symbol.Ok,
                    contentDescription = null,
                    modifier = Modifier.size(10.dp),
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/** 选色卡片：HSV 网格调色盘 + 透明度滑条，点「应用」才真正写回设置。 */
@Composable
private fun ThemeColorDialog(
    initial: Color,
    onApply: (Color) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    val resources = androidx.compose.ui.platform.LocalResources.current
    // 系统强调色：点「跟随系统取色」直接把调色盘拨过去，所见即所得。
    val systemAccent = remember(resources) {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            runCatching { Color(resources.getColor(android.R.color.system_accent1_500, null)) }
                .getOrDefault(Color(0xFF7AA2F7))
        } else {
            Color(0xFF7AA2F7)
        }
    }
    AppDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("强调色", style = MiuixTheme.textStyles.title3, color = MiuixTheme.colorScheme.onSurface)
        },
        text = {
            top.yukonga.miuix.kmp.basic.ColorPalette(
                color = draft,
                onColorChanged = { draft = it },
            )
        },
        neutralButton = {
            top.yukonga.miuix.kmp.basic.Button(
                onClick = { draft = systemAccent },
                modifier = Modifier,
                enabled = true,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(),
            ) {
                top.yukonga.miuix.kmp.basic.Text(
                    text = "跟随系统取色",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                )
            }
        },
        dismissButton = {
            top.yukonga.miuix.kmp.basic.Button(
                onClick = onDismiss,
                modifier = Modifier,
                enabled = true,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(),
            ) {
                top.yukonga.miuix.kmp.basic.Text(
                    text = "取消",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                )
            }
        },
        confirmButton = {
            top.yukonga.miuix.kmp.basic.Button(
                onClick = { onApply(draft) },
                modifier = Modifier,
                enabled = true,
                colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColorsPrimary(),
            ) {
                top.yukonga.miuix.kmp.basic.Text(
                    text = "应用",
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                )
            }
        },
    )
}

