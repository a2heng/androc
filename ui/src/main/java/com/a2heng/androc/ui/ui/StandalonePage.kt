package com.a2heng.androc.ui.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import com.a2heng.androc.ui.rememberAndrocUriHandler
import androidx.compose.ui.Modifier
import com.a2heng.androc.ui.data.AppModel

/**
 * 独立 Activity 的统一外壳：主题、页面背景、状态栏避让。
 * 文件 / 终端 / 设置共用，避免每个 Activity 各写一份。
 */
@Composable
fun StandalonePage(model: AppModel, content: @Composable () -> Unit) {
    OcTheme(themeMode = model.themeMode, appearance = model.appearance, customColor = androidx.compose.ui.graphics.Color(model.themeCustomColor.toInt())) {
        top.yukonga.miuix.kmp.basic.Surface(
            // Surface 要铺到状态栏后面，否则系统状态栏区域会露出窗口的黑色背景。
            modifier = Modifier.fillMaxSize(),
            color = MiuixTheme.colorScheme.background,
            contentColor = MiuixTheme.colorScheme.onBackground,
        ) {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().statusBarsPadding(),
            ) {
                CompositionLocalProvider(LocalUriHandler provides rememberAndrocUriHandler()) {
                    content()
                }
            }
        }
    }
}
