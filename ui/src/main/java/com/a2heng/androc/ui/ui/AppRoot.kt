package com.a2heng.androc.ui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.a2heng.androc.ui.data.AppModel

@Composable
fun AppRoot(model: AppModel) {
    if (!model.connected) {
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
        val current = model.current
        if (current != null && !wide && tab == 0) {
            ChatScreen(model, current)
        }
        val cache = model.cacheTarget
        if (cache != null) {
            SessionCacheScreen(
                model = model,
                session = cache,
                onBack = { model.closeCache() },
                onOpenChat = { session ->
                    model.closeCache()
                    model.openSession(session)
                },
            )
        }
    }
}

private data class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("会话", Icons.Rounded.ChatBubbleOutline),
    Tab("文件", Icons.Rounded.FolderOpen),
    Tab("终端", Icons.Rounded.Terminal),
    Tab("设置", Icons.Rounded.Settings),
)

private fun tabTitle(tab: Int): String = when (tab) {
    0 -> "会话"
    1 -> "文件"
    2 -> "终端"
    else -> "设置"
}

@Composable
fun MainScreen(
    model: AppModel,
    wide: Boolean = false,
    tab: Int = 0,
    onTab: (Int) -> Unit = {},
) {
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
                onOpenCache = { model.openCache(it) },
            )
            1 -> FilesScreen(model, wide)
            2 -> TerminalScreen(model)
            else -> SettingsScreen(model)
        }
    }

    if (wide) {
        // 横屏 / 平板：左侧 rail 只吃宽度、不吃高度，主区域完整保留；
        // 会话页变成「列表 + 聊天」双栏（master-detail）。
        // 注意用 Surface 提供 onBackground 内容色，否则各页标题会是默认的黑色。
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(Modifier.fillMaxSize()) {
                RailNav(
                    model = model,
                    tab = tab,
                    collapsed = model.sidebarCollapsed,
                    onTab = onTab,
                    onToggleCollapsed = { model.updateSidebarCollapsed(!model.sidebarCollapsed) },
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding(),
                ) {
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
                                    ) { content() }
                                    androidx.compose.material3.VerticalDivider(
                                        Modifier.fillMaxHeight(),
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    )
                                }
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    val current = model.current
                                    if (model.sidebarCollapsed) {
                                        // 收起 = 手机版：列表始终垫在下面，聊天盖在上面。
                                        // 预测式返回会逐渐透出列表，和真正手机版一致，不会闪黑。
                                        content()
                                    } else if (current == null) {
                                        EmptyChatHint()
                                    }
                                    if (current != null) {
                                        ChatScreen(
                                            model,
                                            current,
                                            // 收起 = 右侧完整的手机版（详情用居中弹层）
                                            wide = !model.sidebarCollapsed,
                                        )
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
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = {
                                if (index == 0 && tab == 0 && model.current != null) {
                                    model.closeSession()
                                    model.refreshSessions()
                                } else if (index == 2 && tab == 2) {
                                    // 终端页再次点击：从 shell 回到会话列表
                                    if (model.ptyActive != null) model.detachPty()
                                } else {
                                    onTab(index)
                                }
                            },
                            icon = {
                                if (index == 0 && model.activeIds.isNotEmpty()) {
                                    BadgedBox(
                                        badge = {
                                            Badge(containerColor = MaterialTheme.colorScheme.primary)
                                        },
                                    ) {
                                        Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(22.dp))
                                    }
                                } else {
                                    Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(22.dp))
                                }
                            },
                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().statusBarsPadding()) {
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
                model.createSession(dir)
            },
        )
    }
}

/** 宽屏左侧导航：64dp，图标 + 小标签，替代底部导航（不占高度）。 */
@Composable
private fun RailNav(
    model: AppModel,
    tab: Int,
    collapsed: Boolean,
    onTab: (Int) -> Unit,
    onToggleCollapsed: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        // 手机上侧边栏收窄到 48dp；横屏太矮时导航项再压扁，保证底部箭头始终可见。
        val compact = LocalConfiguration.current.screenWidthDp < 600
        val short = LocalConfiguration.current.screenHeightDp < 600
        val itemPad = if (short) 2.dp else 4.dp
        val iconSize = if (short) 19.dp else 21.dp
        val chipSize = if (short) 34.dp else 40.dp
        Column(
            Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding()
                .width(if (compact) 48.dp else 64.dp)
                .padding(vertical = if (short) 4.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 导航项可以滚动，但底部箭头固定在栏底，不会被挤出屏幕。
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (short) 2.dp else 4.dp),
            ) {
            tabs.forEachIndexed { index, item ->
                val selected = tab == index
                val tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickableNoRipple { onTab(index) }
                        .padding(vertical = itemPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(chipSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) AndrocColor.MediumStrong else Color.Transparent,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (index == 0 && model.activeIds.isNotEmpty()) {
                            BadgedBox(
                                badge = { Badge(containerColor = MaterialTheme.colorScheme.primary) },
                            ) {
                                Icon(
                                    item.icon,
                                    contentDescription = item.label,
                                    modifier = Modifier.size(iconSize),
                                    tint = tint,
                                )
                            }
                        } else {
                            Icon(
                                item.icon,
                                contentDescription = item.label,
                                modifier = Modifier.size(iconSize),
                                tint = tint,
                            )
                        }
                    }
                    Text(
                        item.label,
                        fontSize = 9.sp,
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
            }
            Spacer(Modifier.height(if (short) 2.dp else 4.dp))
            // 分栏开关：圆形箭头，收起后点亮；位置固定在最左侧一列的下方。
            Box(
                Modifier
                    .size(if (compact || short) 34.dp else 40.dp)
                    .clip(CircleShape)
                    .background(
                        if (collapsed) MaterialTheme.colorScheme.primary else AndrocColor.Medium,
                    )
                    .clickableNoRipple(onToggleCollapsed),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (collapsed) Icons.Rounded.KeyboardDoubleArrowRight
                    else Icons.Rounded.KeyboardDoubleArrowLeft,
                    contentDescription = if (collapsed) "展开分栏" else "收起分栏",
                    modifier = Modifier.size(if (compact || short) 19.dp else 22.dp),
                    tint = if (collapsed) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(if (short) 2.dp else 4.dp))
        }
    }
}

/** 宽屏但还没有打开会话时，右栏的占位。 */
@Composable
private fun EmptyChatHint() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "从左边选一个会话",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { model.clearNotice() }) { Text("关闭") }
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    // 连接错误：点叉 = 退出到登录页（不是只把提示藏起来，否则下一次刷新又弹出来）
                    if (model.connectionError != null) model.disconnect() else model.clearError()
                },
            ) {
                Text(if (model.connectionError != null) "断开" else "关闭")
            }
        }
    }
}
