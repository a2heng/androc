package com.a2heng.androc.ui.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.symbol.Symbol
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 全屏选择页：从右侧滑入、盖在当前页面之上，**不再用底部抽屉或系统弹窗**。
 *
 * 模型、Agent、命令、@文件引用、工具/思考详情统一走这个形态：
 * 顶部只有返回按钮 + 标题，内容自己决定（列表/折叠分组/搜索）。
 * 返回手势和左上角按钮都能关掉。
 */
@Composable
fun PickerPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onBack)
    Surface(
        color = MiuixTheme.colorScheme.background,
        contentColor = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(38.dp),
                    backgroundColor = MiuixTheme.colorScheme.surfaceVariant,
                    cornerRadius = 19.dp,
                    minHeight = 38.dp,
                    minWidth = 38.dp,
                ) {
                    Symbol(
                        MiuixIcons.Symbol.Back,
                        contentDescription = "返回",
                        modifier = Modifier.size(19.dp),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MiuixTheme.textStyles.subtitle,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider()
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                content = content,
            )
        }
    }
}

/**
 * 选择页的进出场包装：可见时从右侧滑入，关闭时滑出。
 * 直接放在页面根部的 Box 里，铺满整屏。
 */
@Composable
fun PickerPageHost(
    visible: Boolean,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = tween(durationMillis = 240),
            initialOffsetX = { it / 3 },
        ) + fadeIn(animationSpec = tween(durationMillis = 160)),
        exit = slideOutHorizontally(
            animationSpec = tween(durationMillis = 190),
            targetOffsetX = { it / 3 },
        ) + fadeOut(animationSpec = tween(durationMillis = 130)),
    ) {
        Box(Modifier.fillMaxSize()) {
            content()
        }
    }
}
