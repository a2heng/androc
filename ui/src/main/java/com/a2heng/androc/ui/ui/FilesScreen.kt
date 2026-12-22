package com.a2heng.androc.ui.ui

import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.More

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AddFolder
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.FsEntry
import com.a2heng.androc.ui.data.normPath

@Composable
fun FilesScreen(
    model: AppModel,
    wide: Boolean = false,
    standalone: Boolean = false,
    startDir: String? = null,
    listWidth: androidx.compose.ui.unit.Dp = 320.dp,
    sessionId: String? = null,
    useRememberedDir: Boolean = true,
) {
    // 从会话进入时：首次默认会话目录，之后默认该会话上次浏览的目录（按会话记忆）；
    // 从文件夹链接进入（useRememberedDir=false）直接打开被点的文件夹并更新记忆。
    LaunchedEffect(Unit) { model.ensureFilesHome() }
    LaunchedEffect(startDir, model.filesHome, sessionId, useRememberedDir) {
        model.ensureDrives()
        val remembered = model.sessionFsDir(sessionId)
        val target = when {
            startDir.isNullOrBlank() -> remembered
            useRememberedDir -> remembered ?: startDir
            else -> startDir
        }
        if (!target.isNullOrBlank()) {
            model.rememberSessionFsDir(sessionId, target)
            model.loadDir(target)
        } else {
            val home = model.filesHome.ifBlank { model.homeDir }
            if (home.isNotBlank()) model.loadDir(home)
            else if (model.fsDir.isBlank()) model.loadDir(null)
        }
    }

    val openDir: (String?) -> Unit = { dir ->
        model.rememberSessionFsDir(sessionId, dir)
        model.loadDir(dir)
    }
    FsListPane(model, onOpenDir = openDir)
}

@Composable
private fun FsListPane(
    model: AppModel,
    onOpenDir: (String?) -> Unit,
) {
    val rootBase = model.fsBase()
    var creatingFolder by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    // (完整路径, 当前名称)
    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(Modifier.fillMaxSize()) {
        val quickDirs = buildList {
            // 只有 Windows 服务端才有「此电脑」。
            val win = model.fsDrives.isNotEmpty() ||
                Regex("^[A-Za-z]:").containsMatchIn(model.homeDir)
            if (win) add("此电脑" to com.a2heng.androc.ui.data.AppModel.DRIVES_PATH)
            // Home 用服务器/本机真正的用户目录；远程 Windows 是 %USERPROFILE%。
            val home = model.filesHome.ifBlank { model.homeDir }.trimEnd('/')
            if (home.isNotBlank()) add("Home" to home)
            model.expandSessionDir(model.current?.directory)?.let { add("当前会话" to it) }
            model.sessions.forEach { s ->
                val dir = model.expandSessionDir(s.directory) ?: return@forEach
                if (none { it.second == dir }) {
                    add(dir.trimEnd('/').substringAfterLast('/').ifBlank { dir } to dir)
                }
            }
        }.distinctBy { it.second }.take(12)
        androidx.compose.foundation.layout.FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            quickDirs.forEach { (label, dir) ->
                FsChip(
                    label = label,
                    selected = model.fsDir.trimEnd('/') == dir.trimEnd('/'),
                ) {
                    onOpenDir(dir)
                }
            }
        }

        val up = parentDir(model.fsDir, rootBase)
        // 固定一行：左侧「上一级」、右侧「新建文件夹」；新建文件夹时原地变成输入框 + 创建/取消，
        // 并隐藏「上一级」。所有控件统一使用 Miuix 标准圆角矩形和同一高度，列表不会跳。
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (creatingFolder) {
                FolderNameInput(
                    value = folderName,
                    onValueChange = { folderName = it },
                    modifier = Modifier.weight(1f).height(FilesButtonHeight),
                )
                Spacer(Modifier.width(FilesButtonGap))
                TextButton(
                    text = "创建",
                    onClick = {
                        val name = folderName.trim().trim('/')
                        creatingFolder = false
                        folderName = ""
                        if (name.isNotEmpty()) {
                            model.createFolder(model.fsDir, name) {
                                model.loadDir(model.fsDir)
                            }
                        }
                    },
                    modifier = Modifier.height(FilesButtonHeight),
                    enabled = folderName.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                Spacer(Modifier.width(FilesButtonGap))
                TextButton(
                    text = "取消",
                    onClick = {
                        creatingFolder = false
                        folderName = ""
                    },
                    modifier = Modifier.height(FilesButtonHeight),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { up?.let { onOpenDir(it) } },
                        modifier = Modifier.height(FilesButtonHeight),
                        enabled = up != null,
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        Symbol(
                            MiuixIcons.Symbol.ChevronForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).rotate(-90f),
                            tint = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("上一级", style = MiuixTheme.textStyles.button)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { model.updateFilesReverseOrder(!model.filesReverseOrder) },
                        modifier = Modifier.height(FilesButtonHeight),
                        colors = if (model.filesReverseOrder) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                    ) {
                        Text("逆序", style = MiuixTheme.textStyles.button)
                    }
                }
                Button(
                    onClick = {
                        folderName = ""
                        creatingFolder = true
                    },
                    modifier = Modifier.height(FilesButtonHeight),
                    colors = ButtonDefaults.buttonColors(),
                ) {
                    Symbol(
                        MiuixIcons.Symbol.AddFolder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = LocalContentColor.current,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("新建文件夹", style = MiuixTheme.textStyles.button)
                }
            }
        }

        // 路径面包屑单独一行，不再带「文件」标题和「上一级」。
        Row(
            Modifier.fillMaxWidth().heightIn(min = 38.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FsBreadcrumb(
                dir = model.fsDir,
                base = rootBase,
                modifier = Modifier.weight(1f),
            ) {
                onOpenDir(it)
            }
            if (model.fsLoading) {
                Spacer(Modifier.width(6.dp))
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
        }

        model.fsError?.let {
            Text(
                it,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }

        if (model.fsEntries.isEmpty() && !model.fsLoading) {
            EmptyState("目录是空的")
        } else {
            val orderedEntries = if (model.filesReverseOrder) model.fsEntries.asReversed()
            else model.fsEntries
            LazyColumn(Modifier.fillMaxSize()) {
                items(orderedEntries, key = { it.path }) { entry ->
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    FsRow(
                        entry = entry,
                        onClick = {
                            val full = fullPath(model.fsDir.ifBlank { rootBase }, entry.path)
                            if (entry.isDir) onOpenDir(full)
                            else com.a2heng.androc.ui.PreviewActivity.startFile(context, full)
                        },
                        onLongClick = {
                            val full = fullPath(model.fsDir.ifBlank { rootBase }, entry.path)
                            scope.launch { shareEntry(context, full, entry.isDir) }
                        },
                        onRename = {
                            val full = fullPath(model.fsDir.ifBlank { rootBase }, entry.path)
                            renameTarget = full to entry.path.trimEnd('/').substringAfterLast('/')
                        },
                    )
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }

    renameTarget?.let { target ->
        val (full, currentName) = target
        var newName by remember(full) { mutableStateOf(currentName) }
        AppDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名", style = MiuixTheme.textStyles.title3) },
            text = {
                val nameState = androidx.compose.foundation.text.input.rememberTextFieldState(newName)
                var nameLast by remember { mutableStateOf(newName) }
                LaunchedEffect(newName) {
                    if (newName != nameLast && nameState.text.toString() != newName) {
                        nameState.setTextAndPlaceCursorAtEnd(newName)
                    }
                }
                LaunchedEffect(nameState) {
                    snapshotFlow { nameState.text.toString() }.collect { text ->
                        if (text != newName) {
                            nameLast = text
                            newName = text
                        }
                    }
                }
                top.yukonga.miuix.kmp.basic.TextField(
                    state = nameState,
                    modifier = Modifier.fillMaxWidth(),
                    label = "名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                )
            },
            confirmButton = {
                top.yukonga.miuix.kmp.basic.Button(
                    onClick = {
                    val name = newName.trim()
                    renameTarget = null
                    model.renamePath(full, name) { model.loadDir(model.fsDir) }
                    },
                    modifier = Modifier,
                    enabled = newName.isNotBlank() && newName.trim() != currentName,
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColorsPrimary(),
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        text = "重命名",
                        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                    )
                }
            },
            dismissButton = {
                top.yukonga.miuix.kmp.basic.Button(
                    onClick = { renameTarget = null },
                    modifier = Modifier,
                    enabled = true,
                    colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(),
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        text = "取消",
                        style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.button,
                    )
                }
            },
        )
    }

}

/** 把路径拆成可点击的面包屑：[显示名 to 绝对路径]，最后一段是当前目录。 */
private fun breadcrumbOf(dirRaw: String, baseRaw: String): List<Pair<String, String>> {
    val base = normPath(baseRaw).trimEnd('/')
    val dir = normPath(dirRaw).trimEnd('/').ifBlank { base }
    val out = mutableListOf<Pair<String, String>>()
    if (base.isNotBlank() && base != "/" && (dir == base || dir.startsWith("$base/"))) {
        out += "~" to base
        var cur = base
        dir.removePrefix(base).trim('/').split('/').filter { it.isNotBlank() }.forEach { name ->
            cur = "$cur/$name"
            out += name to cur
        }
        return out
    }
    if (Regex("^[A-Za-z]:").containsMatchIn(dir)) {
        val drive = dir.take(2)
        out += drive to "$drive/"
        var cur = drive
        dir.drop(2).trim('/').split('/').filter { it.isNotBlank() }.forEach { name ->
            cur = "$cur/$name"
            out += name to cur
        }
        return out
    }
    out += "/" to "/"
    var cur = ""
    dir.trim('/').split('/').filter { it.isNotBlank() }.forEach { name ->
        cur = "$cur/$name"
        out += name to cur
    }
    return out
}

@Composable
private fun FsBreadcrumb(
    dir: String,
    base: String,
    modifier: Modifier = Modifier,
    onJump: (String) -> Unit,
) {
    val segments = remember(dir, base) { breadcrumbOf(dir, base) }
    // 官方 Miuix 面包屑：胶囊项 + 箭头分隔，超宽时自己横向滚动
    top.yukonga.miuix.kmp.basic.BreadcrumbBar(
        items = segments.map { (label, path) ->
            top.yukonga.miuix.kmp.basic.BreadcrumbItem(path = path, text = label)
        },
        onItemClick = { index -> segments.getOrNull(index)?.let { onJump(it.second) } },
        modifier = modifier,
        highlightIndex = segments.lastIndex,
    )
}

private fun fullPath(root: String, relative: String): String = FsNav.join(root, relative)

private fun isUnder(base: String, path: String): Boolean {
    val b = normPath(base).trimEnd('/')
    val p = normPath(path).trimEnd('/')
    if (b.isEmpty()) return true
    return p == b || p.startsWith("$b/")
}

private fun sameRoot(a: String, b: String): Boolean? {
    val ra = Regex("^[A-Za-z]:").find(a)?.value?.lowercase()
    val rb = Regex("^[A-Za-z]:").find(b)?.value?.lowercase()
    if (ra != null || rb != null) return ra == rb
    return true
}

/** 已经是根（"/" 或 Windows 的 "D:/"）就没有上一级。 */
private fun isRootPath(p: String): Boolean =
    p.isEmpty() || p == "/" || Regex("^[A-Za-z]:$").matches(p)

/** 上一级；规则集中在 FsNav。 */
private fun parentDir(current: String, base: String): String? = FsNav.up(current, base)

/** Ruta visible: relativa a HOME; la propia raiz se muestra como "~". */
private fun pathLabel(base: String, dir: String): String {
    val b = normPath(base).trimEnd('/')
    val d = normPath(dir).trimEnd('/')
    return when {
        d.isBlank() -> "~"
        b.isNotEmpty() && d == b -> "~"
        b.isNotEmpty() && b != "/" && d.startsWith("$b/") -> "~" + d.removePrefix(b)
        else -> d
    }
}


private val FilesButtonHeight = 48.dp
private val FilesButtonGap = 12.dp

@Composable
private fun FsChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .squircleSurface(
                color = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.22f)
                else AndrocColor.RowCard,
                cornerRadius = 16.dp,
            )
            .clickableNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MiuixTheme.textStyles.footnote2.copy(
                fontSize = AndrocTextSize.DetailMeta,
                lineHeight = AndrocTextSize.MetaLineHeight,
            ),
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

private fun zipDir(src: File, dest: File) {
    ZipOutputStream(BufferedOutputStream(FileOutputStream(dest))).use { zos ->
        src.walkTopDown().forEach { f ->
            if (f == src) return@forEach
            val rel = f.relativeTo(src).path.replace('\\', '/')
            if (rel.isBlank()) return@forEach
            val name = if (f.isDirectory) "$rel/" else rel
            zos.putNextEntry(ZipEntry(name))
            if (f.isFile) f.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }
}

private suspend fun shareEntry(context: Context, path: String, isDir: Boolean) {
    val file = File(path)
    if (!file.exists()) return
    val shareFile = if (isDir) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, "正在打包文件夹…", Toast.LENGTH_SHORT).show()
        }
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share")
            dir.mkdirs()
            val safe = file.name.ifBlank { "folder" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val zip = File(dir, "$safe-${System.currentTimeMillis()}.zip")
            zipDir(file, zip)
            zip
        }
    } else file
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
    val mime = if (isDir) "application/zip" else {
        context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(shareFile.extension.lowercase())
            ?: "*/*"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    withContext(Dispatchers.Main) {
        context.startActivity(Intent.createChooser(intent, "共享"))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FsRow(
    entry: FsEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onRename: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .squircleSurface(
                color = AndrocColor.RowCard,
                cornerRadius = 16.dp,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileTypeIcon(
            path = entry.path,
            isDir = entry.isDir,
            size = 32.dp,
        )
        Spacer(Modifier.size(12.dp))
        Text(
            entry.path.trimEnd('/').substringAfterLast('/'),
            style = MiuixTheme.textStyles.body1,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(
                onClick = { menu = true },
                modifier = Modifier.size(30.dp),
                backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 16.dp,
                minHeight = 30.dp,
                minWidth = 30.dp,
            ) {
                top.yukonga.miuix.kmp.symbol.Symbol(
                    MiuixIcons.Symbol.More,
                    contentDescription = "更多",
                    modifier = Modifier.size(18.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
            top.yukonga.miuix.kmp.overlay.OverlayListPopup(
                show = menu,
                alignment = top.yukonga.miuix.kmp.basic.PopupPositionProvider.Align.TopEnd,
                onDismissRequest = { menu = false },
                // 菜单按内容自适应，但不能无限长：超过一屏的一半就在菜单内滚动
                maxHeight = 320.dp,
            ) {
                top.yukonga.miuix.kmp.basic.ListPopupColumn {
                    listOf("rename" to "重命名", "share" to "分享").forEach { (value, label) ->
                        CompactMenuRow(
                            label = label,
                            onClick = {
                                menu = false
                                when (value) {
                                    "rename" -> onRename()
                                    "share" -> onLongClick()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
