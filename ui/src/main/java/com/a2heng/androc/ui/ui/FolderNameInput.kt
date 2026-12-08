package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 新建文件夹的紧凑输入框：官方 COUI TextField，内边距压到能放进工具栏一行。 */
@Composable
fun FolderNameInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    com.itos.coui.textfield.TextField(
        modifier = modifier,
        value = value,
        onValueChange = onValueChange,
        minLines = 1,
        maxLines = 1,
        placeholder = "新文件夹名",
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
    )
}
