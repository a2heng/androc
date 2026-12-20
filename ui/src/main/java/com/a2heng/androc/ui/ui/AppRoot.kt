package com.a2heng.androc.ui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.width
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a2heng.androc.ui.data.AppModel

@Composable
fun AppRoot(model: AppModel) {
    // 自动连接（冷启动/切服务器）期间先留在主界面：连不上再退回登录页。
    if (!model.connected && !model.autoConnecting) {
        ConnectScreen(model)
        return
    }
    // 平板模式（设置里手动开启）：左侧 rail + 分栏；关闭时哪怕横屏也和手机一样。
    val wide = model.tabletMode
    // tab 提到这里：关掉平板模式时不能因为切回手机布局就把已打开的会话盖到设置页上。
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // 会话页、缓存页都盖在列表上：预测式返回时整页滑走，露出下面的上一页（否则背景是黑的）
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        MainScreen(model, wide, tab, onTab = { tab = it })
    }
}

@Composable
fun MainScreen(
    model: AppModel,
    wide: Boolean = false,
    tab: Int = 0,
    onTab: (Int) -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // 平板：文件/终端/设置是 rail 里的内层页，返回先回会话列表，
    // 再按一次才由系统做返回桌面的预测式动画。
    BackHandler(enabled = wide && tab != 0) { onTab(0) }
    androidx.compose.runtime.LaunchedEffect(wide) {
        if (wide && tab != 0) onTab(0)
    }
    var showNewSession by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(model.requestedTab) {
        val req = model.requestedTab ?: return@LaunchedEffect
        onTab(req)
        model.clearTabRequest()
    }

    // 不再放刷新按钮：进入页面就自动刷新一次（回到前台的刷新在 refreshOnResume）
    LaunchedEffect(tab, wide) {
        when (tab) {
            0 -> model.refreshSessions()
            1 -> model.loadDir(model.fsDir)
            2 -> model.loadPtys()
        }
    }

    val content: @Composable () -> Unit = {
        when (tab) {
            0 -> SessionsScreen(
                model = model,
                onNewSession = { showNewSession = true },
                onOpenCache = { com.a2heng.androc.ui.CacheActivity.start(context, it) },
                onOpenSession = { com.a2heng.androc.ui.ChatActivity.start(context, it) },
            )
            1 -> FilesScreen(model, wide)
            2 -> TerminalScreen(model)
            else -> SettingsScreen(model)
        }
    }

    if (wide) {
        // 平板模式：没有左侧 rail，整页就是分栏内容（会话列表 + 聊天）。
        // 分栏开关放在会话列表顶栏的第一个图标位。
        // 注意用 Surface 提供 onBackground 内容色，否则各页标题会是默认的黑色。
        Surface(
            color = MiuixTheme.colorScheme.background,
            contentColor = MiuixTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    // 状态栏也铺成和顶栏一致的 surface，避免顶部按钮区和状态栏两种底色
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsTopHeight(WindowInsets.statusBars)
                            .background(MiuixTheme.colorScheme.surfaceContainerHighest),
                    )
                    ErrorBanner(model)
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        // 手机上分栏时左列不能固定 300dp（会挤掉右侧内容）；窄屏按比例分，
                        // 极窄时进一步收窄左列，把宽度让给正文（行内再丢掉命中率/缩小菜单）。
                        val sideWidth = when {
                            maxWidth < 420.dp -> (maxWidth * 0.36f).coerceAtLeast(96.dp)
                            maxWidth < 600.dp -> (maxWidth * 0.42f).coerceAtLeast(120.dp)
                            else -> 300.dp
                        }
                        if (tab == 0) {
                            // 分栏和收起共用同一个 ChatScreen 调用点：收起时只是把左列移除，
                            // 聊天不会被重建，所以不会先闪一下列表再淡入。
                            Row(Modifier.fillMaxSize()) {
                                if (!model.sidebarCollapsed) {
                                    Box(
                                        Modifier
                                            .width(sideWidth)
                                            .fillMaxHeight(),
                                    ) {
                                        SessionsScreen(
                                            model = model,
                                            onNewSession = { showNewSession = true },
                                            onOpenCache = { com.a2heng.androc.ui.CacheActivity.start(context, it) },
                                            onOpenSession = { model.openSession(it) },
                                            splitCollapsed = false,
                                            onToggleSplit = { model.updateSidebarCollapsed(true) },
                                        )
                                    }
                                    top.yukonga.miuix.kmp.basic.VerticalDivider(
                                        Modifier.fillMaxHeight(),
                                        color = MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    )
                                }
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    if (model.sidebarCollapsed) {
                                        // 收起分栏后仍是单页结构：整页会话列表，顶栏图标可以再展开。
                                        if (tab == 0) {
                                            SessionsScreen(
                                                model = model,
                                                onNewSession = { showNewSession = true },
                                                onOpenCache = { com.a2heng.androc.ui.CacheActivity.start(context, it) },
                                                onOpenSession = { com.a2heng.androc.ui.ChatActivity.start(context, it) },
                                                splitCollapsed = true,
                                                onToggleSplit = { model.updateSidebarCollapsed(false) },
                                            )
                                        } else {
                                            content()
                                        }
                                    } else {
                                        val current = model.current
                                        if (current == null) EmptyChatHint()
                                        else ChatScreen(model, current, wide = true)
                                    }
                                }
                            }
                        } else if (tab == 1) {
                            // 文件：两列 = 目录列表 + 预览；收起后就是手机的单列页面
                            FilesScreen(
                                model,
                                wide = !model.sidebarCollapsed,
                                listWidth = sideWidth,
                            )
                        } else if (tab == 2) {
                            // 终端：右侧始终是手机布局（键盘条在下面），平板只是左边多一列
                            TerminalScreen(
                                model,
                                wide = !model.sidebarCollapsed,
                                listWidth = sideWidth,
                            )
                        } else {
                            Box(Modifier.fillMaxSize()) { content() }
                        }
                    }
                }
            }
        }
    } else {
        Scaffold(
            containerColor = MiuixTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                // 状态栏铺成 surface，和会话列表/聊天顶栏的按钮区保持一致
                Box(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(MiuixTheme.colorScheme.surfaceContainerHighest),
                )
                ErrorBanner(model)
                content()
            }
        }
    }

    if (showNewSession) {
        NewSessionDialog(
            model = model,
            onDismiss = { showNewSession = false },
            onCreate = { dir ->
                showNewSession = false
                model.createSession(dir) { s ->
                    if (!wide || model.sidebarCollapsed) {
                        com.a2heng.androc.ui.ChatActivity.start(context, s)
                    }
                }
            },
            onCreateScratch = {
                showNewSession = false
                model.createScratchSession { s ->
                    if (!wide || model.sidebarCollapsed) {
                        com.a2heng.androc.ui.ChatActivity.start(context, s)
                    }
                }
            },
        )
    }
}

/** 宽屏但还没有打开会话时，右栏的占位。 */
@Composable
private fun EmptyChatHint() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "从左边选一个会话",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
fun NoticeBanner(model: AppModel) {
    val notice = model.statusNotice ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            notice,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        top.yukonga.miuix.kmp.basic.TextButton(text = "关闭", onClick = { model.clearNotice() })
    }
}

@Composable
fun ErrorBanner(model: AppModel) {
    val error = model.lastError ?: model.connectionError
    if (error != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                error,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            // 连接错误且确实没连上：给「重连」和「断开」；
            // 已经连上（陈旧错误）或普通操作错误：只给「关闭」，不能一点就把连接断开。
            if (!model.connected && model.connectionError != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    top.yukonga.miuix.kmp.basic.TextButton(text = "重连", onClick = { model.retryNow() })
                    top.yukonga.miuix.kmp.basic.TextButton(text = "断开", onClick = { model.disconnect() })
                }
            } else {
                top.yukonga.miuix.kmp.basic.TextButton(text = "关闭", onClick = { model.clearError() })
            }
        }
    }
}
