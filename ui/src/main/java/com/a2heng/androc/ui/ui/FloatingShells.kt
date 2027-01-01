package com.a2heng.androc.ui.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.GoalState
import com.a2heng.androc.ui.data.ShellInfo
import kotlin.math.roundToInt

/**
 * 后台 shell 的悬浮球。
 *
 * - 收起时：可拖动的小圆球，位置和卡片无关。
 * - 点开：和工具/思考/文件详情共用 `DetailOverlay`（卡片居中、背景渐暗、
 *   点外面/返回键关闭），并且**全部 shell 直接全展开**，不再有“查看/收起”；
 *   每条前面的亮色竖条用来区分不同的 shell。
 */
/**
 * 顶栏下方的运行胶囊：一条命令时显示名字 + 已运行时长；多条显示数量。
 * 点击后由外层打开后台 shell 卡片。
 */
@Composable
fun ShellsPill(shells: List<ShellInfo>, onClick: () -> Unit) {
    if (shells.isEmpty()) return
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }
    val single = shells.size == 1
    val name = shells.first().command.trim().lineSequence().firstOrNull().orEmpty()
    val elapsed = pillElapsed(shells.minOf { it.started }, nowMs)
    Surface(
        // 统一气泡：主题色描边、正常底色、正常文字色
        color = MiuixTheme.colorScheme.surface,
        contentColor = MiuixTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, MiuixTheme.colorScheme.primary),
        shadowElevation = 4.dp,
        modifier = Modifier.clickableNoRipple(onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左边固定是一个点：多任务时数量在右侧文字里，不再用数字占位
            Box(
                Modifier
                    .size(6.dp)
                    .background(MiuixTheme.colorScheme.primary, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            // 单任务和多任务使用完全相同的 150dp + 60dp 两段宽度，胶囊不会变长变短
            Box(Modifier.width(150.dp)) {
                Text(
                    if (single) {
                        "运行中 · " + name.ifBlank { "后台命令" }.take(60)
                    } else {
                        "运行中"
                    },
                    style = MiuixTheme.textStyles.footnote2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                if (single) {
                    Text(
                        elapsed,
                        style = MiuixTheme.textStyles.footnote2.copy(fontFeatureSettings = "tnum"),
                        fontFamily = FontFamily.Monospace,
                        fontSize = AndrocTextSize.Badge,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                    )
                } else {
                    Text(
                        "${shells.size} 个任务",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

/**
 * 目标胶囊：和运行胶囊同一套样式和宽度，优先级更高（排在运行上面/外侧）。
 * 点击后打开目标卡片。active/paused/complete 三种状态都显示，暂停/完成的也要能点开处理。
 */
@Composable
fun GoalPill(goal: GoalState, onClick: () -> Unit) {
    val dot = goalStatusColor(goal.status)
    Surface(
        // 统一气泡：主题色描边、正常底色、正常文字色
        color = MiuixTheme.colorScheme.surface,
        contentColor = MiuixTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, MiuixTheme.colorScheme.primary),
        shadowElevation = 4.dp,
        modifier = Modifier.clickableNoRipple(onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(dot, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(150.dp)) {
                Text(
                    goalPillTitle(goal),
                    style = MiuixTheme.textStyles.footnote2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                Text(
                    if (goal.maxRounds > 0) "${goal.rounds}/${goal.maxRounds} 轮" else "第 ${goal.rounds} 轮",
                    style = MiuixTheme.textStyles.footnote2.copy(fontFeatureSettings = "tnum"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = AndrocTextSize.Badge,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

private fun goalStatusLabel(status: String): String = when (status) {
    "active" -> "进行中"
    "paused" -> "已暂停"
    "complete" -> "已完成"
    else -> status
}

private fun goalPillTitle(goal: GoalState): String {
    val objective = goal.objective.lineSequence().firstOrNull().orEmpty().ifBlank { goalStatusLabel(goal.status) }
    return when (goal.status) {
        "active" -> "目标 · $objective"
        "paused" -> "目标暂停 · $objective"
        "complete" -> "目标完成 · $objective"
        else -> "目标 · $objective"
    }.take(70)
}

/** active = 蓝，paused = 黄，complete = 绿。 */
@Composable
private fun goalStatusColor(status: String): Color {
    val dark = MiuixTheme.colorScheme.background.luminanceIsDark()
    return when (status) {
        "paused" -> Warn
        "complete" -> if (dark) Color(0xFF4ADE80) else Color(0xFF17864A)
        else -> Sky
    }
}

/** 目标详情卡：风格与后台 shell 卡片一致（居中、背景渐暗、点外面关闭）。 */
@Composable
fun FloatingGoal(
    goal: GoalState?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCommand: (String) -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
) {
    if (!expanded || goal == null) return
    var confirmClear by remember { mutableStateOf(false) }
    val dot = goalStatusColor(goal.status)
    DetailOverlay(onDismiss = { onExpandedChange(false) }) { close ->
        Surface(
            // surface 在暗色下是纯黑，详情卡用容器色保持一层抬升
            color = MiuixTheme.colorScheme.surfaceContainer,
            contentColor = MiuixTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 12.dp)
                .fillMaxWidth()
                .widthIn(max = 560.dp),
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(dot, CircleShape),
                    )
                    Symbol(
                        MiuixIcons.Symbol.Bookmark,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(16.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        "目标 · ${goalStatusLabel(goal.status)} · 第 ${goal.rounds}${if (goal.maxRounds > 0) "/${goal.maxRounds}" else ""} 轮",
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .weight(1f),
                    )
                    IconButton(onClick = close, modifier = Modifier.size(30.dp)) {
                        Symbol(
                            MiuixIcons.Symbol.Close,
                            contentDescription = "关闭（不会暂停目标）",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    goal.objective,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                if (goal.reason.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MiuixTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when (goal.status) {
                                "paused" -> "暂停原因：${goal.reason}"
                                "complete" -> "完成原因：${goal.reason}"
                                else -> "最近进展：${goal.reason}"
                            },
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    // 两个 TextButton 之间留出正常按钮间距，不要贴在一起
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (goal.status) {
                        "active" -> top.yukonga.miuix.kmp.basic.TextButton(text = "暂停", onClick = { onCommand("pause") })
                        "paused" -> top.yukonga.miuix.kmp.basic.TextButton(text = "恢复", onClick = { onCommand("resume") })
                    }
                    top.yukonga.miuix.kmp.basic.TextButton(
                        text = "清除",
                        onClick = { confirmClear = true },
                        colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColors(
                            textColor = MiuixTheme.colorScheme.error,
                        ),
                    )
                }
                if (footer != null) {
                    Spacer(Modifier.height(4.dp))
                    footer()
                }
            }
        }
    }
    if (confirmClear) {
        AppDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除目标？") },
            text = {
                Text(
                    "清除后不会撤回已经产生的对话，只是不再自动继续这个目标。",
                    style = MiuixTheme.textStyles.footnote1,
                )
            },
            confirmButton = {
                top.yukonga.miuix.kmp.basic.Button(
                    onClick = {

                    confirmClear = false
                    onCommand("clear")
                    },
                    modifier = Modifier,
                    enabled = true,
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(contentColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error),
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        text = "清除目标",
                        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                    )
                }
            },
            dismissButton = {
                top.yukonga.miuix.kmp.basic.Button(
                    onClick = {
                    confirmClear = false
                    },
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
        )
    }
}

@Composable
fun FloatingShells(
    model: AppModel,
    sessionID: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    // 只显示当前会话自己的后台 shell；别的会话在跑命令不在这里弹
    val shells = model.shells.filter { it.sessionID == sessionID }
    if (shells.isEmpty() || !expanded) return

    var confirmStopId by remember { mutableStateOf<String?>(null) }

    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val cardMaxH = screenH * 0.72f

    // 每秒刷新一次已运行时长
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }
    // 每条 shell 的尾部输出：cursor 跟着服务端走，buffer 只留最近的 TAIL_CHARS 个字符
    val tails = remember { mutableStateMapOf<String, ShellTail>() }

    // 打开就一直拉所有 shell 的最新输出（全部展开，不需要手动选）
    LaunchedEffect(expanded, shells.map { it.id }) {
        if (!expanded) return@LaunchedEffect
        while (true) {
            shells.forEach { shell ->
                val prev = tails[shell.id]
                // 第一次先探一下总大小，直接从尾部开始读，不用从头一页页翻
                val anchor = if (prev == null) {
                    val probe = model.loadShellOutput(shell.id, cursor = 0, limit = 1)
                    ((probe?.size ?: 0) - TAIL_BYTES).coerceAtLeast(0)
                } else {
                    prev.cursor
                }
                val page = model.loadShellOutput(shell.id, cursor = anchor, limit = TAIL_BYTES)
                if (page != null) {
                    val text = (if (prev != null && page.cursor > prev.cursor) prev.text else "") + page.output
                    tails[shell.id] = ShellTail(
                        cursor = page.cursor,
                        size = page.size,
                        text = text.takeLast(TAIL_CHARS),
                    )
                }
            }
            kotlinx.coroutines.delay(1500)
        }
    }

    confirmStopId?.let { stopId ->
        val cmd = shells.firstOrNull { it.id == stopId }?.command.orEmpty().trim()
        val short = when {
            cmd.isBlank() -> ""
            cmd.length <= 28 -> cmd
            else -> cmd.take(28).trimEnd() + "…"
        }
        AppDialog(
            onDismissRequest = { confirmStopId = null },
            title = {
                Text(
                    "停止 shell",
                    style = MiuixTheme.textStyles.title4,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    if (short.isNotBlank()) "关闭「$short」这个 shell？"
                    else "关闭这个 shell？",
                )
            },
            confirmButton = {
                top.yukonga.miuix.kmp.basic.Button(
                    onClick = {

                    model.stopShell(stopId)
                    confirmStopId = null
                    },
                    modifier = Modifier,
                    enabled = true,
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(contentColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error),
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        text = "关闭",
                        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                    )
                }
            },
            dismissButton = {
                top.yukonga.miuix.kmp.basic.Button(
                    onClick = {
                    confirmStopId = null
                    },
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
        )
    }

    DetailOverlay(onDismiss = { onExpandedChange(false) }) { close ->
        Surface(
            color = MiuixTheme.colorScheme.surface,
            contentColor = MiuixTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 12.dp)
                .fillMaxWidth()
                .widthIn(max = 560.dp),
        ) {
            Column(Modifier.padding(10.dp).heightIn(max = cardMaxH)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Symbol(
                        MiuixIcons.Symbol.Playlist,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MiuixTheme.colorScheme.primary,
                    )
                    Text(
                        "后台 shell · ${shells.size}",
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .weight(1f),
                    )
                    IconButton(onClick = close, modifier = Modifier.size(30.dp)) {
                        Symbol(
                            MiuixIcons.Symbol.Close,
                            contentDescription = "关闭窗口（不会停止命令）",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                // 全部展开：卡片整体滚动，每条 shell 自己的输出不再折叠。
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    shells.forEach { shell ->
                        ShellBlock(
                            shell = shell,
                            elapsed = elapsedLabel(shell.started, nowMs),
                            output = tails[shell.id]?.text.orEmpty(),
                            truncated = (tails[shell.id]?.size ?: 0) > (tails[shell.id]?.text?.length ?: 0),
                            onStop = { confirmStopId = shell.id },
                        )
                    }
                }
                if (footer != null) {
                    Spacer(Modifier.height(4.dp))
                    footer()
                }
            }
        }
    }
}

@Composable
private fun ShellBlock(
    shell: ShellInfo,
    elapsed: String,
    output: String,
    truncated: Boolean,
    onStop: () -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        // 统一用主题色的竖条：之前按序号轮换颜色（还混了错误红），看起来像状态不一的告警
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent, RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    elapsed,
                    fontFamily = FontFamily.Monospace,
                    fontSize = AndrocTextSize.Badge,
                    lineHeight = AndrocTextSize.BadgeLineHeight,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(50.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    shell.command,
                    fontFamily = FontFamily.Monospace,
                    fontSize = AndrocTextSize.DetailMeta,
                    lineHeight = AndrocTextSize.DetailLineHeight,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onStop, modifier = Modifier.size(28.dp)) {
                    Symbol(
                        MiuixIcons.Symbol.Pause,
                        contentDescription = "停止这个命令",
                        tint = MiuixTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Surface(
                color = MiuixTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 50.dp, end = 2.dp),
            ) {
                Column {
                    if (truncated) {
                        // 前面还有更早的输出：给个提示，别让人以为命令只输出了这些
                        Text(
                            "… 更早的输出已省略",
                            fontFamily = FontFamily.Monospace,
                            fontSize = AndrocTextSize.Badge,
                            lineHeight = AndrocTextSize.BadgeLineHeight,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp),
                        )
                    }
                    // 输出在自己的框里滚动：窗口只有 0.72 屏，长输出不会再被整体挤没
                    Text(
                        output.ifBlank { "（还没有输出）" },
                        fontFamily = FontFamily.Monospace,
                        fontSize = AndrocTextSize.Detail,
                        lineHeight = AndrocTextSize.DetailLineHeight,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** 尾部输出缓存：cursor 是读到的位置，size 是服务端已捕获的总大小。 */
private data class ShellTail(val cursor: Int, val size: Int, val text: String)

/** 每次从服务端读的尾部字节数（服务端按字节分页）。 */
private const val TAIL_BYTES = 256 * 1024

/** 界面里最多保留/渲染的尾部字符数：再多也只是历史，手机上也看不过来。 */
private const val TAIL_CHARS = 24_000

/** 已运行时长：<1 分钟显示 12s，<1 小时显示 3m05s，再长显示 1h02m。 */
private fun elapsedLabel(started: Long, now: Long): String {
    if (started <= 0L) return ""
    val s = ((now - started) / 1000L).coerceAtLeast(0L)
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "%dm%02ds".format(s / 60, s % 60)
        else -> "%dh%02dm".format(s / 3600, (s % 3600) / 60)
    }
}

/** 胶囊里的固定宽度时长：HH:MM:SS，超过 99:59:59 截断，避免长度跳动。 */
private fun pillElapsed(started: Long, now: Long): String {
    if (started <= 0L) return "00:00:00"
    val s = ((now - started) / 1000L).coerceIn(0L, 99L * 3600L + 59L * 60L + 59L)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}
