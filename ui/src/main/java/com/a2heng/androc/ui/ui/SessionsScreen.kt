package com.a2heng.androc.ui.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
) {
    var query by rememberSaveable { mutableStateOf("") }
    val grouped = model.sessionsGroupByFolder
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showServers by rememberSaveable { mutableStateOf(false) }
    val list = remember(model.sessions, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) model.sessions
        else model.sessions.filter {
            it.title.lowercase().contains(q) || it.directory.lowercase().contains(q) ||
                it.agent.lowercase().contains(q)
        }
    }

    val running = remember(list, model.activeIds) { list.filter { model.isActive(it.id) } }
    val rest = remember(list, model.activeIds) { list.filterNot { model.isActive(it.id) } }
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

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // 顶部：搜索时整行变成搜索栏，最右侧是关闭叉（与加号同位置）；
            // 平时：数量 + 排序在左，搜索/服务器/加号在右。
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                            androidx.compose.foundation.text.BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focus),
                                decorationBox = { inner ->
                                    Box {
                                        if (query.isEmpty()) {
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
                    Text(
                        "共 ${list.size} 个会话",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(8.dp))
                    SortToggle(grouped) { model.updateSessionsGroupByFolder(!grouped) }
                    Spacer(Modifier.weight(1f))
                    TopBarCircle(Icons.Rounded.Search, "搜索") { searchOpen = true }
                    Spacer(Modifier.width(6.dp))
                    TopBarCircle(Icons.Rounded.Dns, "切换服务器") { showServers = true }
                    Spacer(Modifier.width(6.dp))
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
                    val ordered = remember(list, model.activeIds, model.activeSince) {
                        list.sortedWith { a, b ->
                            val aActive = a.id in model.activeIds
                            val bActive = b.id in model.activeIds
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
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        if (grouped) {
                            orderedGroups.forEach { (dir, groupItems) ->
                                stickyHeader(key = "folder:$dir") {
                                    FolderHeader(dir, groupItems.size, model.homeDir)
                                }
                                items(groupItems, key = { it.id }) { session ->
                                    SessionRow(model, session, onOpenCache)
                                }
                            }
                        } else {
                            items(ordered, key = { it.id }) { session ->
                                SessionRow(model, session, onOpenCache)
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
private fun SortToggle(grouped: Boolean, onToggle: () -> Unit) {
    Surface(
        color = AndrocColor.MediumStrong,
        contentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
        modifier = Modifier
            .height(36.dp)
            .clickableNoRipple(onToggle),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (grouped) Icons.Rounded.FolderOpen else Icons.Rounded.Schedule,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                if (grouped) "按文件夹" else "按时间",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SortLabel(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AndrocColor.MediumStrong
        else AndrocColor.Medium,
        contentColor = if (selected) AndrocColor.Deep
        else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        modifier = Modifier.clickableNoRipple(onClick),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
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
            "运行中",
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
    onOpenCache: (SessionInfo) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    val active = model.isActive(session.id)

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
            .clickableNoRipple { model.openSession(session) }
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
