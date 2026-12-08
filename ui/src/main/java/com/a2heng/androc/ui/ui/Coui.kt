package com.a2heng.androc.ui.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.itos.coui.menu.couiMenuAnchor

/**
 * COUI 基础组件：全部自绘（Box/Canvas/Popup/BasicText），不使用 Material 组件的
 * 外观。颜色和字阶暂时从 MaterialTheme 读取，后续可切到 CouiTheme。
 */
object Coui {
    val fieldHeight = 48.dp
    val radiusField = 14.dp
    val radiusCard = 18.dp
    val radiusDialog = 24.dp
    val gap = 8.dp
    val pad = 16.dp
    val screenPad = 20.dp

    @Composable
    fun label() = CouiTheme.colors.onSurfaceVariant
    @Composable
    fun surface() = CouiTheme.colors.surface
    @Composable
    fun line() = CouiTheme.colors.outline
    @Composable
    fun accent() = CouiTheme.colors.accent
    @Composable
    fun onAccent() = CouiTheme.colors.onAccent
}

/* ------------------------------------------------------------------- icons */

enum class CouiIcon {
    ArrowDown, Check, Close, Back, Terminal, Lock, Delete, CheckCircle, More, Server,
    ChevronRight, Scan, Camera, Link, Wifi, Cloud, Phone, Send,
}

@Composable
fun CouiGlyph(icon: CouiIcon, tint: Color = Coui.label(), size: Int = 18, modifier: Modifier = Modifier) {
    // 官方库已有的图标直接用官方矢量，其余保留自绘。
    val official = when (icon) {
        CouiIcon.Back -> com.itos.coui.icons.CouiIcons.Filled.Back
        CouiIcon.ChevronRight -> com.itos.coui.icons.CouiIcons.Filled.Next
        CouiIcon.Close -> com.itos.coui.icons.CouiIcons.Filled.Close
        CouiIcon.More -> com.itos.coui.icons.CouiIcons.Filled.More
        else -> null
    }
    if (official != null) {
        androidx.compose.material3.Icon(
            official,
            contentDescription = null,
            tint = tint,
            modifier = modifier.size(size.dp),
        )
        return
    }
    Canvas(modifier.size(size.dp)) {
        val w = this.size.width
        val h = this.size.height
        // 0.12 在 18dp 下接近 2.2px，偏粗；0.09 ≈ 1.6px，接近 Material 图标的粗细
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        when (icon) {
            CouiIcon.ArrowDown -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.38f), Offset(w * 0.5f, h * 0.66f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.66f), Offset(w * 0.78f, h * 0.38f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Check -> {
                drawLine(tint, Offset(w * 0.2f, h * 0.52f), Offset(w * 0.42f, h * 0.74f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.42f, h * 0.74f), Offset(w * 0.82f, h * 0.28f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Close -> {
                drawLine(tint, Offset(w * 0.26f, h * 0.26f), Offset(w * 0.74f, h * 0.74f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.74f, h * 0.26f), Offset(w * 0.26f, h * 0.74f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Back -> {
                drawLine(tint, Offset(w * 0.62f, h * 0.24f), Offset(w * 0.34f, h * 0.5f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.5f), Offset(w * 0.62f, h * 0.76f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Terminal -> {
                drawRoundRect(
                    tint, topLeft = Offset(w * 0.16f, h * 0.2f),
                    size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.12f),
                    style = Stroke(width = stroke.width),
                )
                drawLine(tint, Offset(w * 0.3f, h * 0.42f), Offset(w * 0.42f, h * 0.5f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.42f, h * 0.5f), Offset(w * 0.3f, h * 0.58f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.5f, h * 0.58f), Offset(w * 0.68f, h * 0.58f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Lock -> {
                drawRoundRect(
                    tint, topLeft = Offset(w * 0.24f, h * 0.44f),
                    size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.38f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.1f),
                    style = Stroke(width = stroke.width),
                )
                drawArc(
                    tint, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(w * 0.34f, h * 0.2f),
                    size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.4f),
                    style = Stroke(width = stroke.width, cap = StrokeCap.Round),
                )
            }
            CouiIcon.Delete -> {
                // 标准垃圾桶：提手 + 盖线 + 略微收窄的桶身 + 两条内线。
                drawLine(tint, Offset(w * 0.2f, h * 0.28f), Offset(w * 0.8f, h * 0.28f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.4f, h * 0.2f), Offset(w * 0.6f, h * 0.2f), stroke.width, StrokeCap.Round)
                val body = Path().apply {
                    moveTo(w * 0.3f, h * 0.34f)
                    lineTo(w * 0.7f, h * 0.34f)
                    lineTo(w * 0.66f, h * 0.8f)
                    quadraticTo(w * 0.655f, h * 0.86f, w * 0.6f, h * 0.86f)
                    lineTo(w * 0.4f, h * 0.86f)
                    quadraticTo(w * 0.345f, h * 0.86f, w * 0.34f, h * 0.8f)
                    close()
                }
                drawPath(body, tint, style = Stroke(width = stroke.width, join = StrokeJoin.Round))
                drawLine(tint, Offset(w * 0.44f, h * 0.44f), Offset(w * 0.45f, h * 0.74f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.56f, h * 0.44f), Offset(w * 0.55f, h * 0.74f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.CheckCircle -> {
                drawCircle(tint, radius = w * 0.36f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(width = stroke.width))
                drawLine(tint, Offset(w * 0.34f, h * 0.5f), Offset(w * 0.46f, h * 0.64f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.46f, h * 0.64f), Offset(w * 0.68f, h * 0.38f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.ChevronRight -> {
                drawLine(tint, Offset(w * 0.4f, h * 0.26f), Offset(w * 0.64f, h * 0.5f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.5f), Offset(w * 0.4f, h * 0.74f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Server -> {
                val barW = w * 0.56f
                val barH = h * 0.1f
                for (i in 0..2) {
                    drawRoundRect(
                        tint,
                        topLeft = Offset((w - barW) / 2f, h * (0.26f + i * 0.22f)),
                        size = androidx.compose.ui.geometry.Size(barW, barH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barH / 2f),
                    )
                }
            }
            CouiIcon.More -> {
                drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.26f))
                drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.5f))
                drawCircle(tint, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.74f))
            }
            CouiIcon.Scan -> {
                val l = w * 0.16f
                val r = w * 0.84f
                val t = h * 0.16f
                val b = h * 0.84f
                val arm = w * 0.18f
                for (corner in listOf(
                    floatArrayOf(l, t, 1f, 1f), floatArrayOf(r, t, -1f, 1f),
                    floatArrayOf(l, b, 1f, -1f), floatArrayOf(r, b, -1f, -1f),
                )) {
                    val x = corner[0]
                    val y = corner[1]
                    val dx = corner[2]
                    val dy = corner[3]
                    drawLine(tint, Offset(x, y), Offset(x + arm * dx, y), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(x, y), Offset(x, y + arm * dy), stroke.width, StrokeCap.Round)
                }
                drawLine(tint, Offset(w * 0.26f, h * 0.5f), Offset(w * 0.74f, h * 0.5f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Camera -> {
                drawRoundRect(
                    tint, topLeft = Offset(w * 0.14f, h * 0.3f),
                    size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.5f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.1f),
                    style = Stroke(width = stroke.width),
                )
                drawCircle(tint, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.55f), style = Stroke(width = stroke.width))
                drawLine(tint, Offset(w * 0.34f, h * 0.3f), Offset(w * 0.4f, h * 0.2f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.4f, h * 0.2f), Offset(w * 0.6f, h * 0.2f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.6f, h * 0.2f), Offset(w * 0.66f, h * 0.3f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Link -> {
                rotate(45f, Offset(w * 0.5f, h * 0.5f)) {
                    // 两个完整的环：轴向重叠约 40%，再沿垂直方向各错开 0.03，
                    // 交叠区域自然形成一个椭圆轨道，读起来是扣在一起的两节链子。
                    drawRoundRect(
                        tint, topLeft = Offset(w * 0.18f, h * 0.32f),
                        size = androidx.compose.ui.geometry.Size(w * 0.4f, h * 0.3f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.15f),
                        style = Stroke(width = stroke.width),
                    )
                    drawRoundRect(
                        tint, topLeft = Offset(w * 0.42f, h * 0.38f),
                        size = androidx.compose.ui.geometry.Size(w * 0.4f, h * 0.3f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.15f),
                        style = Stroke(width = stroke.width),
                    )
                }
            }
            CouiIcon.Wifi -> {
                // 同心扇形：两段弧和圆点共用同一个圆心，半径等距，否则看起来
                // 像少画了一笔、间距不匀。
                val cx = w * 0.5f
                val cy = h * 0.78f
                for (r in floatArrayOf(h * 0.2f, h * 0.35f, h * 0.5f)) {
                    drawArc(
                        tint, startAngle = 225f, sweepAngle = 90f, useCenter = false,
                        topLeft = Offset(cx - r, cy - r),
                        size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                        style = Stroke(width = stroke.width, cap = StrokeCap.Round),
                    )
                }
                drawCircle(tint, radius = w * 0.06f, center = Offset(cx, cy))
            }
            CouiIcon.Cloud -> {
                // 只画外轮廓：三个圆叠在内部会露出交叉的线，看起来是乱的
                val path = Path().apply {
                    moveTo(w * 0.18f, h * 0.66f)
                    cubicTo(w * 0.04f, h * 0.66f, w * 0.04f, h * 0.46f, w * 0.2f, h * 0.46f)
                    cubicTo(w * 0.16f, h * 0.28f, w * 0.36f, h * 0.22f, w * 0.44f, h * 0.34f)
                    cubicTo(w * 0.5f, h * 0.16f, w * 0.74f, h * 0.2f, w * 0.72f, h * 0.4f)
                    cubicTo(w * 0.9f, h * 0.38f, w * 0.94f, h * 0.6f, w * 0.8f, h * 0.66f)
                    close()
                }
                drawPath(path, tint, style = Stroke(width = stroke.width, join = StrokeJoin.Round))
            }
            CouiIcon.Phone -> {
                drawRoundRect(
                    tint, topLeft = Offset(w * 0.3f, h * 0.14f),
                    size = androidx.compose.ui.geometry.Size(w * 0.4f, h * 0.72f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.1f),
                    style = Stroke(width = stroke.width),
                )
                drawLine(tint, Offset(w * 0.44f, h * 0.76f), Offset(w * 0.56f, h * 0.76f), stroke.width, StrokeCap.Round)
            }
            CouiIcon.Send -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.78f, h * 0.22f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.44f, h * 0.22f), Offset(w * 0.78f, h * 0.22f), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.78f, h * 0.56f), stroke.width, StrokeCap.Round)
            }
        }
    }
}

/* -------------------------------------------------------------------- text */

@Composable
fun CouiText(
    text: String,
    style: TextStyle = CouiTheme.type.body,
    color: Color = CouiTheme.colors.onSurface,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    BasicText(
        text = text,
        style = style.copy(color = color, textAlign = textAlign ?: TextAlign.Unspecified),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/* ------------------------------------------------------------------ select */

@Composable
fun CouiSelect(
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    label: String? = null,
    modifier: Modifier = Modifier,
    optionLabel: (String) -> String = { it },
) {
    var open by remember { mutableStateOf(false) }
    // 官方菜单锚点：点击位置决定菜单弹出的位置。
    val anchor = com.itos.coui.menu.rememberCouiMenuAnchor(horizontalMargin = 16.dp)
    Column(modifier) {
        if (label != null) {
            CouiText(
                label,
                style = CouiTheme.type.labelSmall,
                color = Coui.label(),
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
        }
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(CouiTheme.colors.surface)
                .border(1.dp, CouiTheme.colors.outlineVariant, shape)
                .couiMenuAnchor(anchor),
        ) {
            // 和普通输入框同一个外观：官方 COUI TextField（只读）+ 行尾箭头。
            com.itos.coui.textfield.TextField(
                modifier = Modifier.fillMaxWidth(),
                value = optionLabel(value),
                onValueChange = {},
                readOnly = true,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 12.dp,
                    vertical = 12.dp,
                ),
                textStyle = CouiTheme.type.label,
                trailing = { CouiGlyph(CouiIcon.ArrowDown, tint = Coui.label(), size = 16) },
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clickable { anchor.open { open = true } },
            )
            com.itos.coui.menu.Menu(
                expanded = open,
                onDismissRequest = { open = false },
                anchor = anchor,
                items = options.map { option ->
                    com.itos.coui.menu.CouiMenuItem(
                        value = option,
                        text = optionLabel(option),
                        selected = option == value,
                    )
                },
                onItemClick = { item ->
                    open = false
                    onSelect(item.value)
                },
            )
        }
    }
}

/* ------------------------------------------------------------------ button */

@Composable
fun CouiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // 官方 COUI 主按钮（只有文字，没有图标槽）。
    com.itos.coui.button.Button(
        modifier = modifier.fillMaxWidth(),
        text = text,
        onClick = onClick,
        enabled = enabled,
        style = com.itos.coui.button.CouiButtonStyle.Primary,
    )
}

/* -------------------------------------------------------------------- card */

@Composable
fun CouiCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    opaque: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Coui.radiusCard)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            // 页面卡片保持实色：深色主题下透出背景会让输入区/本机卡片显得脏。
            .background(if (opaque) CouiTheme.colors.surfaceVariant else CouiTheme.colors.surface)
            .border(1.dp, CouiTheme.colors.outlineVariant, shape)
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** 弹窗/页面里的内嵌分组：比卡片浅一层的实色块，行之间自己加分隔线。 */
@Composable
fun CouiGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CouiTheme.colors.surfaceVariant),
        content = content,
    )
}

@Composable
fun CouiSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        CouiText(
            title,
            style = CouiTheme.type.label,
            color = Coui.label(),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        CouiCard(content = content)
    }
}

/* ------------------------------------------------------------------- input */

/** COUI 输入框：官方 TextField，占满整行。 */
@Composable
fun CouiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 6,
    password: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
    visualTransformation: VisualTransformation? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val source = interactionSource ?: remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    Column(modifier) {
        if (label != null) {
            CouiText(
                label,
                style = CouiTheme.type.labelSmall,
                color = Coui.label(),
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(CouiTheme.colors.surface)
                // 强调色描边只在输入聚焦时出现。
                .border(1.dp, if (focused) Coui.accent() else CouiTheme.colors.outlineVariant, shape),
        ) {
            com.itos.coui.textfield.TextField(
                modifier = Modifier.fillMaxWidth(),
                value = value,
                onValueChange = onValueChange,
                minLines = 1,
                maxLines = if (singleLine) 1 else maxLines.coerceAtLeast(1),
                keyboardOptions = keyboardOptions,
                // 比默认 16dp 更紧凑：窄列（端口、协议）里长数字/地址才不会被裁掉。
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 12.dp,
                    vertical = 12.dp,
                ),
                textStyle = CouiTheme.type.label,
                visualTransformation = visualTransformation ?: if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                interactionSource = source,
                placeholder = placeholder,
                trailing = trailing,
            )
        }
    }
}

/** 二/三选一的方块磁贴：选中的用强调色描边和文字，其余是比卡片略亮的一块表面。 */
@Composable
fun CouiChoiceTiles(
    titles: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitles: List<String> = emptyList(),
) {
    val dark = CouiTheme.colors.dark
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        titles.forEachIndexed { index, title ->
            val active = index == selected
            val border by androidx.compose.animation.animateColorAsState(
                if (active) CouiTheme.colors.accent
                else if (dark) CouiTheme.colors.outlineVariant.copy(alpha = 0.5f)
                else CouiTheme.colors.outline,
                label = "tile-border",
            )
            val fg by androidx.compose.animation.animateColorAsState(
                if (active) CouiTheme.colors.accent else CouiTheme.colors.onSurface,
                label = "tile-fg",
            )
            val bg by androidx.compose.animation.animateColorAsState(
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
                CouiText(
                    title,
                    style = CouiTheme.type.bodySmall,
                    color = fg,
                    maxLines = 1,
                )
                val subtitle = subtitles.getOrElse(index) { "" }
                if (subtitle.isNotEmpty()) {
                    CouiText(
                        subtitle,
                        style = CouiTheme.type.labelSmall,
                        color = if (active) fg else Coui.label(),
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/* -------------------------------------------------------------------- item */

/** 官方 COUI 列表行：标题 + 可选说明 + 行尾内容，整行可点。 */
@Composable
fun CouiListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    com.itos.coui.layout.Item(
        modifier = modifier,
        icon = leading,
        summary = if (subtitle != null) {
            {
                com.itos.coui.text.Text(
                    text = subtitle,
                    kind = com.itos.coui.text.CouiTextKind.ItemSummary,
                )
            }
        } else {
            null
        },
        trailing = { trailing?.invoke() },
        onClick = onClick,
        title = {
            com.itos.coui.text.Text(
                text = title,
                kind = com.itos.coui.text.CouiTextKind.ItemTitle,
            )
        },
    )
}

/* ------------------------------------------------------------------ switch */

@Composable
fun CouiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 官方 COUI 开关：自带滑动/拖动动画与触觉反馈。
    com.itos.coui.switch.Switch(
        modifier = modifier,
        checked = checked,
        onCheckedChange = onCheckedChange,
    )
}

@Composable
fun CouiSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    CouiListItem(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        // 整行都能点，和系统设置一致；开关自己也会吃掉点击，不会触发两次。
        onClick = { onCheckedChange(!checked) },
        trailing = { CouiSwitch(checked, onCheckedChange) },
    )
}

/* ------------------------------------------------------------ text button */

/** 弹窗底部操作按钮：官方 COUI 胶囊按钮，主操作走 Primary，destructive 用错误色文字。 */
@Composable
fun CouiActionButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val style = when {
        primary -> com.itos.coui.button.CouiButtonStyle.Primary
        else -> com.itos.coui.button.CouiButtonStyle.Secondary
    }
    val colors = if (destructive) {
        val base = com.itos.coui.button.CouiButtonDefaults.secondaryColors()
        base.copy(
            content = CouiTheme.colors.error,
            disabledContent = CouiTheme.colors.error.copy(alpha = 0.4f),
        )
    } else {
        when (style) {
            com.itos.coui.button.CouiButtonStyle.Primary ->
                com.itos.coui.button.CouiButtonDefaults.primaryColors()
            else -> com.itos.coui.button.CouiButtonDefaults.secondaryColors()
        }
    }
    com.itos.coui.button.Button(
        modifier = modifier,
        text = text,
        onClick = onClick,
        enabled = enabled,
        style = style,
        colors = colors,
    )
}

@Composable
fun CouiTextButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Coui.accent(),
    filled: Boolean = true,
    onClick: () -> Unit,
) {
    // 官方 COUI 胶囊按钮：filled = Secondary（带底色），否则 Transparent。
    // color 参数官方不支持单独染色，保留签名兼容调用点。
    com.itos.coui.button.Button(
        modifier = modifier,
        text = text,
        onClick = onClick,
        style = if (filled) {
            com.itos.coui.button.CouiButtonStyle.Secondary
        } else {
            com.itos.coui.button.CouiButtonStyle.Transparent
        },
    )
}

@Composable
fun CouiIconButton(
    icon: CouiIcon,
    modifier: Modifier = Modifier,
    tint: Color = Coui.label(),
    filled: Boolean = true,
    onClick: () -> Unit,
) {
    CouiIconButton(modifier, tint, filled, onClick) { CouiGlyph(icon, tint = tint, size = 18) }
}

/** 同一个按钮外壳，换成 Material 图标（官方图标资源更完整，比如垃圾桶）。 */
@Composable
fun CouiIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = Coui.label(),
    filled: Boolean = true,
    onClick: () -> Unit,
) {
    CouiIconButton(modifier, tint, filled, onClick) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CouiIconButton(
    modifier: Modifier,
    tint: Color,
    filled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .size(36.dp)
            .clip(shape)
            .then(
                if (filled) {
                    Modifier
                        .background(CouiTheme.colors.surfaceVariant)
                        .border(1.dp, CouiTheme.colors.outlineVariant, shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/* ----------------------------------------------------------------- spinner */

@Composable
fun CouiSpinner(size: Int = 16, color: Color = Coui.accent()) {
    Canvas(Modifier.size(size.dp)) {
        val stroke = this.size.width * 0.12f
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 280f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/* -------------------------------------------------------------- segmented */

/**
 * COUI 胶囊分段选择器：API 34+ 直接用官方 SegmentedControl，
 * 31–33 用同外观的滑块等价实现（官方组件本身要求 34+）。
 */
@Composable
fun CouiSegmented(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    val index = selectedIndex.coerceIn(labels.indices)
    if (android.os.Build.VERSION.SDK_INT >= 34) {
        com.itos.coui.segmentbutton.SegmentedControl(
            modifier = modifier,
            labels = labels,
            selectedIndex = index,
            onSelected = onSelected,
        )
        return
    }
    val colors = CouiTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(if (colors.dark) Color(0x1FFFFFFF) else Color(0x0F000000))
            .padding(4.dp),
    ) {
        val cell = maxWidth / labels.size
        val offset by androidx.compose.animation.core.animateDpAsState(
            targetValue = cell * index,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = 0.78f,
                stiffness = 420f,
            ),
            label = "coui-segment",
        )
        Box(
            Modifier
                .offset(x = offset)
                .width(cell)
                .fillMaxHeight()
                .clip(shape)
                .background(if (colors.dark) Color(0x33FFFFFF) else Color(0xB2FFFFFF)),
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelected(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    CouiText(
                        label,
                        style = CouiTheme.type.labelSmall,
                        color = if (i == index) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------- tag */

@Composable
fun CouiTag(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = CouiTheme.colors.onSurfaceVariant,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        CouiText(text, style = CouiTheme.type.labelSmall, color = color, maxLines = 1)
    }
}

/* ----------------------------------------------------------- loading dialog */

/** COUI alpha11 的 LoadingDialog：居中转圈 + 单行提示，默认不可点外关闭。 */
@Composable
fun CouiLoadingDialog(
    text: String,
    onCancel: (() -> Unit)? = null,
) {
    com.itos.coui.dialog.LoadingDialog(
        visible = true,
        message = text,
        onDismissRequest = onCancel,
    )
}

/** 和 CouiField 同高（48dp）的次级按钮，用来把「扫码」对齐到端口/协议输入框。 */
@Composable
fun CouiFieldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: CouiIcon? = null,
) {
    val shape = RoundedCornerShape(Coui.radiusField)
    Row(
        modifier
            .height(Coui.fieldHeight)
            .clip(shape)
            .background(CouiTheme.colors.surface)
            .border(1.dp, CouiTheme.colors.outline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            CouiGlyph(icon, tint = CouiTheme.colors.accent, size = 17)
            Spacer(Modifier.width(6.dp))
        }
        CouiText(text, style = CouiTheme.type.label, color = CouiTheme.colors.onSurface, maxLines = 1)
    }
}
