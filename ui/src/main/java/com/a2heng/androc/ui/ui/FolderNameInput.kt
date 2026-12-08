package com.a2heng.androc.ui.ui

import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** 新建文件夹的紧凑输入框：官方 Miuix TextField，内边距压到能放进工具栏一行。 */
@Composable
fun FolderNameInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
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
    top.yukonga.miuix.kmp.basic.TextField(
        state = state,
        modifier = modifier,
        label = "新文件夹名",
        useLabelAsPlaceholder = true,
        lineLimits = TextFieldLineLimits.SingleLine,
        insideMargin = DpSize(width = 12.dp, height = 8.dp),
    )
}
