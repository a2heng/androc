package com.a2heng.androc.ui.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * COUI 自有色板：不依赖 Material3。
 *
 * 角色与 COUI-Kit 0.0.1-alpha12 的 `CouiColorScheme` 对齐：
 * `background` 是页面底色，`surface` 是普通表面，`container` 是菜单/浮层，
 * `card` 是列表卡片（深色下是半透明白，不是实心灰）。
 */
data class CouiColors(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val container: Color,
    val card: Color,
    val surfaceVariant: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val accent: Color,
    val onAccent: Color,
    val error: Color,
)

val CouiLight = CouiColors(
    dark = false,
    background = Color(0xFFF0F1F2),
    surface = Color(0xFFFFFFFF),
    container = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEFEFF2),
    onSurface = Color(0xE6000000),
    onSurfaceVariant = Color(0x8A000000),
    outline = Color(0xFFDCDCE0),
    outlineVariant = Color(0x1F000000),
    accent = Color(0xFF16181C),
    onAccent = Color(0xFFFFFFFF),
    error = Color(0xFFC0323D),
)

val CouiDark = CouiColors(
    dark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1E1E1E),
    container = Color(0xFF333333),
    card = Color(0x1AFFFFFF),
    surfaceVariant = Color(0xFF262626),
    onSurface = Color(0xE6FFFFFF),
    onSurfaceVariant = Color(0x8AFFFFFF),
    outline = Color(0xFF2C2C31),
    outlineVariant = Color(0x33FFFFFF),
    accent = Color(0xFFEDEDEF),
    onAccent = Color(0xFF0B0D10),
    error = Color(0xFFF07178),
)

/** 16sp 正文 / 12sp 标签的 COUI 原生字阶，额外保留 App 自己的标题层级。 */
data class CouiType(
    val title: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val labelSmall: TextStyle,
    /** 顶栏标题：COUI alpha10 起普通顶栏固定 18sp。 */
    val navTitle: TextStyle,
)

val CouiTypes = CouiType(
    title = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    headline = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp),
    body = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
    label = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    navTitle = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 24.sp,
        fontFamily = FontFamily.SansSerif,
    ),
)

val LocalCouiColors = staticCompositionLocalOf { CouiLight }
val LocalCouiType = staticCompositionLocalOf { CouiTypes }

@Composable
fun CouiTheme(
    dark: Boolean = false,
    accent: Color? = null,
    onAccent: Color? = null,
    background: Color? = null,
    surface: Color? = null,
    container: Color? = null,
    card: Color? = null,
    content: @Composable () -> Unit,
) {
    val base = if (dark) CouiDark else CouiLight
    val colors = base.copy(
        accent = accent ?: base.accent,
        onAccent = onAccent ?: base.onAccent,
        background = background ?: base.background,
        surface = surface ?: base.surface,
        container = container ?: base.container,
        card = card ?: base.card,
    )
    // 字阶全部取官方 COUI 的语义排版，不再自己定字号；字段名保留是为了不动调用点。
    val types = CouiType(
        title = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.SheetTitle),
        headline = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.HomeTitle),
        body = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.Search),
        bodySmall = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.ItemSummary),
        label = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.ItemValue),
        labelSmall = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.GroupTitle),
        navTitle = com.itos.coui.text.rememberCouiTextStyle(com.itos.coui.text.CouiTextKind.TopBar),
    )
    CompositionLocalProvider(
        LocalCouiColors provides colors,
        LocalCouiType provides types,
        content = content,
    )
}

object CouiTheme {
    val colors: CouiColors
        @Composable get() = LocalCouiColors.current
    val type: CouiType
        @Composable get() = LocalCouiType.current
}
