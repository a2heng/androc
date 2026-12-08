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
    var showModelPicker by remember { mutableStateOf(false) }
    var showAgentPicker by remember { mutableStateOf(false) }
    var showServers by remember { mutableStateOf(false) }
    var showProviderConnect by remember { mutableStateOf(false) }
    // 主题色先选中草稿，在卡片里预览后再应用。
    var pendingTheme by remember { mutableStateOf<String?>(null) }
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
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // 紧凑页头：只用一行 18sp 标题，不再额外占一条顶栏的高度。
            CouiText(
                "设置",
                style = CouiTheme.type.navTitle,
                color = CouiTheme.colors.onSurface,
                modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 4.dp),
            )
            // ------------------------------------------------------------ 连接
            CouiSectionTitle("连接")
            SettingGroup {
                CouiListItem(
                    "服务器",
                    subtitle = model.serverUrl,
                    onClick = { showServers = true },
                    trailing = { Chevron() },
                )
                SettingsDivider()
                CouiListItem("来源", subtitle = connectionKindOf(model.serverUrl).label)
                SettingsDivider()
                CouiListItem(
                    "服务端版本",
                    subtitle = if (model.serverVersion.isBlank()) "未知" else "v${model.serverVersion}",
                )
                SettingsDivider()
                CouiListItem(
                    "认证",
                    subtitle = if (model.password.isBlank()) "无密码" else "Basic · opencode",
                )
            }

            // -------------------------------------------------- 模型与模式
            CouiSectionTitle("模型与模式")
            SettingGroup {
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
                Spacer(Modifier.height(6.dp))
                GoUsageCard(model)
            }

            // -------------------------------------------------- Provider
            Spacer(Modifier.height(6.dp))
            SettingGroup {
                CouiListItem(
                    "连接 Provider / API",
                    subtitle = "API Key、OAuth、环境变量；连接后模型才会出现",
                    onClick = { showProviderConnect = true },
                    trailing = { Chevron() },
                )
            }

            // ------------------------------------------------------------ 外观
            CouiSectionTitle("外观")
            SettingGroup {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppearanceTile("跟随系统", "system", model.appearance == "system", Modifier.weight(1f)) { model.updateAppearance("system") }
                    AppearanceTile("浅色", "light", model.appearance == "light", Modifier.weight(1f)) { model.updateAppearance("light") }
                    AppearanceTile("深色", "dark", model.appearance == "dark", Modifier.weight(1f)) { model.updateAppearance("dark") }
                }
                SettingsDivider()
                CouiListItem(
                    "强调色",
                    subtitle = themeColorSummary(model.themeMode, CouiTheme.colors.dark),
                    onClick = { pendingTheme = model.themeMode },
                    trailing = {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(themeBrush(model.themeMode, CouiTheme.colors.dark))
                                .border(1.dp, CouiTheme.colors.outlineVariant, RoundedCornerShape(7.dp)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Chevron()
                    },
                )
            }

            // ------------------------------------------------------------ 聊天
            CouiSectionTitle("聊天")
            SettingGroup {
                SettingLabel("运行中发送消息时")
                ChoiceTiles(
                    titles = listOf("steer", "queue", "中断后发送"),
                    subtitles = listOf("下一步前插入", "本轮结束后", "先中断再发"),
                    selected = when (model.sendMode) {
                        "queue" -> 1
                        "interrupt" -> 2
                        else -> 0
                    },
                    onSelect = {
                        model.updateSendMode(
                            when (it) {
                                1 -> "queue"
                                2 -> "interrupt"
                                else -> "steer"
                            },
                        )
                    },
                )
                SettingsDivider()
                SettingLabel("聊天显示")
                ChoiceTiles(
                    titles = listOf("小", "中", "大"),
                    subtitles = listOf("两行", "四行", "六行"),
                    selected = when (model.detailLevel) {
                        "compact" -> 0
                        "full" -> 1
                        else -> 2
                    },
                    onSelect = {
                        model.updateDetailLevel(
                            when (it) {
                                0 -> "compact"
                                1 -> "full"
                                else -> "expanded"
                            },
                        )
                    },
                )
                SettingsDivider()
                SettingLabel("气泡位置")
                ChoiceTiles(
                    titles = listOf("底部", "顶部"),
                    subtitles = listOf("右下角对齐", "右上角对齐"),
                    selected = if (model.bubblePosition == "top") 1 else 0,
                    onSelect = { model.updateBubblePosition(if (it == 1) "top" else "bottom") },
                )
            }

            // ------------------------------------------------------------ 界面
            CouiSectionTitle("界面")
            SettingGroup {
                CouiSwitchRow(
                    "平板模式（分栏）",
                    checked = model.tabletMode,
                    onCheckedChange = { model.updateTabletMode(it) },
                    subtitle = "关闭时横屏也和手机一样；开启后左侧多一列，可用左下箭头收起",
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
                        !overlayAllowed -> "需要“显示在其他应用上层”权限，点此授权"
                        model.overlayBubble -> "已开启：退出应用后在桌面显示，点击回到会话"
                        else -> "关闭"
                    },
                )
                if (model.overlayBubble && overlayAllowed) {
                    SettingsDivider()
                    SettingLabel("透明度")
                    val opacityKeys = listOf("very", "semi", "solid")
                    ChoiceTiles(
                        titles = listOf("极透明", "半透明", "不透明"),
                        selected = opacityKeys.indexOf(model.overlayOpacity).let { if (it < 0) 1 else it },
                        onSelect = { model.updateOverlayOpacity(opacityKeys[it]) },
                    )
                    SettingLabel("颜色")
                    val styleKeys = listOf("black", "white", "follow")
                    ChoiceTiles(
                        titles = listOf("黑色", "白色", "跟随主题"),
                        selected = styleKeys.indexOf(model.overlayStyle).let { if (it < 0) 2 else it },
                        onSelect = { model.updateOverlayStyle(styleKeys[it]) },
                    )
                }
            }

            // ------------------------------------------------------------ 更新
            CouiSectionTitle("更新")
            SettingGroup {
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
            CouiSectionTitle("关于")
            SettingGroup {
                Text(
                    "Androc v${model.appVersion}（内置 Androc UI，MIT）\n" +
                        "数据全部来自局域网 opencode 服务，App 只在内存里做聚合。",
                    style = MaterialTheme.typography.bodySmall,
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
        if (showServers) {
            ServerSwitchDialog(model) { showServers = false }
        }
        if (showProviderConnect) {
            ProviderConnectDialog(model) { showProviderConnect = false }
        }
        pendingTheme?.let { draft ->
            ThemeColorDialog(
                draft = draft,
                onDraftChange = { pendingTheme = it },
                onApply = { key ->
                    model.updateThemeMode(key)
                    pendingTheme = null
                },
                onDismiss = { pendingTheme = null },
            )
        }
    }
}

/** 一组设置：圆角卡片 + 行之间细分隔线（和系统设置页同一个结构）。
 *  用背景色区分分块，不加边框：边框会把整页切得太碎，分隔线也只需要很淡。 */
@Composable
private fun SettingGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Coui.radiusCard))
            .background(CouiTheme.colors.surface)
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** 组内的行分隔线，左右留出和行内容对齐的缩进。 */
@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        Modifier.padding(horizontal = 16.dp),
        color = CouiTheme.colors.outlineVariant.copy(
            alpha = if (CouiTheme.colors.dark) 0.35f else 0.6f,
        ),
    )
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

/**
 * 三（二）选一的方块磁贴（和系统设置里的「均衡 / 省电 / 高性能」一样）：
 * 选中的用强调色描边 + 强调色文字，未选中的是比分组卡片略亮的一块表面。
 * 不用胶囊：方块在窄屏上也能放下 3 个。
 */
@Composable
private fun ChoiceTiles(
    titles: List<String>,
    subtitles: List<String> = emptyList(),
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val dark = CouiTheme.colors.dark
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        titles.forEachIndexed { index, title ->
            val active = index == selected
            val border by animateColorAsState(
                if (active) CouiTheme.colors.accent
                else if (dark) CouiTheme.colors.outlineVariant.copy(alpha = 0.5f)
                else CouiTheme.colors.outline,
                label = "tile-border",
            )
            val fg by animateColorAsState(
                if (active) CouiTheme.colors.accent else CouiTheme.colors.onSurface,
                label = "tile-fg",
            )
            val bg by animateColorAsState(
                when {
                    active -> CouiTheme.colors.accent.copy(alpha = 0.12f)
                    dark -> CouiTheme.colors.container.copy(alpha = 0.55f)
                    else -> CouiTheme.colors.surfaceVariant
                },
                label = "tile-bg",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(12.dp))
                    .clickableNoRipple { onSelect(index) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                val subtitle = subtitles.getOrElse(index) { "" }
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = if (active) fg else CouiTheme.colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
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
            style = MaterialTheme.typography.labelSmall,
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

/** 主题色选色盘：5 列方块，整块铺满颜色；点一下先在卡片里预览。 */
@Composable
private fun ThemeColorGrid(
    keys: List<String>,
    selected: String,
    modifier: Modifier = Modifier,
    onPick: (String) -> Unit,
) {
    val dark = CouiTheme.colors.dark
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        keys.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    ThemeColorCell(
                        key = key,
                        selected = key == selected,
                        dark = dark,
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(key) },
                    )
                }
                // 最后一行不足 5 个时补空位，方块宽度保持一致。
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ThemeColorCell(
    key: String,
    selected: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = themeAccentColor(key, dark)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(themeBrush(key, dark))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) CouiTheme.colors.onSurface else CouiTheme.colors.outlineVariant,
                shape,
            )
            .clickableNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            CouiGlyph(
                CouiIcon.Check,
                tint = if (color.luminanceIsDark()) Color.White else Color.Black,
                size = 16,
            )
        }
    }
}

/** 选色行/卡片里用的短名字。 */
private fun themeColorLabel(key: String): String = when (key) {
    "mono" -> "黑白灰"
    "dynamic" -> "跟随系统"
    else -> themePresetLabel(key)
}

/** 色卡值：普通色给 hex，系统取色/黑白灰给说明文字。 */
private fun themeColorValue(key: String, dark: Boolean): String = when (key) {
    "mono", "dynamic" -> themeColorLabel(key)
    else -> String.format("#%06X", themeAccentColor(key, dark).toArgb() and 0xFFFFFF)
}

private fun themeColorSummary(key: String, dark: Boolean): String = when (key) {
    "mono", "dynamic" -> themeColorValue(key, dark)
    else -> "${themeColorLabel(key)} · ${themeColorValue(key, dark)}"
}

/** 色块统一用一点上浅下深的渐变，纯色块在深色主题里会显得死板。 */
private fun themeBrush(key: String, dark: Boolean): Brush = when (key) {    "dynamic" -> Brush.sweepGradient(
        listOf(
            Color(0xFF7AA2F7),
            Color(0xFFBB9AF7),
            Color(0xFFE0AF68),
            Color(0xFF7DCFFF),
            Color(0xFF7AA2F7),
        ),
    )
    "mono" -> Brush.linearGradient(listOf(Color(0xFFF4F5F7), Color(0xFF23272E)))
    else -> {
        val color = themeAccentColor(key, dark)
        Brush.linearGradient(listOf(lerp(color, Color.White, 0.22f), color))
    }
}

/** 选色卡片：当前色值 + 网格选色盘，点「应用」才真正写回设置。 */
@Composable
private fun ThemeColorDialog(
    draft: String,
    onDraftChange: (String) -> Unit,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = CouiTheme.colors.dark
    val shape = RoundedCornerShape(9.dp)
    AppDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("强调色", style = CouiTheme.type.title, color = CouiTheme.colors.onSurface)
        },
        text = {
            Column {
                // 卡片顶部先给出现在选的是什么、色值多少，不用点开才知道。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(shape)
                            .background(themeBrush(draft, dark))
                            .border(1.dp, CouiTheme.colors.outlineVariant, shape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        CouiText(themeColorLabel(draft))
                        CouiText(
                            themeColorValue(draft, dark),
                            style = CouiTheme.type.labelSmall,
                            color = Coui.label(),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                ThemeColorGrid(
                    keys = themePresetKeys(),
                    selected = draft,
                    onPick = onDraftChange,
                )
            }
        },
        dismissButton = {
            CouiActionButton("取消", onClick = onDismiss)
        },
        confirmButton = {
            CouiActionButton("应用", primary = true, onClick = { onApply(draft) })
        },
    )
}

@Composable
private fun CouiSectionTitle(text: String) {
    CouiText(
        text,
        style = CouiTheme.type.labelSmall,
        color = CouiTheme.colors.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 2.dp),
    )
}
