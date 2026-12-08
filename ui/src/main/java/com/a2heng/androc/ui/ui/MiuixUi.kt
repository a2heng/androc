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
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.layout.onGloballyPositioned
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
    // 官方 Miuix Text，样式由我们传（保持现有字阶），其余交给库。
    top.yukonga.miuix.kmp.basic.Text(
        text = text,
        modifier = modifier,
        color = color,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = style,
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
    val heightPx = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val state = androidx.compose.foundation.text.input.rememberTextFieldState(optionLabel(value))
    androidx.compose.runtime.LaunchedEffect(value) {
        val shown = optionLabel(value)
        if (state.text.toString() != shown) {
            state.setTextAndPlaceCursorAtEnd(shown)
        }
    }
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
                .onGloballyPositioned { heightPx.intValue = it.size.height },
        ) {
            top.yukonga.miuix.kmp.basic.TextField(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                readOnly = true,
                trailingIcon = { CouiGlyph(CouiIcon.ArrowDown, tint = Coui.label(), size = 16) },
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clickable { open = true },
            )
            if (open) {
                Popup(
                    onDismissRequest = { open = false },
                    properties = PopupProperties(focusable = true),
                    offset = IntOffset(0, heightPx.intValue + 6),
                ) {
                    top.yukonga.miuix.kmp.basic.Card {
                        options.forEach { option ->
                            top.yukonga.miuix.kmp.basic.BasicComponent(
                                title = optionLabel(option),
                                onClick = {
                                    open = false
                                    onSelect(option)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Miuix 风格的下拉菜单：触发控件 + Popup 里的 Card/BasicComponent 列表。
 * 不再依赖 COUI 的菜单锚点；菜单出现的位置就是触发控件下方。
 */
@Composable
fun CouiPopupMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    header: String? = null,
    selected: String? = null,
    trigger: @Composable () -> Unit,
) {
    var anchorSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(modifier.onGloballyPositioned { anchorSize = it.size }) {
        trigger()
        if (expanded) {
            Popup(
                onDismissRequest = onDismiss,
                properties = PopupProperties(focusable = true),
                offset = IntOffset(0, anchorSize.height),
            ) {
                top.yukonga.miuix.kmp.basic.Card(Modifier.width(240.dp)) {
                    if (header != null) {
                        CouiText(
                            header,
                            style = CouiTheme.type.labelSmall,
                            color = Coui.label(),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                        )
                    }
                    items.forEach { (value, label) ->
                        top.yukonga.miuix.kmp.basic.BasicComponent(
                            title = label,
                            onClick = {
                                onDismiss()
                                onSelect(value)
                            },
                            endActions = if (value == selected) {
                                {
                                    CouiGlyph(CouiIcon.Check, tint = Coui.accent(), size = 16)
                                }
                            } else {
                                null
                            },
                        )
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
) {
    // 官方 COUI 主按钮（只有文字，没有图标槽）。
    top.yukonga.miuix.kmp.basic.Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColorsPrimary(),
    ) {
        top.yukonga.miuix.kmp.basic.Text(
            text = text,
            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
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
    // 官方 Miuix Card；opaque 参数为兼容旧调用保留，颜色由 Miuix 主题决定。
    top.yukonga.miuix.kmp.basic.Card(
        modifier = modifier,
        onClick = onClick,
        content = content,
    )
}

/** 弹窗/页面里的内嵌分组：官方 Miuix Card，去掉内部留白由调用方自己排。 */
@Composable
fun CouiGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = modifier,
        insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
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
    val state = androidx.compose.foundation.text.input.rememberTextFieldState(value)
    // 外部值变化（换服务器、清空）时同步进 Miuix 的 TextFieldState。
    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != value) onValueChange(text)
        }
    }
    Column(modifier) {
        if (label != null) {
            CouiText(
                label,
                style = CouiTheme.type.labelSmall,
                color = Coui.label(),
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
        }
        top.yukonga.miuix.kmp.basic.TextField(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            label = placeholder.orEmpty(),
            useLabelAsPlaceholder = true,
            keyboardOptions = keyboardOptions,
            lineLimits = if (singleLine) {
                androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
            } else {
                androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(
                    maxHeightInLines = maxLines.coerceAtLeast(1),
                )
            },
            trailingIcon = trailing,
            interactionSource = interactionSource,
            // Miuix 没有 visualTransformation，密码用输出变换打成圆点。
            outputTransformation = if (password) {
                androidx.compose.foundation.text.input.OutputTransformation {
                    if (length > 0) replace(0, length, "•".repeat(length))
                }
            } else {
                null
            },
        )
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
    top.yukonga.miuix.kmp.basic.BasicComponent(
        modifier = modifier,
        title = title,
        summary = subtitle,
        startAction = leading,
        endActions = if (trailing != null) {
            { trailing() }
        } else {
            null
        },
        onClick = onClick,
    )
}

/* ------------------------------------------------------------------ switch */

@Composable
fun CouiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 官方 Miuix 开关。
    top.yukonga.miuix.kmp.basic.Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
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
    top.yukonga.miuix.kmp.basic.Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = when {
            destructive -> top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(
                contentColor = CouiTheme.colors.error,
            )
            primary -> top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColorsPrimary()
            else -> top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors()
        },
    ) {
        top.yukonga.miuix.kmp.basic.Text(
            text = text,
            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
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
    top.yukonga.miuix.kmp.basic.TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
    )
}

@Composable
fun CouiIconButton(
    icon: CouiIcon,
    modifier: Modifier = Modifier,
    tint: Color = Coui.accent(),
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
    tint: Color = Coui.accent(),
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
    top.yukonga.miuix.kmp.basic.IconButton(
        onClick = onClick,
        modifier = modifier,
        backgroundColor = if (filled) {
            CouiTheme.colors.accent.copy(alpha = 0.10f)
        } else {
            Color.Unspecified
        },
        cornerRadius = 10.dp,
        minHeight = 36.dp,
        minWidth = 36.dp,
    ) {
        content()
    }
}

/* ----------------------------------------------------------------- spinner */

@Composable
fun CouiSpinner(size: Int = 16, color: Color = Coui.accent()) {
    // 官方 Miuix 圆形进度（不确定态）。
    top.yukonga.miuix.kmp.basic.CircularProgressIndicator(
        modifier = Modifier.size(size.dp),
        progress = null,
        size = size.dp,
    )
}

/* -------------------------------------------------------------- segmented */

/**
 * 胶囊组合按钮：官方 Miuix TabRow，内部滑块跟随选择移动。
 */
@Composable
fun CouiSegmented(
    labels: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    top.yukonga.miuix.kmp.basic.TabRow(
        tabs = labels,
        selectedTabIndex = selectedIndex.coerceIn(labels.indices),
        onTabSelected = onSelected,
        modifier = modifier,
    )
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
    val shape = RoundedCornerShape(24.dp)
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = onCancel != null,
            dismissOnClickOutside = false,
        ),
    ) {
        Column(
            Modifier
                .clip(shape)
                .background(CouiTheme.colors.surface)
                .border(1.dp, CouiTheme.colors.outlineVariant, shape)
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CouiSpinner(size = 28)
            Spacer(Modifier.height(12.dp))
            CouiText(text, style = CouiTheme.type.bodySmall, color = Coui.label())
            if (onCancel != null) {
                Spacer(Modifier.height(10.dp))
                CouiTextButton("取消", onClick = onCancel)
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
    top.yukonga.miuix.kmp.basic.Button(
        onClick = onClick,
        modifier = modifier,
        colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(),
    ) {
        if (icon != null) {
            CouiGlyph(icon, tint = CouiTheme.colors.accent, size = 17)
            Spacer(Modifier.width(6.dp))
        }
        top.yukonga.miuix.kmp.basic.Text(
            text = text,
            maxLines = 1,
            style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
        )
    }
}
