package com.a2heng.androc.ui.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.material3.Text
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

@OptIn(ExperimentalMaterial3Api::class)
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
            CouiText(
                "设置",
                style = CouiTheme.type.navTitle,
                color = CouiTheme.colors.onSurface,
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
                    CouiListItem(
                        // 标题就是当前连接类型（会随连接变化），地址单独一行，不再挤在一起。
                        connectionKindOf(model.serverUrl).label + "服务器",
                        subtitle = model.serverUrl,
                        onClick = { showServers = !showServers },
                        trailing = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (model.password.isNotBlank()) {
                                    CouiGlyph(CouiIcon.Lock, tint = Coui.label(), size = 14)
                                }
                                if (model.serverVersion.isNotBlank()) {
                                    CouiTag("v${model.serverVersion}")
                                }
                                Chevron()
                            }
                        },
                    )
                }
                SettingsDivider()
                CouiListItem(
                    "连接 Provider / API",
                    subtitle = "API Key、OAuth 或环境变量",
                    onClick = { showProviderConnect = true },
                    trailing = { Chevron() },
                )
            }

            // -------------------------------------------------- 模型与模式
            SettingGroup(title = "模型与模式") {
                CouiListItem(
                    "模型",
                    subtitle = resolvedModelLabel(model) + " · " + resolvedModelSource(model),
                    onClick = {
                        model.loadMeta()
                        showModelPicker = true
                    },
                    trailing = { Chevron() },
                )
                SettingsDivider()
                CouiListItem(
                    "模式",
                    subtitle = agentTitle(resolvedAgentId(model)),
                    onClick = {
                        model.loadMeta()
                        showAgentPicker = true
                    },
                    trailing = { Chevron() },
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
                CouiListItem(
                    "强调色",
                    subtitle = when (model.themeMode) {
                        "dynamic" -> "跟随系统取色"
                        "mono" -> "黑白灰 · ${accent.hex()}"
                        "custom" -> accent.hex()
                        else -> "${themePresetLabel(model.themeMode)} · ${accent.hex()}"
                    },
                    onClick = { pendingTheme = accent },
                    trailing = {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(accent)
                                .border(1.dp, CouiTheme.colors.outlineVariant, RoundedCornerShape(7.dp)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Chevron()
                    },
                )
            }

            // ------------------------------------------------------------ 聊天
            SettingGroup(title = "聊天") {
                SettingLabel("运行中发送消息时")
                CouiSegmented(
                    labels = listOf("引导", "排队", "中断"),
                    selectedIndex = when (model.sendMode) {
                        "queue" -> 1
                        "interrupt" -> 2
                        else -> 0
                    },
                    onSelected = {
                        model.updateSendMode(
                            when (it) {
                                1 -> "queue"
                                2 -> "interrupt"
                                else -> "steer"
                            },
                        )
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                SettingsDivider()
                SettingLabel("聊天显示")
                CouiSegmented(
                    labels = listOf("小", "中", "大"),
                    selectedIndex = when (model.detailLevel) {
                        "compact" -> 0
                        "full" -> 1
                        else -> 2
                    },
                    onSelected = {
                        model.updateDetailLevel(
                            when (it) {
                                0 -> "compact"
                                1 -> "full"
                                else -> "expanded"
                            },
                        )
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                SettingsDivider()
                SettingLabel("气泡位置")
                CouiSegmented(
                    labels = listOf("底部", "顶部"),
                    selectedIndex = if (model.bubblePosition == "top") 1 else 0,
                    onSelected = { model.updateBubblePosition(if (it == 1) "top" else "bottom") },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // ------------------------------------------------------------ 界面
            SettingGroup(title = "界面") {
                CouiSwitchRow(
                    "平板模式（分栏）",
                    checked = model.tabletMode,
                    onCheckedChange = { model.updateTabletMode(it) },
                    subtitle = "横屏时启用分栏：左侧列表 + 右侧聊天",
                )
                SettingsDivider()
                val overlayContext = LocalContext.current
                var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(overlayContext)) }
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    overlayAllowed = Settings.canDrawOverlays(overlayContext)
                }
                CouiSwitchRow(
                    "会话悬浮窗",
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
                    subtitle = when {
                        !overlayAllowed -> "需要悬浮窗权限，点此授权"
                        model.overlayBubble -> "已开启，桌面显示"
                        else -> "关闭"
                    },
                )
                if (model.overlayBubble && overlayAllowed) {
                    SettingsDivider()
                    SettingLabel("透明度")
                    val opacityKeys = listOf("very", "semi", "solid")
                    CouiSegmented(
                        labels = listOf("极透明", "半透明", "不透明"),
                        selectedIndex = opacityKeys.indexOf(model.overlayOpacity).let { if (it < 0) 1 else it },
                        onSelected = { model.updateOverlayOpacity(opacityKeys[it]) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    SettingLabel("颜色")
                    val styleKeys = listOf("black", "white", "follow")
                    CouiSegmented(
                        labels = listOf("黑色", "白色", "跟随主题"),
                        selectedIndex = styleKeys.indexOf(model.overlayStyle).let { if (it < 0) 2 else it },
                        onSelected = { model.updateOverlayStyle(styleKeys[it]) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }

            // ------------------------------------------------------------ 更新
            SettingGroup(title = "更新") {
                CouiListItem(
                    "检查更新",
                    subtitle = model.updateMessage ?: "当前 v${model.appVersion}",
                    onClick = { model.checkUpdate() },
                    trailing = {
                        if (model.checkingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = CouiTheme.colors.onSurfaceVariant,
                            )
                        }
                    },
                )
                val info = model.updateInfo
                if (info != null && com.a2heng.androc.ui.data.UpdateClient.isNewer(model.appVersion, info.tag)) {
                    SettingsDivider()
                    CouiListItem(
                        "下载并安装 ${info.tag}",
                        subtitle = if (model.downloadingUpdate) "下载中 ${model.updateProgress}%"
                        else "APK 来自 GitHub Release（${info.tag}）",
                        onClick = { model.downloadUpdate() },
                        trailing = {
                            if (model.downloadingUpdate) {
                                CircularProgressIndicator(
                                    progress = { model.updateProgress / 100f },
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
                    color = CouiTheme.colors.onSurfaceVariant,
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
    CouiText(
        text,
        style = CouiTheme.type.labelSmall,
        color = CouiTheme.colors.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
    )
}

@Composable
private fun Chevron() {
    CouiGlyph(CouiIcon.ChevronRight, tint = CouiTheme.colors.onSurfaceVariant, size = 16)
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
                if (selected) CouiTheme.colors.accent else CouiTheme.colors.outlineVariant,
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
                    .background(CouiTheme.colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                CouiGlyph(CouiIcon.Check, tint = CouiTheme.colors.onAccent, size = 10)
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
        runCatching { Color(resources.getColor(android.R.color.system_accent1_500, null)) }
            .getOrDefault(Color(0xFF7AA2F7))
    }
    AppDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("强调色", style = CouiTheme.type.title, color = CouiTheme.colors.onSurface)
        },
        text = {
            top.yukonga.miuix.kmp.basic.ColorPalette(
                color = draft,
                onColorChanged = { draft = it },
            )
        },
        neutralButton = {
            CouiActionButton("跟随系统取色", onClick = { draft = systemAccent })
        },
        dismissButton = {
            CouiActionButton("取消", onClick = onDismiss)
        },
        confirmButton = {
            CouiActionButton("应用", primary = true, onClick = { onApply(draft) })
        },
    )
}

