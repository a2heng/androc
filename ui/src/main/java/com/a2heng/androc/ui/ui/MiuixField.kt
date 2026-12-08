package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 表单输入框：官方 Miuix TextField，小标题在框外、内容单行。
 * 用更小的字号和更紧的内部留白，窄列（协议 / IP / 端口）里也能放下完整内容。
 */
@Composable
fun CouiField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val state = rememberTextFieldState(value)
    LaunchedEffect(value) {
        if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != value) onValueChange(text)
        }
    }
    Column(modifier) {
        CouiText(
            label,
            style = CouiTheme.type.labelSmall,
            color = Coui.label(),
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
        TextField(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            label = placeholder,
            useLabelAsPlaceholder = true,
            insideMargin = DpSize(8.dp, 10.dp),
            textStyle = MiuixTheme.textStyles.footnote1,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            lineLimits = TextFieldLineLimits.SingleLine,
            trailingIcon = trailing,
            outputTransformation = if (visualTransformation != VisualTransformation.None) {
                OutputTransformation {
                    if (length > 0) replace(0, length, "•".repeat(length))
                }
            } else {
                null
            },
        )
    }
}
