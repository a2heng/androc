package com.a2heng.androc.ui.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.SessionInfo
import com.a2heng.androc.ui.data.formatTokens

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionsScreen(
    model: AppModel,
    onNewSession: () -> Unit,
    onOpenCache: (SessionInfo) -> Unit,
    onOpenSession: (SessionInfo) -> Unit,
    /** 平板分栏：顶栏第一个图标位变成「收起 / 展开分栏」。 */
    splitCollapsed: Boolean = false,
    onToggleSplit: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val grouped = model.sessionsGroupByFolder
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showServers by rememberSaveable { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val list = remember(model.sessions, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) model.sessions
        else model.sessions.filter {
            it.title.lowercase().contains(q) || it.directory.lowercase().contains(q) ||
                it.agent.lowercase().contains(q)
        }
    }

    // 「活跃」= 正在跑 + 刚结束还在宽限期内（每 15s 走一格，过期后自然落回普通列表）
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val running = remember(list, model.activeIds, nowMs) { list.filter { model.isHot(it.id, nowMs) } }
    val rest = remember(list, model.activeIds, nowMs) { list.filterNot { model.isHot(it.id, nowMs) } }
    // 没有运行中的会话时，顶部用「最近」补位，避免一大片空白
    val recent = remember(rest, running) { if (running.isEmpty()) rest.take(3) else emptyList() }
    val groupedRest = remember(rest, recent) {
        if (recent.isEmpty()) rest else rest.drop(recent.size)
    }
    val groups = remember(groupedRest) {
        groupedRest.groupBy { it.directory.ifBlank { "（默认目录）" } }
            .entries
            .sortedByDescending { entry -> entry.value.maxOf { it.updated } }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 排序也当成普通按钮，和其余按钮一起右对齐、一起参与收纳。
        // 左右内边距 20dp，每个按钮 40dp、间隔 10dp：k 个按钮 + 「⋯」需要 60 + 50k；
        // 七个按钮全显示（无需「⋯」）需要 360dp。放不下时从左边整组往「⋯」里收。
        // 平板分栏开关占一个按钮位，收纳阈值要相应减掉它的宽度。
        val barWidth = maxWidth - if (onToggleSplit != null) 50.dp else 0.dp
        val totalActions = 7
        val visibleCount = when {
            barWidth >= 360.dp -> 7
            barWidth >= 310.dp -> 5
            barWidth >= 260.dp -> 4
            barWidth >= 210.dp -> 3
            barWidth >= 160.dp -> 2
            barWidth >= 110.dp -> 1
            else -> 0
        }
        val firstVisible = totalActions - visibleCount
        Column(Modifier.fillMaxSize()) {
            // 顶部：搜索时整行变成搜索栏，最右侧是关闭叉；
            // 平时：所有按钮（含排序）统一右对齐，放不下时一起收进「⋯」。
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onToggleSplit != null) {
                    TopBarCircle(
                        if (splitCollapsed) Icons.Rounded.KeyboardDoubleArrowRight
                        else Icons.Rounded.KeyboardDoubleArrowLeft,
                        if (splitCollapsed) "展开分栏" else "收起分栏",
                        onClick = onToggleSplit,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                if (searchOpen) {
                    Surface(
                        color = AndrocColor.Pill,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            val focus = remember { FocusRequester() }
                            LaunchedEffect(Unit) { focus.requestFocus() }
                            // 新版 BasicTextField 用 TextFieldState；query 仍是过滤用的状态，跟着它同步
                            val searchState = rememberTextFieldState(query)
                            LaunchedEffect(searchState) {
                                snapshotFlow { searchState.text.toString() }.collect { query = it }
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                state = searchState,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focus),
                                decorator = TextFieldDecorator { inner ->
                                    Box {
                                        if (searchState.text.isEmpty()) {
                                            Text(
                                                "搜索会话",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            )
                                        }
                                        inner()
                                    }
                                },
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    TopBarCircle(Icons.Rounded.Close, "关闭搜索") {
                        searchOpen = false
                        query = ""
                    }
                } else {
                    // 所有按钮一视同仁，统一右对齐；宽度不够时从左往右依次收进「⋯」。
                    Spacer(Modifier.weight(1f))
                    if (firstVisible <= 0) {
                        TopBarCircle(
                            if (grouped) Icons.Rounded.FolderOpen else Icons.Rounded.Schedule,
                            if (grouped) "按文件夹排序" else "按时间排序",
                            onClick = { model.updateSessionsGroupByFolder(!grouped) },
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    if (firstVisible <= 1) {
                        TopBarCircle(Icons.Rounded.Search, "搜索") { searchOpen = true }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (firstVisible <= 2) {
                        TopBarCircle(Icons.Rounded.Dns, "切换服务器") { showServers = true }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (firstVisible <= 3) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(AndrocColor.Soft, CircleShape)
                                .clickableNoRipple(onNewSession),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "新建会话",
                                modifier = Modifier.size(21.dp),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (firstVisible <= 4) {
                        TopBarCircle(Icons.Rounded.FolderOpen, "文件") {
                            com.a2heng.androc.ui.FilesActivity.start(context)
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (firstVisible <= 5) {
                        TopBarCircle(Icons.Rounded.Terminal, "终端") {
                            com.a2heng.androc.ui.TerminalActivity.start(context)
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (firstVisible <= 6) {
                        TopBarCircle(Icons.Rounded.Settings, "设置") {
                            com.a2heng.androc.ui.SettingsActivity.start(context)
                        }
                    }
                    if (firstVisible > 0) {
                        if (firstVisible <= 6) Spacer(Modifier.width(10.dp))
                        Box {
                            TopBarCircle(Icons.Rounded.MoreVert, "更多") { showMore = true }
                            DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                                if (firstVisible > 0) {
                                    // 两种排序都列出来，当前使用的标色，点击直接切到对应方式。
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "按时间排序",
                                                color = if (!grouped) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Schedule,
                                                null,
                                                modifier = Modifier.size(18.dp),
                                                tint = if (!grouped) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        onClick = {
                                            showMore = false
                                            model.updateSessionsGroupByFolder(false)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "按文件夹排序",
                                                color = if (grouped) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.FolderOpen,
                                                null,
                                                modifier = Modifier.size(18.dp),
                                                tint = if (grouped) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        onClick = {
                                            showMore = false
                                            model.updateSessionsGroupByFolder(true)
                                        },
                                    )
                                    HorizontalDivider()
                                }
                                if (firstVisible > 1) {
                                    DropdownMenuItem(
                                        text = { Text("搜索") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMore = false
                                            searchOpen = true
                                        },
                                    )
                                }
                                if (firstVisible > 2) {
                                    DropdownMenuItem(
                                        text = { Text("切换服务器") },
                                        leadingIcon = { Icon(Icons.Rounded.Dns, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMore = false
                                            showServers = true
                                        },
                                    )
                                }
                                if (firstVisible > 3) {
                                    DropdownMenuItem(
                                        text = { Text("新建会话") },
                                        leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMore = false
                                            onNewSession()
                                        },
                                    )
                                }
                                if (firstVisible > 4) HorizontalDivider()
                                if (firstVisible > 4) {
                                    DropdownMenuItem(
                                        text = { Text("文件") },
                                        leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMore = false
                                            com.a2heng.androc.ui.FilesActivity.start(context)
                                        },
                                    )
                                }
                                if (firstVisible > 5) {
                                    DropdownMenuItem(
                                        text = { Text("终端") },
                                        leadingIcon = { Icon(Icons.Rounded.Terminal, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMore = false
                                            com.a2heng.androc.ui.TerminalActivity.start(context)
                                        },
                                    )
                                }
                                if (firstVisible > 6) {
                                    DropdownMenuItem(
                                        text = { Text("设置") },
                                        leadingIcon = { Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMore = false
                                            com.a2heng.androc.ui.SettingsActivity.start(context)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when {
                model.sessionsLoading && model.sessions.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    }
                }
                list.isEmpty() -> EmptyState("还没有会话", "点右上角 + 新建一个，或在电脑上先跑起来")
                else -> {
                    // 非活动：按最后活动时间，旧的上、新的下。
                    // 活动：按第一次活动时间，后来的在上、先活动的在下，避免两个会话互相换位。
                    val ordered = remember(list, model.activeIds, model.activeSince, nowMs) {
                        list.sortedWith { a, b ->
                            val aActive = model.isHot(a.id, nowMs)
                            val bActive = model.isHot(b.id, nowMs)
                            when {
                                aActive != bActive -> if (aActive) 1 else -1
                                aActive -> (model.activeSince[b.id] ?: 0L)
                                    .compareTo(model.activeSince[a.id] ?: 0L)
                                else -> a.updated.compareTo(b.updated)
                            }
                        }
                    }
                    val orderedGroups = remember(ordered) {
                        ordered.groupBy { it.directory.ifBlank { "（默认目录）" } }
                            .entries
                            .sortedBy { entry ->
                                ordered.indexOfFirst { it.id == entry.value.first().id }
                            }
                    }
                    // 把初始位置直接设在最后一条（最新）上，避免先画最旧的一条再跳到底部造成抖动。
                    val totalRows = if (grouped) {
                        orderedGroups.sumOf { it.value.size + 1 } // +1 folder header
                    } else {
                        ordered.size
                    }
                    val listState = rememberLazyListState(
                        initialFirstVisibleItemIndex = if (totalRows > 0) totalRows - 1 else 0,
                    )
                    // 列表按 updated 重排时，LazyColumn 会跟着「锚定的那一行」走：刚聊完的会话
                    // 移到最下面，整页就被往下带一点。只有在之前已经贴底时才重新贴底，
                    // 用户翻到中间看东西时不受影响。
                    val orderedIds = remember(ordered) { ordered.map { it.id } }
                    LaunchedEffect(orderedIds) {
                        val info = listState.layoutInfo
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
                        if (info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 1) {
                            listState.scrollToItem((totalRows - 1).coerceAtLeast(0))
                        }
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        if (grouped) {
                            orderedGroups.forEach { (dir, groupItems) ->
                                stickyHeader(key = "folder:$dir") {
                                    FolderHeader(dir, groupItems.size, model.homeDir)
                                }
                                items(groupItems, key = { it.id }) { session ->
                                    SessionRow(model, session, nowMs, onOpenCache) { onOpenSession(session) }
                                }
                            }
                        } else {
                            items(ordered, key = { it.id }) { session ->
                                SessionRow(model, session, nowMs, onOpenCache) { onOpenSession(session) }
                            }
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
        if (showServers) {
            ServerSwitchDialog(model) { showServers = false }
        }
    }
}

@Composable
private fun TopBarCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(AndrocColor.MediumStrong)
            .clickableNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun RunningHeader(count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.size(7.dp))
        Text(
            "活跃",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Text(
            "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun RecentHeader() {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(6.dp))
        Text(
            "最近",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            "没有运行中的会话",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun FolderHeader(dir: String, count: Int, home: String) {
    val homePrefix = home.trimEnd('/')
    val label = when {
        homePrefix.isNotEmpty() && dir.trimEnd('/') == homePrefix -> "~"
        homePrefix.isNotEmpty() && dir.startsWith("$homePrefix/") -> dir.removePrefix("$homePrefix/")
        else -> dir
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Folder,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.tertiary,
        )
        Spacer(Modifier.size(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (label != dir) {
                Text(
                    dir,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SessionRow(
    model: AppModel,
    session: SessionInfo,
    nowMs: Long,
    onOpenCache: (SessionInfo) -> Unit,
    onOpen: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    // 边框跟「活跃」一致：刚结束的会话在宽限期内仍然高亮，不会一停就没边框
    val active = model.isHot(session.id, nowMs)
    // 真正在跑的时候取消置顶没有意义（它仍然在跑），只有「已结束但还算活跃」时才提供
    val hotActive = active && !model.isActive(session.id)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
    // 分栏极窄时（手机开平板模式）：按可用宽度丢掉次要元素，宽度用 dp 判断，与 DPI 无关。
    val narrow = maxWidth < 280.dp
    val hideRate = narrow
    val rowShape = RoundedCornerShape(if (narrow) 8.dp else 12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = if (narrow) 3.dp else 8.dp, vertical = if (narrow) 1.dp else 2.dp)
            .then(
                if (active) {
                    Modifier
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f), rowShape)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), rowShape)
                } else {
                    Modifier
                },
            )
            .clickableNoRipple(onOpen)
            .padding(
                start = if (narrow) 5.dp else 8.dp,
                end = if (narrow) 1.dp else 2.dp,
                top = if (narrow) 4.dp else 5.dp,
                bottom = if (narrow) 4.dp else 5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!hideRate) {
            val rate = session.tokens?.hitRate ?: 0.0
            val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
            val rateTint = if (rate <= 0.0) MaterialTheme.colorScheme.onSurfaceVariant else rateColor(rate, dark)
            // 左：命中率按钮（整块可点，进入缓存页）
            Surface(
                color = rateTint.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickableNoRipple { onOpenCache(session) },
            ) {
                Text(
                    rateLabelSafe(rate),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = rateTint,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .width(44.dp)
                        .padding(vertical = 4.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                session.shortTitle,
                style = if (narrow) MaterialTheme.typography.bodySmall
                else MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                fontSize = if (narrow) 11.5.sp else 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                buildList {
                    add(session.directory.substringAfterLast('/').ifBlank { session.directory })
                    add(session.model?.let { modelDisplay(it, model.modelGroupById) }?.takeIf { it.isNotBlank() }
                        ?: session.agent.ifBlank { "—" })
                    session.tokens?.let { add(formatTokens(it.input + it.cacheRead) + " tok") }
                    add(formatRelative(session.updated))
                }.joinToString("  ·  "),
                style = MaterialTheme.typography.labelSmall,
                fontSize = if (narrow) 9.sp else 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // 右：三个点；极窄分栏时直接去掉，把宽度全给文字
        if (!narrow) {
            Box {
                IconButton(
                    onClick = { menu = true },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "更多",
                        modifier = Modifier.size(17.dp),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    // 只有「活跃」（正在跑或刚结束还在宽限期内、且没被手动取消）时才提供取消置顶
                    if (hotActive) {
                        DropdownMenuItem(
                            text = { Text("取消置顶") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menu = false
                                model.cancelHot(session.id)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("重命名") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            menu = false
                            rename = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        onClick = {
                            menu = false
                            confirmDelete = true
                        },
                    )
                }
            }
        }
    }
    }

    if (confirmDelete) {
        AppDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除会话？") },
            text = { Text(session.shortTitle) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    model.deleteSession(session.id)
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }

    if (rename) {
        var title by remember { mutableStateOf(session.shortTitle) }
        AppDialog(
            onDismissRequest = { rename = false },
            title = { Text("重命名会话") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    rename = false
                    if (title.isNotBlank()) model.renameSession(session.id, title)
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("取消") } },
        )
    }
}

private fun rateLabelSafe(rate: Double): String =
    if (rate <= 0.0) "—" else String.format("%.0f%%", rate)
