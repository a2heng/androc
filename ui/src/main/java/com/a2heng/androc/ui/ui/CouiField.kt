package com.a2heng.androc.ui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * 输入框：官方 COUI TextField + 一层可见的输入卡。
 * COUI 的输入行本身不画背景（设计上应放在 Group 里），登录页是独立表单，
 * 所以这里补一圈 surface 底和极淡描边，避免看起来「干巴巴的」。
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
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CouiTheme.colors.surface)
            .border(1.dp, CouiTheme.colors.outlineVariant, shape),
    ) {
        com.itos.coui.textfield.TextField(
            modifier = Modifier.fillMaxWidth(),
            value = value,
            onValueChange = onValueChange,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = visualTransformation,
            title = label,
            placeholder = placeholder.ifBlank { null },
            trailing = trailing,
        )
    }
}
