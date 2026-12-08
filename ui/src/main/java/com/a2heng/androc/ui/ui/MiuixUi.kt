package com.a2heng.androc.ui.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.PhotoCamera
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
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
    // 全部用官方矢量图标，不再自绘。
    top.yukonga.miuix.kmp.basic.Icon(
        imageVector = icon.vector(),
        contentDescription = null,
        modifier = modifier.size(size.dp),
        tint = tint,
    )
}

/** CouiIcon → 官方 Material 矢量图标（语义保持不变）。 */
private fun CouiIcon.vector(): androidx.compose.ui.graphics.vector.ImageVector = when (this) {
    CouiIcon.ArrowDown -> Icons.Rounded.KeyboardArrowDown
    CouiIcon.Check -> Icons.Rounded.Check
    CouiIcon.Close -> Icons.Rounded.Close
    CouiIcon.Back -> Icons.AutoMirrored.Rounded.ArrowBack
    CouiIcon.Terminal -> Icons.Rounded.Terminal
    CouiIcon.Lock -> Icons.Rounded.Lock
    CouiIcon.Delete -> Icons.Rounded.DeleteOutline
    CouiIcon.CheckCircle -> Icons.Rounded.CheckCircle
    CouiIcon.More -> Icons.Rounded.MoreVert
    CouiIcon.Server -> Icons.Rounded.Dns
    CouiIcon.ChevronRight -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
    CouiIcon.Scan -> Icons.Rounded.QrCodeScanner
    CouiIcon.Camera -> Icons.Rounded.PhotoCamera
    CouiIcon.Link -> Icons.Rounded.Link
    CouiIcon.Wifi -> Icons.Rounded.Wifi
    CouiIcon.Cloud -> Icons.Rounded.Cloud
    CouiIcon.Phone -> Icons.Rounded.PhoneAndroid
    CouiIcon.Send -> Icons.AutoMirrored.Rounded.Send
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
                // 和 CouiField 同一套紧凑度量，协议框和 IP 框一样高。
                insideMargin = androidx.compose.ui.unit.DpSize(8.dp, 10.dp),
                textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.footnote1,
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
                    // 给菜单一层更亮的表面 + 投影，避免和页面背景糊在一起。
                    top.yukonga.miuix.kmp.basic.Card(
                        modifier = Modifier
                            .width(240.dp)
                            .shadow(10.dp, RoundedCornerShape(16.dp)),
                        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
                            color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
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
    icons: Map<String, androidx.compose.ui.graphics.vector.ImageVector> = emptyMap(),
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
                            startAction = icons[value]?.let { vector ->
                                {
                                    top.yukonga.miuix.kmp.basic.Icon(
                                        imageVector = vector,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = Coui.label(),
                                    )
                                }
                            },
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

/** 统一的圆形图标按钮：默认 40dp，强调色 10% 底 + 强调色图标；primary 时反转为实心。 */
@Composable
fun CouiCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 40.dp,
    accent: Boolean = false,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    onClick: () -> Unit,
) {
    top.yukonga.miuix.kmp.basic.IconButton(
        onClick = onClick,
        modifier = modifier.size(size),
        enabled = enabled,
        backgroundColor = if (accent) Coui.accent() else CouiTheme.colors.accent.copy(alpha = 0.10f),
        cornerRadius = size / 2,
        minHeight = size,
        minWidth = size,
    ) {
        top.yukonga.miuix.kmp.basic.Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (accent) Coui.onAccent() else Coui.accent(),
            modifier = Modifier.size(size / 2).rotate(iconRotation),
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
    compact: Boolean = false,
) {
    if (labels.isEmpty()) return
    val height = if (compact) 34.dp else 42.dp
    top.yukonga.miuix.kmp.basic.TabRow(
        tabs = labels,
        selectedTabIndex = selectedIndex.coerceIn(labels.indices),
        onTabSelected = onSelected,
        modifier = modifier,
        height = height,
        // 全圆角胶囊：默认 12dp 在矮条上会出现奇怪的缺口感。
        cornerRadius = height / 2,
        itemSpacing = if (compact) 4.dp else 9.dp,
        minWidth = if (compact) 52.dp else 76.dp,
        maxWidth = if (compact) 68.dp else 98.dp,
        // 轨道透明：缝隙直接露出所在页面的底色；其余用 Miuix 官方默认。
        colors = top.yukonga.miuix.kmp.basic.TabRowDefaults.tabRowColors(
            backgroundColor = Color.Transparent,
        ),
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
