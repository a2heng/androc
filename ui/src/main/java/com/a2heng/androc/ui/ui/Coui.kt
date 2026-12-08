package com.a2heng.androc.ui.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
                drawLine(tint, Offset(w * 0.26f, h * 0.3f), Offset(w * 0.74f, h * 0.3f), stroke.width, StrokeCap.Round)
                drawRoundRect(
                    tint, topLeft = Offset(w * 0.32f, h * 0.36f),
                    size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.46f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f),
                    style = Stroke(width = stroke.width),
                )
                drawLine(tint, Offset(w * 0.42f, h * 0.22f), Offset(w * 0.58f, h * 0.22f), stroke.width, StrokeCap.Round)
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
    val heightPx = with(LocalDensity.current) { Coui.fieldHeight.roundToPx() }
    Column(modifier) {
        if (label != null) {
            CouiText(
                label,
                style = CouiTheme.type.labelSmall,
                color = Coui.label(),
            )
            Spacer(Modifier.height(6.dp))
        }
        val shape = RoundedCornerShape(Coui.radiusField)
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(Coui.fieldHeight)
                    .background(Coui.surface(), shape)
                    .border(1.dp, Coui.line(), shape)
                    .clickable { open = true }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText(
                    optionLabel(value),
                    style = CouiTheme.type.body,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                CouiGlyph(CouiIcon.ArrowDown)
            }
            if (open) {
                Popup(
                    onDismissRequest = { open = false },
                    properties = PopupProperties(focusable = true),
                    offset = IntOffset(0, heightPx + 6),
                ) {
                    CouiCard(Modifier.width(200.dp), onClick = null) {
                        options.forEachIndexed { index, item ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .height(1.dp)
                                        .background(CouiTheme.colors.outlineVariant),
                                )
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .clickable {
                                        onSelect(item)
                                        open = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CouiText(
                                    optionLabel(item),
                                    style = CouiTheme.type.body,
                                    modifier = Modifier.weight(1f),
                                )
                                if (item == value) CouiGlyph(CouiIcon.Check, tint = Coui.accent())
                            }
                        }
                    }
                }
            }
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
    icon: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(Coui.radiusField)
    Row(
        modifier
            .fillMaxWidth()
            .height(Coui.fieldHeight)
            .clip(shape)
            .background(if (enabled) Coui.accent() else CouiTheme.colors.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(8.dp))
        }
        CouiText(
            text,
            style = CouiTheme.type.label,
            color = if (enabled) Coui.onAccent() else Coui.label(),
        )
    }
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

/** COUI 输入框：surfaceVariant 底 + 极淡描边，占满整行。 */
@Composable
fun CouiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    password: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            CouiText(
                label,
                style = CouiTheme.type.labelSmall,
                color = Coui.label(),
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        val shape = RoundedCornerShape(Coui.radiusField)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(CouiTheme.colors.surfaceVariant)
                .border(1.dp, CouiTheme.colors.outlineVariant, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = CouiTheme.type.body.copy(color = CouiTheme.colors.onSurface),
                cursorBrush = SolidColor(Coui.accent()),
                visualTransformation = if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/* -------------------------------------------------------------------- item */

@Composable
fun CouiListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            CouiText(title)
            if (subtitle != null) {
                CouiText(
                    subtitle,
                    style = CouiTheme.type.bodySmall,
                    color = Coui.label(),
                    maxLines = 2,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/* ------------------------------------------------------------------ switch */

@Composable
fun CouiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackW = 46.dp
    val trackH = 28.dp
    val thumb = 22.dp
    val padding = 3.dp
    // 行点击和开关点击都走同一个状态，滑块用动画移动，不是瞬间跳过去。
    val offset by androidx.compose.animation.core.animateDpAsState(
        if (checked) trackW - thumb - padding * 2 else 0.dp,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 160),
        label = "coui-switch-thumb",
    )
    val trackColor by androidx.compose.animation.animateColorAsState(
        if (checked) Coui.accent() else CouiTheme.colors.outline,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 160),
        label = "coui-switch-track",
    )
    Box(
        modifier
            .size(trackW, trackH)
            .clip(CircleShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = padding)
                .offset(x = offset)
                .size(thumb)
                .shadow(1.5.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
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

/** 弹窗底部操作按钮：胶囊形，主操作用强调色填充（对齐 COUI Dialog 的 action 规范）。 */
@Composable
fun CouiActionButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .clip(shape)
            .then(
                when {
                    !enabled -> Modifier
                    primary -> Modifier.background(Coui.accent())
                    else -> Modifier
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        CouiText(
            text,
            style = CouiTheme.type.label,
            color = when {
                !enabled -> Coui.label()
                primary -> Coui.onAccent()
                else -> Coui.accent()
            },
        )
    }
}

@Composable
fun CouiTextButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Coui.accent(),
    filled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .clip(shape)
            .then(
                if (filled) Modifier
                    .background(CouiTheme.colors.surfaceVariant)
                    .border(1.dp, CouiTheme.colors.outlineVariant, shape)
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        CouiText(text, style = CouiTheme.type.label, color = color)
    }
}

@Composable
fun CouiIconButton(
    icon: CouiIcon,
    modifier: Modifier = Modifier,
    tint: Color = Coui.label(),
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .size(36.dp)
            .clip(shape)
            .background(CouiTheme.colors.surfaceVariant)
            .border(1.dp, CouiTheme.colors.outlineVariant, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CouiGlyph(icon, tint = tint, size = 18)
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

/* ------------------------------------------------------------------ dialog */

@Composable
fun CouiDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(Coui.radiusDialog)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(CouiTheme.colors.surface)
                    .border(1.dp, CouiTheme.colors.outlineVariant, shape)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                CouiText(title, style = CouiTheme.type.title)
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

/* -------------------------------------------------------------------- chip */

@Composable
fun CouiChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .clip(shape)
            .background(
                if (selected) CouiTheme.colors.accent else CouiTheme.colors.surfaceVariant,
            )
            .border(
                1.dp,
                if (selected) CouiTheme.colors.accent else CouiTheme.colors.outlineVariant,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        CouiText(
            text,
            style = CouiTheme.type.label,
            color = if (selected) CouiTheme.colors.onAccent else CouiTheme.colors.onSurface,
        )
    }
}

/** COUI 的细进度条（不确定态，用于首次启动/解压）。 */
@Composable
fun CouiProgressBar(modifier: Modifier = Modifier) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "coui-progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1100),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "coui-progress-phase",
    )
    val track = CouiTheme.colors.surfaceVariant
    val accent = CouiTheme.colors.accent
    androidx.compose.foundation.Canvas(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp)),
    ) {
        drawRect(track)
        val w = size.width * 0.36f
        val x = (size.width + w) * phase - w
        drawRoundRect(
            color = accent,
            topLeft = androidx.compose.ui.geometry.Offset(x, 0f),
            size = androidx.compose.ui.geometry.Size(w, size.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
        )
    }
}

/* -------------------------------------------------------------- segmented */

/**
 * COUI 胶囊分段选择器（普通填色版，API 26+）。
 * 40dp 高、4dp 内边距，指示器是白色半透明，选中项文字用 onSurface。
 */
@Composable
fun CouiSegmented(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    val colors = CouiTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    val index = selectedIndex.coerceIn(labels.indices)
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
                        style = CouiTheme.type.label,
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
    Dialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = onCancel != null,
            dismissOnClickOutside = false,
        ),
    ) {
        CouiCard(Modifier.width(220.dp), opaque = true) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CouiSpinner(size = 30)
                Spacer(Modifier.height(14.dp))
                CouiText(
                    text,
                    style = CouiTheme.type.bodySmall,
                    color = CouiTheme.colors.onSurfaceVariant,
                )
                if (onCancel != null) {
                    Spacer(Modifier.height(10.dp))
                    CouiTextButton("取消", filled = false, onClick = onCancel)
                }
            }
        }
    }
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
