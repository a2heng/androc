package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.a2heng.androc.ui.data.AppModel

/**
 * 独立 Activity 的统一外壳：主题、页面背景、状态栏避让。
 * 文件 / 终端 / 设置共用，避免每个 Activity 各写一份。
 */
@Composable
fun StandalonePage(model: AppModel, content: @Composable () -> Unit) {
    OcTheme(themeMode = model.themeMode, appearance = model.appearance) {
        Surface(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            content()
        }
    }
}
