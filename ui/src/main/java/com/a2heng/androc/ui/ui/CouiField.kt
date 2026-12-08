package com.a2heng.androc.ui.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation

/**
 * 输入框：官方 COUI TextField（标题在上、占位提示、行尾槽都由库处理）。
 * 保留这个包装只是为了让现有调用点不用一次全改。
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
    com.itos.coui.textfield.TextField(
        modifier = modifier,
        value = value,
        onValueChange = onValueChange,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        title = label,
        placeholder = placeholder.ifBlank { null },
        trailing = trailing,
    )
}
