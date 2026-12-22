package com.a2heng.androc.ui.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

// ---------------------------------------------------------------------------
// 默认是黑白灰（不抢内容），主题色可在设置里换成 Material You 或预设色。
// 注意：命中率/状态的颜色是语义色（绿=好、红=差），不随主题变。
// ---------------------------------------------------------------------------

val Accent = Color(0xFF8FA3B8)
val Sky = Color(0xFF7DCFFF)
val Warn = Color(0xFFE0AF68)
val Danger = Color(0xFFF07178)

/**
 * 全局只有两档强调色，所有页面（顶栏、底栏、设置、卡片）都用它们，不再各写 alpha：
 *  - [Deep]  深主题色：实心圆按钮、发送键、选中指示
 *  - [Medium] 中强调色：卡片 / 胶囊 / 代码块的浅底（主色与背景按 85% 混合）
 *  - [MediumStrong] 中强调色的深一档：选中项、表头
 */
object AndrocColor {
    val Deep: Color
        @Composable get() = MiuixTheme.colorScheme.primary

    val Medium: Color
        @Composable get() = MiuixTheme.colorScheme.secondaryContainer

    val MediumStrong: Color
        @Composable get() = MiuixTheme.colorScheme.secondaryContainerVariant

    /** Medium 底上的正文色，保证对比度。 */
    val OnMedium: Color
        @Composable get() = MiuixTheme.colorScheme.onSecondaryContainer

    val Soft: Color
        @Composable get() = MiuixTheme.colorScheme.primary

    val Pill: Color
        @Composable get() = MiuixTheme.colorScheme.secondaryContainer

    /** 胶囊卡片内的分隔横线：深色背景稍亮、浅色背景稍浅，统一从这里取。 */
    val CapsuleDivider: Color
        @Composable get() = MiuixTheme.colorScheme.onSurface.copy(
            alpha = if (MiuixTheme.colorScheme.background.luminanceIsDark()) 0.20f else 0.24f,
        )

    /** 列表行卡片底色：深色比页面底稍亮但不刺眼，浅色用柔和灰避免白底上灰块过深。 */
    val RowCard: Color
        @Composable get() = if (MiuixTheme.colorScheme.background.luminanceIsDark()) {
            Color(0xFF303030)
        } else {
            Color(0xFFE9E9E9)
        }

    /** 后台运行角标黄 / 后台完成角标绿：浅色背景下略暗，配白色字；深色背景下略浅，配黑色字。 */
    val StatusWarning: Color
        @Composable get() = if (MiuixTheme.colorScheme.background.luminanceIsDark()) Color(0xFFF2C94C)
        else Color(0xFFC9941A)

    val StatusSuccess: Color
        @Composable get() = if (MiuixTheme.colorScheme.background.luminanceIsDark()) Color(0xFF5ED98B)
        else Color(0xFF1B8A4B)

    val OnStatusBadge: Color
        @Composable get() = if (MiuixTheme.colorScheme.background.luminanceIsDark()) Color.Black
        else Color.White
}

/**
 * 统一字号：点开胶囊后的详情（Git diff / 编辑 / Write / 思考 / 工具输出）都从这里取字号，
 * 需要整体放大或缩小时只改这一处，不要再在各页面写死 9/10/10.5/11sp。
 */
object AndrocTextSize {
    /** 详情正文 / 代码：Git diff、编辑 diff、Write 内容、读取内容、shell 输出、思考正文。 */
    val Detail = 13.sp
    val DetailLineHeight = 19.sp
    /** 详情里的辅助信息（路径、时间、行号、标题摘要）。 */
    val DetailMeta = 12.sp
    val MetaLineHeight = 16.sp
    /** 角标和卡片内操作按钮（复制/展开等）。 */
    val Badge = 11.sp
    val BadgeLineHeight = 14.sp
    /** 聊天胶囊卡片：正文 / 标题 / 角标统一放大，行高一起变高。 */
    val CardBody = 14.5.sp
    val CardTitle = 16.sp
    val CardBadge = 14.sp
    val CardBadgeLineHeight = 18.sp
    val CardLineStep = 21.dp
}

private val DarkAccents = mapOf(
    "blue" to Color(0xFF7AA2F7),
    "purple" to Color(0xFFBB9AF7),
    "orange" to Color(0xFFE0AF68),
    "cyan" to Color(0xFF7DCFFF),
    "green" to Color(0xFF9ECE6A),
    "pink" to Color(0xFFF7768E),
    "red" to Color(0xFFF07178),
    "teal" to Color(0xFF73DACA),
)
private val LightAccents = mapOf(
    "blue" to Color(0xFF2E5AAC),
    "purple" to Color(0xFF6E4BB8),
    "orange" to Color(0xFFA15C00),
    "cyan" to Color(0xFF1B6E84),
    "green" to Color(0xFF3A7D2C),
    "pink" to Color(0xFFB03060),
    "red" to Color(0xFFB3363F),
    "teal" to Color(0xFF0F6F6B),
)

fun themePresetLabel(key: String): String = when (key) {
    "mono" -> "黑白灰（默认）"
    "dynamic" -> "跟随系统取色（Android 12+）"
    "blue" -> "蓝色"
    "purple" -> "紫色"
    "orange" -> "橙色"
    "cyan" -> "青色"
    "green" -> "绿色"
    "pink" -> "粉色"
    "red" -> "红色"
    "teal" -> "青绿"
    else -> key
}

/**
 * 分段选择收窄到自然宽度：每个选项最多 84dp，加 5dp 间距。
 * Miuix 在有空间时会把选项拉满整行，短选项列表会显得又宽又散。
 */
fun Modifier.tabRowWidth(tabCount: Int): Modifier =
    this.widthIn(max = (tabCount * 84 + (tabCount - 1) * 5).dp)

/**
 * 分段选择的统一配色：轨道透明，只有选中项有胶囊底色。
 * Miuix 默认是「灰色轨道 + 白色选中块」，在白底上选中反而像没背景。
 */
@Composable
fun appTabRowColors(): top.yukonga.miuix.kmp.basic.TabRowColors =
    top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
        // 嵌套层：比外层卡片（surfaceContainerHighest）弱一档
        backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        // 选中态直接用强调色本身，而不是它 14% 的淡色：淡色叠在白底上会变成说不清的青绿
        selectedBackgroundColor = MiuixTheme.colorScheme.primary,
        selectedContentColor = MiuixTheme.colorScheme.onPrimary,
    )

/** 设置页色卡用：某个主题色在当前深浅模式下的实际 accent。 */
fun themeAccentColor(key: String, dark: Boolean): Color = when (key) {
    "mono" -> if (dark) Color(0xFFE8EBEF) else Color(0xFF23272E)
    "dynamic" -> if (dark) Color(0xFF8AB4F8) else Color(0xFF1A73E8)
    else -> (if (dark) DarkAccents else LightAccents)[key] ?: (if (dark) Color(0xFF8FA3B8) else Color(0xFF5B6068))
}

/**
 * 命中率刻度：按「未命中概率」分布，越接近 100% 分得越细（99.9 → 99.5 → 99 → 98 → 97 → 95）。
 * 颜色走鲜艳的 绿 → 黄 → 橙 → 红；95% 是底线，再低进入告警区。
 * 所有命中率展示（圆点、柱状图、数字）共用这一套。
 */
private val RATE_STOPS = listOf(
    100.0 to Color(0xFF22C55E), // 鲜绿
    99.9 to Color(0xFF4ADE80),  // 亮绿
    99.5 to Color(0xFF86EFAC),  // 浅绿
    99.0 to Color(0xFFBEF264),  // 黄绿
    98.0 to Color(0xFFFACC15),  // 黄
    97.0 to Color(0xFFFBBF24),  // 琥珀
    95.0 to Color(0xFFF97316),  // 橙（底线）
    90.0 to Color(0xFFEF4444),  // 红
    80.0 to Color(0xFFDC2626),
    0.0 to Color(0xFF991B1B),
)

fun rateColor(rate: Double, dark: Boolean): Color {
    val v = rate.coerceIn(0.0, 100.0)
    var out = RATE_STOPS.last().second
    for (i in 0 until RATE_STOPS.size - 1) {
        val (p0, c0) = RATE_STOPS[i]
        val (p1, c1) = RATE_STOPS[i + 1]
        if (v <= p0 && v >= p1) {
            val k = if (p0 == p1) 0f else ((p0 - v) / (p0 - p1)).toFloat().coerceIn(0f, 1f)
            out = lerp(c0, c1, k)
            break
        }
    }
    if (dark) return out
    // 浅色底整体压暗，避免黄/青在纯白上发灰看不清
    return Color(out.red * 0.72f, out.green * 0.72f, out.blue * 0.72f, out.alpha)
}

/** 上下文占用：越低越好，绿 → 黄 → 红，多档渐变。 */
fun contextUsageColor(pct: Double, dark: Boolean): Color = when {
    pct < 25 -> if (dark) Color(0xFF4ADE80) else Color(0xFF17864A)
    pct < 40 -> if (dark) Color(0xFFA3E635) else Color(0xFF4D7C0F)
    pct < 55 -> if (dark) Color(0xFFFACC15) else Color(0xFF9A6700)
    pct < 68 -> if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)
    pct < 80 -> if (dark) Color(0xFFFB923C) else Color(0xFFC2410C)
    pct < 90 -> if (dark) Color(0xFFF87171) else Color(0xFFC0323D)
    else -> if (dark) Color(0xFFEF4444) else Color(0xFF991B1B)
}

@Composable
fun OcTheme(
    themeMode: String = "mono",
    appearance: String = "system",
    customColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (appearance) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val resources = androidx.compose.ui.platform.LocalResources.current
    // 强调色随模式/预设变化；其余颜色全部交给 Miuix。
    val accent: Color = androidx.compose.runtime.remember(dark, themeMode, customColor, resources) {
        when {
            themeMode == "custom" && customColor != null -> customColor
            themeMode == "dynamic" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                runCatching { Color(resources.getColor(android.R.color.system_accent1_500, null)) }
                    .getOrDefault(if (dark) Color(0xFF8AB4F8) else Color(0xFF1A73E8))
            dark -> DarkAccents[themeMode] ?: Color(0xFFE8EBEF)
            else -> LightAccents[themeMode] ?: Color(0xFF23272E)
        }
    }
    val miuixColors = androidx.compose.runtime.remember(dark, accent) {
        val onAccent = if (accent.luminanceIsDark()) Color.White else Color.Black
        if (dark) {
            top.yukonga.miuix.kmp.theme.darkColorScheme(
                primary = accent,
                onPrimary = onAccent,
                // 默认暗色档位太闷：外层表面提亮，嵌套层仍低一档
                surfaceContainerHigh = Color(0xFF2C2C2C),
                surfaceContainerHighest = Color(0xFF383838),
            )
        } else {
            top.yukonga.miuix.kmp.theme.lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                // 默认浅色档位太淡：外层表面压深，嵌套层仍浅一档
                surfaceContainerHigh = Color(0xFFEDEDED),
                surfaceContainerHighest = Color(0xFFE0E0E0),
            )
        }
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MiuixTheme(colors = miuixColors) {
        // Miuix 弹出层宿主（OverlayDialog / OverlayListPopup 依赖根部 Scaffold）。
        top.yukonga.miuix.kmp.basic.Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        ) {
            content()
        }
    }
}

/** 颜色展示用的 #RRGGBB。 */
fun Color.hex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)
