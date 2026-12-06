package com.a2heng.androc.ui.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationEventHandler
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.sp
import com.a2heng.androc.ui.SubagentActivity
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.Attachment
import com.a2heng.androc.ui.data.CommandInfo
import com.a2heng.androc.ui.data.FormField
import com.a2heng.androc.ui.data.FormInfo
import com.a2heng.androc.ui.data.Msg
import com.a2heng.androc.ui.data.Part
import com.a2heng.androc.ui.data.SessionInfo
import com.a2heng.androc.ui.data.Tokens
import com.a2heng.androc.ui.data.formatCost
import com.a2heng.androc.ui.data.friendlyError
import com.a2heng.androc.ui.data.formatTokens
import com.a2heng.androc.ui.data.rateLabel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    model: AppModel,
    session: SessionInfo,
    wide: Boolean = false,
    standalone: Boolean = false,
    onClose: () -> Unit = {},
) {
    var input by remember(session.id) { mutableStateOf(model.draft(session.id)) }
    var pickModel by remember { mutableStateOf(false) }
    var pickAgent by remember { mutableStateOf(false) }
    var revertTarget by remember { mutableStateOf<Msg?>(null) }
    var detailToolID by remember { mutableStateOf<String?>(null) }
    // 思考详情：live 表示点的是底部流式区，内容要继续跟着 model.liveReasoning 更新
    var reasoningView by remember { mutableStateOf<ReasoningView?>(null) }
    var cardView by remember { mutableStateOf<CardView?>(null) }
    var fileTarget by remember { mutableStateOf<String?>(null) }
    // 文本里的路径 → 文件预览卡。支持 file://、~/、绝对路径，以及相对当前会话目录的路径。
    val openPath: (String) -> Unit = { raw ->
        val abs = resolveFileRef(raw, session.directory, model.homeDir)
        fileTarget = abs
        model.openFile(abs)
    }

    var showCommands by remember { mutableStateOf(false) }
    var showUsage by remember { mutableStateOf(false) }
    var showFilePicker by remember { mutableStateOf(false) }
    var backProgress by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var backEdge by remember { androidx.compose.runtime.mutableIntStateOf(androidx.activity.BackEventCompat.EDGE_LEFT) }
    // Nav3 的 NavDisplay 会把真实的返回栈放进 backInfo；这里没有栈，
    // 至少告诉系统“退回列表”是一个有效的返回目标。
    val navBackState = rememberNavigationEventState(
        currentInfo = NavigationEventInfo.None,
        backInfo = listOf(NavigationEventInfo.None),
    )
    var shellsExpanded by remember { mutableStateOf(false) }
    var goalExpanded by remember { mutableStateOf(false) }
    val runningShells = model.shells.filter { it.sessionID == session.id }
    val goal = model.goal
    var confirmStop by remember { mutableStateOf(false) }
    LaunchedEffect(runningShells.isEmpty()) {
        if (runningShells.isEmpty()) shellsExpanded = false
    }
    LaunchedEffect(goal?.id) {
        if (goal == null) goalExpanded = false
    }
    val deviceCorner = rememberDeviceCornerRadius()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 调试：拖动调整聊天内容宽度（dp），0 表示自适应屏幕；用于验证不同宽度下的分列
    var simWidth by rememberSaveable { mutableStateOf(0f) }

    // 键盘只跟随「用户手势」：列表一离开底部就收起；只有在底部再往下拉才弹出。
    // 内容流式增长、程序滚动都不触发，避免正文/工具输出把键盘顶来顶去。
    // Android 的 IME 高度由系统控制，只能 show()/hide()，不能逐像素跟手。
    val keyboard = LocalSoftwareKeyboardController.current
    // 输入法先于页面返回：键盘开着时返回只收键盘，不退出会话。
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val imeVisibleState by androidx.compose.runtime.rememberUpdatedState(imeVisible)
    val composerFocus = remember { FocusRequester() }
    val atBottom by remember { derivedStateOf { !listState.canScrollBackward } }

    // 不在底部时冻结 live 内容：否则新的文字会不断改变底部 item 的高度，
    // 把用户正在看的那一行顶下去。回到/滑到底部后自动解冻。
    var frozenLive by remember(session.id) { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(atBottom, model.sending) {
        when {
            !atBottom && frozenLive == null &&
                (model.sending || model.liveText.isNotBlank() || model.liveReasoning.isNotBlank()) ->
                frozenLive = model.liveText to model.liveReasoning
            atBottom || !model.sending -> frozenLive = null
        }
    }
    val context = LocalContext.current
    val attachments = remember { mutableStateListOf<Attachment>() }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.take((6 - attachments.size).coerceAtLeast(0)).forEach { uri ->
                    val att = withContext(Dispatchers.IO) { loadImageAttachment(context, uri) }
                    if (att != null) attachments.add(att)
                }
            }
        }
    }

    // 其它 App 分享进来的文本 / 图片
    LaunchedEffect(model.pendingDraft, model.pendingAttachment) {
        if (model.pendingDraft != null || model.pendingAttachment != null) {
            val (text, image) = model.consumeDraft()
            if (!text.isNullOrBlank()) input = text
            if (image != null) attachments.add(image)
        }
    }

    LaunchedEffect(session.id) { model.loadMeta(session.directory) }
    LaunchedEffect(input, session.id) { model.saveDraft(session.id, input) }

    LaunchedEffect(session.id) {
        while (true) {
            model.refreshShells()
            kotlinx.coroutines.delay(3000)
        }
    }

    // 发出 pending / 新消息后回到最底部（reverseLayout 的 0 就是底部）
    // 只在队列变多时滚到底，队列被取走/撤回时不要来回跳
    var lastQueueSize by remember(session.id) { mutableStateOf(0) }
    LaunchedEffect(model.queue.size) {
        // 只有本来就在底部才跟随队列；正在看历史时不要被新的 pending 拽回去。
        if (model.queue.size > lastQueueSize && model.queue.isNotEmpty() && !listState.canScrollBackward) {
            listState.animateScrollToItem(0)
        }
        lastQueueSize = model.queue.size
    }

    // 滚动到最上面（reverseLayout 的末尾）时，继续往更早翻一页
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (last, total) ->
            if (total > 0 && last >= total - 4) model.loadOlderMessages()
        }
    }

    val pendingPermissions = model.permissions.filter { it.sessionID == session.id }
    val pendingForms = model.forms.filter { it.sessionID == session.id }
    // 通过 API 新建的会话在服务端没有 model 字段，从最后一条 assistant 消息里补
    val effectiveModel = session.model ?: model.messages.lastOrNull { it.model != null }?.model
    val isGoModel = effectiveModel?.providerID == "opencode-go"
    val goMonthly = if (isGoModel) model.goLimits?.go?.monthly else null
    LaunchedEffect(isGoModel, session.id) {
        if (isGoModel) model.loadGoUsage(session.directory)
    }
    val lastTokens = model.messages.lastOrNull { it.isAssistant && it.tokens != null }?.tokens
    // 命中率用整个会话的累计口径（服务端 session.tokens 就是全会话汇总），
    // 上下文占用仍然只看最近一步（context 是单次请求的窗口占用）。
    val aggregateTokens = session.tokens
        ?: model.messages.mapNotNull { it.tokens }.reduceOrNull { a, b -> a.plus(b) }
    val contextLimit = effectiveModel?.let { model.contextLimits[it.id] } ?: 0L
    val contextUsed = (lastTokens?.input ?: 0L) + (lastTokens?.cacheRead ?: 0L) + (lastTokens?.cacheWrite ?: 0L)
    val contextPct = if (contextLimit > 0 && contextUsed > 0) {
        (contextUsed * 100.0 / contextLimit).coerceIn(0.0, 100.0)
    } else {
        null
    }
    val contextColor = contextPct?.let {
        contextUsageColor(it, MaterialTheme.colorScheme.background.luminanceIsDark())
    } ?: MaterialTheme.colorScheme.onSurfaceVariant
    if (!standalone) {
    // 新版 NavigationEvent 管线（Navigation 3 / Material3 同款），
    // 不再用已废弃的 PredictiveBackHandler。
    LaunchedEffect(navBackState) {
        snapshotFlow { navBackState.transitionState }.collect { ts ->
            if (ts is NavigationEventTransitionState.InProgress) {
                val ev = ts.latestEvent
                backProgress = ev.progress
                backEdge = if (ev.swipeEdge == 1) {
                    androidx.activity.BackEventCompat.EDGE_RIGHT
                } else {
                    androidx.activity.BackEventCompat.EDGE_LEFT
                }
            } else {
                backProgress = 0f
            }
        }
    }
    NavigationEventHandler(
        state = navBackState,
        isBackEnabled = !imeVisibleState,
        onBackCancelled = {
            backProgress = 0f
        },
        onBackCompleted = {
            val startP = backProgress.coerceIn(0f, 1f)
            scope.launch {
                androidx.compose.animation.core.animate(
                    startP,
                    1f,
                    animationSpec = tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                ) { value, _ -> backProgress = value }
                model.closeSession()
                model.refreshSessions()
            }
        },
    )
    }

    Scaffold(
        modifier = Modifier.graphicsLayer {
            val p = backProgress.coerceIn(0f, 1f)
            if (p > 0f) {
                val direction = if (backEdge == androidx.activity.BackEventCompat.EDGE_RIGHT) -1f else 1f
                translationX = size.width * p * direction
                val scale = 1f - 0.18f * p
                scaleX = scale
                scaleY = scale
                shape = RoundedCornerShape(deviceCorner * p)
                clip = true
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (wide) Modifier
                            else Modifier.windowInsetsPadding(WindowInsets.statusBars),
                        )
                        .padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(AndrocColor.Soft, CircleShape)
                            .clickableNoRipple {
                                if (standalone) {
                                    onClose()
                                } else {
                                    model.closeSession()
                                    model.refreshSessions()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    // 标题带上项目名，避免在同名会话之间走错。
                    val projectName = session.directory.trimEnd('/')
                        .substringAfterLast('/')
                        .ifBlank { session.directory }
                    val titleText = if (projectName.isBlank()) session.shortTitle
                    else "$projectName · ${session.shortTitle}"
                    if (wide) {
                        // 宽屏：标题 + 模型/模式压成一行，顶栏高度和左侧按钮条对齐
                        Text(
                            titleText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            Modifier.widthIn(max = 320.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ModelControlCard(
                                model = model,
                                session = session,
                                onClick = {
                                    model.loadMeta(session.directory)
                                    pickModel = true
                                },
                                modifier = Modifier.weight(1f),
                                compact = true,
                            )
                            AgentControlCard(
                                model = model,
                                session = session,
                                fill = false,
                                compact = true,
                                onClick = {
                                    model.loadMeta(session.directory)
                                    pickAgent = true
                                },
                            )
                        }
                    } else {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ModelControlCard(
                                    model = model,
                                    session = session,
                                    onClick = {
                                        model.loadMeta(session.directory)
                                        pickModel = true
                                    },
                                    modifier = Modifier.weight(1f),
                                    compact = true,
                                )
                                AgentControlCard(
                                    model = model,
                                    session = session,
                                    fill = false,
                                    compact = true,
                                    onClick = {
                                        model.loadMeta(session.directory)
                                        pickAgent = true
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column {
            if (model.current?.revertMessageID?.isNotBlank() == true) {
                RevertNoticeBar(onUndo = { model.clearRevert() })
            }
            ChatComposer(
                model = model,
                busy = model.sending,
                value = input,
                onChange = { input = it },
                attachments = attachments,
                onPickImage = { imagePicker.launch("image/*") },
                onPickFile = { showFilePicker = true },
                onPickCommand = { showCommands = true; model.loadMeta(session.directory) },
                onRemoveAttachment = { attachments.removeAt(it) },
                onStop = { confirmStop = true },
                focusRequester = composerFocus,
                showInput = true,
                onSend = {
                    val text = input.trim()
                    if (text.isNotEmpty() || attachments.isNotEmpty()) {
                        input = ""
                        // 用「服务端命令 + 客户端内建命令」合并后的列表判断：
                        // compact 这类命令不在 /api/command 里，只看 model.commands 会被当成普通文本发出去。
                        // 命令必须带斜杠：裸写的 compact / interrupt 等一律当普通文本发出去，避免误触发。
                        val cmd = allCommands(model).firstOrNull {
                            text == "/" + it.name || text.startsWith("/" + it.name + " ")
                        }
                        if (cmd != null) {
                            when (cmd.name) {
                                "compact" -> model.compactSession()
                                "interrupt" -> model.interrupt()
                                "model" -> pickModel = true
                                "agent" -> pickAgent = true
                                "reload" -> model.reloadConfig()
                                "usage" -> {
                                    if (resolvedModel(model, session)?.providerID == "opencode-go") {
                                        model.loadGoUsage(session.directory, force = true)
                                        showUsage = true
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "当前模型不是 OpenCode Go，没有 Go 额度",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                                else -> model.runCommand(
                                    cmd.name,
                                    text.removePrefix("/" + cmd.name).trim(),
                                    attachments.toList(),
                                )
                            }
                        } else {
                            model.sendPrompt(text, attachments.toList())
                        }
                        attachments.clear()
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                },
            ) {
                ChatStatusBar(
                    model = model,
                    tokens = aggregateTokens,
                    hitLabel = aggregateTokens?.let { rateLabel(it.hitRate) } ?: "—",
                    hitColor = aggregateTokens?.let {
                        rateColor(it.hitRate, MaterialTheme.colorScheme.background.luminanceIsDark())
                    } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    costLabel = session.cost.takeIf { it > 0 }?.let { formatCost(it) },
                    goLabel = goMonthly?.let { goQuotaPercent(it.percent) },
                    goColor = goMonthly?.let {
                        goQuotaColor(it.percent, MaterialTheme.colorScheme.background.luminanceIsDark())
                    } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    onUsage = { showUsage = true },
                    contextPct = contextPct,
                    contextColor = contextColor,
                    onToggleDetail = {
                        model.updateDetailLevel(nextDetailLevel(model.detailLevel))
                    },
                    onGit = {
                        model.closeGit()
                        com.a2heng.androc.ui.GitActivity.start(context, session.directory)
                    },
                    onCache = {
                        com.a2heng.androc.ui.CacheActivity.start(context, session)
                    },
                    onFiles = {
                        model.closeGit()
                        com.a2heng.androc.ui.FilesActivity.start(context, session.directory)
                    },
                    onTerminal = {
                        model.closeGit()
                        model.loadPtys()
                        com.a2heng.androc.ui.TerminalActivity.start(context)
                    },
                )
            }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {

            if (pendingPermissions.isNotEmpty()) {
                // 权限请求用弹窗，避免被长对话挤到屏幕外
                val req = pendingPermissions.first()
                AppDialog(
                    onDismissRequest = { },
                    title = { Text("需要你的确认") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(req.action, fontWeight = FontWeight.SemiBold)
                            if (req.resources.isNotEmpty()) {
                                Text(
                                    req.resources.joinToString("\n").take(1200),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (req.message.isNotBlank()) {
                                Text(req.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { model.replyPermission(req, "once") }) { Text("允许一次") }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = { model.replyPermission(req, "reject") }) {
                                Text("拒绝", color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = { model.replyPermission(req, "always") }) { Text("总是允许") }
                        }
                    },
                )
            }

            if (model.messagesLoading && model.messages.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            } else {
                // 瀑布流和 Pending 分开：Pending 固定在输入框上方，不参与消息列表滚动
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .pointerInput(Unit) {
                                // 只观察、不消费：Initial pass 读手指轨迹，列表滚动仍然由 LazyColumn 自己处理。
                                val threshold = 28.dp.toPx()
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial,
                                    )
                                    var lastY = down.position.y
                                    var totalY = 0f
                                    var hidden = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        totalY += change.position.y - lastY
                                        lastY = change.position.y
                                        // 只处理往下滚：收起键盘。往上滚不做任何事。
                                        if (!hidden && totalY > threshold) {
                                            hidden = true
                                            keyboard?.hide()
                                        }
                                        if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                                    }
                                }
                            },
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = (if (simWidth > 0f) Modifier.width(simWidth.dp).fillMaxHeight()
                            else Modifier.fillMaxSize()).align(Alignment.TopCenter),
                            reverseLayout = true,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                if (model.detailLevel == "compact") 8.dp else 12.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            val liveText = frozenLive?.first ?: model.liveText
                            val liveReasoning = frozenLive?.second ?: model.liveReasoning
                            if (frozenLive != null || liveReasoning.isNotBlank() || liveText.isNotBlank() || model.sending) {
                                item(key = "live") {
                                    LiveBubble(
                                        model,
                                        model.detailLevel,
                                        text = liveText,
                                        reasoning = liveReasoning,
                                        sending = frozenLive == null && model.sending,
                                        onOpenReasoning = { reasoningView = ReasoningView(it, live = true) },
                                        onOpenPath = openPath,
                                    )
                                }
                            }
                            model.statusNotice?.let { notice ->
                                item(key = "status-notice") {
                                    SelectionContainer {
                                    ConversationCard(
                                        title = if (notice.contains("重试")) "重试中" else "状态",
                                        body = notice,
                                        detail = model.detailLevel,
                                        icon = Icons.Rounded.Sync,
                                        emphasis = true,
                                        onClose = { model.clearNotice() },
                                        onOpen = { cardView = CardView("状态", notice) },
                                    )
                                    }
                                }
                            }
                            val runs = buildRuns(model.messages.asReversed())
                            items(
                                items = runs,
                                // key 固定用 run 里最新那条消息的 id：老的并进来 key 不变，避免 item 重建导致错位
                                key = { run -> run.messages.first().id },
                                contentType = { "run" },
                            ) { run ->
                                // 卡片出现/消失统一用 CardMotion（淡入淡出，不位移）。
                                // 精简模式行更密，关掉逐项淡入，避免快速滑动时像卡顿/闪烁。
                                Box(
                                    Modifier
                                        .then(
                                            if (model.detailLevel == "compact") Modifier
                                            else Modifier.animateItem(
                                                fadeInSpec = CardMotion.FadeIn,
                                                placementSpec = null,
                                                fadeOutSpec = CardMotion.FadeOut,
                                            ),
                                        )
                                        .clipToBounds(),
                                ) {
                                    if (run.messages.size == 1) {
                                        val msg = run.messages[0]
                                        MessageItem(
                                            msg = model.displayMessage(msg),
                                            detail = model.detailLevel,
                                            baseDir = session.directory,
                                            onBackground = { model.backgroundCurrent() },
                                            onOpenReasoning = {
                                                reasoningView = ReasoningView(it, live = false, rate = msg.tokens?.hitRate)
                                            },
                                            onLongPressUser = { revertTarget = it },
                                            onOpenTool = { detailToolID = it.toolID },
                                            onOpenPath = openPath,
                                            onOpenCard = { title, body, markdown ->
                                                cardView = CardView(title, body, markdown)
                                            },
                                            onOpenSubagent = { tool ->
                                                openSubagent(tool, model, session, context) {
                                                    detailToolID = tool.toolID
                                                }
                                            },
                                        )
                                    } else {
                                        AssistantRunItem(
                                            messages = run.messages.map { model.displayMessage(it) },
                                            detail = model.detailLevel,
                                            baseDir = session.directory,
                                            onBackground = { model.backgroundCurrent() },
                                            onOpenReasoning = { reasoningView = ReasoningView(it, live = false) },
                                            onOpenTool = { detailToolID = it.toolID },
                                            onOpenPath = openPath,
                                            onOpenSubagent = { tool ->
                                                openSubagent(tool, model, session, context) {
                                                    detailToolID = tool.toolID
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                            if (model.loadingOlderMessages) {
                                item(key = "older-loading") {
                                    Box(
                                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                            }
                        }
                        // 调试滑块：DEBUG_WIDTH_SLIDER 打开时显示，拖动调整内容宽度（dp）
                        if (DEBUG_WIDTH_SLIDER) {
                            Surface(
                                color = AndrocColor.Medium,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(
                                        if (simWidth > 0f) "宽度 ${simWidth.toInt()}dp" else "宽度 自适应",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        androidx.compose.material3.Slider(
                                            value = if (simWidth > 0f) simWidth else 340f,
                                            onValueChange = { simWidth = it },
                                            valueRange = 180f..800f,
                                            modifier = Modifier.width(150.dp),
                                        )
                                        TextButton(onClick = { simWidth = 0f }) {
                                            Text("自适应", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                        if (!atBottom) {
                            SmallScrollToBottom(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 12.dp),
                            ) {
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        }
                        if (model.shells.any { it.sessionID == session.id }) {
                            // 悬浮球放到整屏层（Scaffold 外面），展开的卡片才能和
                            // 工具/思考/文件详情一样居中、背景渐暗。
                        }
                    }
                }
            }
        }

        // 气泡栈：位置可在设置里选右下角或右上角。
        // 从边缘往里的顺序固定是 Pending → 后台 Shell → 目标，目标优先级最高。
        if (runningShells.isNotEmpty() || model.queue.isNotEmpty() || goal != null) {
            val atTop = model.bubblePosition == "top"
            Column(
                Modifier
                    .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(top = if (atTop) 2.dp else 0.dp, bottom = if (atTop) 0.dp else 2.dp),
                horizontalAlignment = Alignment.End,
            ) {
                if (atTop) {
                    if (model.queue.isNotEmpty()) {
                        PendingRows(model) { restored -> input = restored }
                    }
                    if (runningShells.isNotEmpty()) {
                        if (model.queue.isNotEmpty()) Spacer(Modifier.height(2.dp))
                        Box(Modifier.padding(end = 8.dp)) {
                            ShellsPill(runningShells) { shellsExpanded = true }
                        }
                    }
                    if (goal != null) {
                        if (model.queue.isNotEmpty() || runningShells.isNotEmpty()) Spacer(Modifier.height(2.dp))
                        Box(Modifier.padding(end = 8.dp)) {
                            GoalPill(goal) { goalExpanded = true }
                        }
                    }
                } else {
                    if (goal != null) {
                        Box(Modifier.padding(end = 8.dp)) {
                            GoalPill(goal) { goalExpanded = true }
                        }
                        if (model.queue.isNotEmpty() || runningShells.isNotEmpty()) Spacer(Modifier.height(2.dp))
                    }
                    if (runningShells.isNotEmpty()) {
                        // 与 Pending 胶囊的右边缘对齐（PendingRows 的 horizontal = 8dp）
                        Box(Modifier.padding(end = 8.dp)) {
                            ShellsPill(runningShells) { shellsExpanded = true }
                        }
                        if (model.queue.isNotEmpty()) Spacer(Modifier.height(2.dp))
                    }
                    if (model.queue.isNotEmpty()) {
                        PendingRows(model) { restored -> input = restored }
                    }
                }
            }
        }

        }
    }



    // 后台 shell 悬浮球 + 展开卡片：放在 Scaffold 外面，和详情卡共用 DetailOverlay。
    if (runningShells.isNotEmpty()) {
        FloatingShells(
            model = model,
            sessionID = session.id,
            expanded = shellsExpanded,
            onExpandedChange = { shellsExpanded = it },
        )
    }

    FloatingGoal(
        goal = goal,
        expanded = goalExpanded,
        onExpandedChange = { goalExpanded = it },
        onCommand = { action -> model.goalControl(action) },
    )

    if (pickModel) {
        ModelPickerSheet(
            model = model,
            title = "选择模型",
            selected = resolvedModel(model, session),
            onPick = { ref -> if (ref != null) model.chooseModel(ref) },
            onDismiss = { pickModel = false },
        )
    }

    if (pickAgent) {
        AgentPickerSheet(
            agents = agentOptions(model.agents),
            selectedId = resolvedAgentId(model, session),
            onPick = { id ->
                model.chooseAgent(id)
                pickAgent = false
            },
            onDismiss = { pickAgent = false },
        )
    }

    if (showUsage) {
        GoUsageSheet(model = model, onDismiss = { showUsage = false })
    }

    pendingForms.firstOrNull()?.let { form ->
        FormDialog(
            form = form,
            onDismiss = { model.dismissForm(form.id) },
            onSubmit = { answer -> model.replyForm(form, answer) },
        )
    }

    revertTarget?.let { msg ->
        AppDialog(
            onDismissRequest = { revertTarget = null },
            title = { Text("回退到这条消息？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RevertOptionRow(
                        title = "回退对话",
                        desc = "隐藏这条消息及之后的对话，保留文件改动。" +
                            "发送新消息后才会永久生效，之前可以撤销回退。",
                        onClick = {
                            model.revertTo(msg.id, files = false, text = msg.text)
                            revertTarget = null
                        },
                    )
                    RevertOptionRow(
                        title = "回退并还原文件",
                        desc = "隐藏消息的同时，把这段对话修改过的文件还原到回退点。" +
                            "撤销回退时文件也会一起恢复。",
                        danger = true,
                        onClick = {
                            model.revertTo(msg.id, files = true, text = msg.text)
                            revertTarget = null
                        },
                    )
                    RevertOptionRow(
                        title = "复制这条消息",
                        desc = "只把文字复制到剪贴板，不改变对话。",
                        enabled = msg.text.isNotBlank(),
                        onClick = {
                            if (msg.text.isNotBlank()) {
                                copyToClipboard(context, msg.text)
                                revertTarget = null
                            }
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { revertTarget = null }) { Text("取消") }
            },
        )
    }

    if (confirmStop) {
        AppDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("停止当前任务？") },
            text = {
                Text(
                    "会中断这个会话正在进行的回答（等同于把运行中的任务停下来）。",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    model.interrupt()
                }) { Text("停止", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text("继续") }
            },
        )
    }

    fileTarget?.let { path ->
        DetailOverlay(onDismiss = { fileTarget = null; model.closeFile() }) { close ->
            FilePreviewCard(model, path, close)
        }
    }

    // 详情卡每次重组都从最新消息里取，运行中的工具/思考在弹窗里也能继续更新
    val detailToolMsg = detailToolID?.let { id ->
        model.messages.firstOrNull { m -> m.parts.any { it is Part.Tool && it.toolID == id } }
    }
    val detailTool = detailToolID?.let { id ->
        detailToolMsg?.parts?.filterIsInstance<Part.Tool>()?.firstOrNull { it.toolID == id }
    }
    // 流式思考：把最新内容持续写进状态，否则流式结束后会退回“点开那一刻”的旧内容
    LaunchedEffect(model.liveReasoning, reasoningView?.live) {
        val view = reasoningView ?: return@LaunchedEffect
        if (view.live && model.liveReasoning.isNotBlank()) {
            reasoningView = view.copy(text = model.liveReasoning)
        }
    }
    val reasoningShown = reasoningView

    if (wide) {
        // 宽屏：详情做成右侧面板（聊天仍然可见），点另一张卡直接换内容
        detailTool?.let { tool ->
            SideDetailPane(onDismiss = { detailToolID = null }) { close ->
                ToolDetailCard(
                    tool,
                    session.directory,
                    close,
                    openPath,
                    rate = detailToolMsg?.tokens?.hitRate,
                )
            }
        }
        reasoningShown?.let { view ->
            SideDetailPane(onDismiss = { reasoningView = null }) { close ->
                ReasoningDetailCard(view.text, view.live, close, detail = model.detailLevel, rate = view.rate)
            }
        }
        cardView?.let { card ->
            SideDetailPane(onDismiss = { cardView = null }) { close ->
                ReasoningDetailCard(
                    card.body, false, close, card.title, cardIcon(card.title), model.detailLevel,
                    markdown = card.markdown,
                )
            }
        }
    } else {
        detailTool?.let { tool ->
            DetailOverlay(onDismiss = { detailToolID = null }) { close ->
                ToolDetailCard(
                    tool,
                    session.directory,
                    close,
                    openPath,
                    rate = detailToolMsg?.tokens?.hitRate,
                )
            }
        }
        reasoningShown?.let { view ->
            DetailOverlay(onDismiss = { reasoningView = null }) { close ->
                ReasoningDetailCard(view.text, view.live, close, detail = model.detailLevel, rate = view.rate)
            }
        }
        cardView?.let { card ->
            DetailOverlay(onDismiss = { cardView = null }) { close ->
                ReasoningDetailCard(
                    card.body, false, close, card.title, cardIcon(card.title), model.detailLevel,
                    markdown = card.markdown,
                )
            }
        }
    }

    PickerPageHost(visible = showFilePicker, onBack = { showFilePicker = false }) {
        FileMentionPage(
            model = model,
            startDir = session.directory.ifBlank { model.homeDir },
            onDismiss = { showFilePicker = false },
        ) { absolute ->
            val base = session.directory.ifBlank { model.homeDir }
            val rel = if (base.isNotBlank() && absolute.startsWith("$base/")) {
                absolute.removePrefix("$base/")
            } else {
                absolute
            }
            input = (input.trimEnd() + " @" + rel + " ").trimStart()
        }
    }

    PickerPageHost(visible = showCommands, onBack = { showCommands = false }) {
        PickerPage(title = "命令", onBack = { showCommands = false }) {
            val commandList = allCommands(model)
            if (commandList.isEmpty()) {
                EmptyState("没有可用命令")
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(commandList, key = { it.name }) { cmd ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickableNoRipple {
                                    showCommands = false
                                    input = "/" + cmd.name + " " + input.trim()
                                }
                                .padding(vertical = 10.dp),
                        ) {
                            Column {
                                Text("/${cmd.name}", style = MaterialTheme.typography.bodyLarge)
                                if (cmd.description.isNotBlank()) {
                                    Text(
                                        cmd.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun ChatComposer(
    model: AppModel,
    busy: Boolean,
    value: String,
    onChange: (String) -> Unit,
    attachments: List<Attachment>,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onPickCommand: () -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    focusRequester: FocusRequester,
    showInput: Boolean = true,
    footer: @Composable () -> Unit = {},
) {
    var actionsOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var attachmentPreview by remember { mutableStateOf<Int?>(null) }
    val rotation by animateFloatAsState(if (actionsOpen) 45f else 0f, label = "plus-rotate")
    val slashQuery = if (value.startsWith("/") && !value.contains(' ')) value.substring(1) else null
    val suggestions = if (slashQuery == null) {
        emptyList()
    } else {
        allCommands(model)
            .filter { it.name.contains(slashQuery, ignoreCase = true) }
            .take(6)
    }
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        ) {
            if (showInput) {
            if (suggestions.isNotEmpty()) {
                Surface(
                    color = AndrocColor.Medium,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Column {
                        suggestions.forEach { cmd ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickableNoRipple { onChange("/" + cmd.name + " ") }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "/" + cmd.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    cmd.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (attachments.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    attachments.forEachIndexed { index, att ->
                        Box {
                            val bmp = remember(att.base64) {
                                decodeDataUri("data:${att.mime};base64,${att.base64}", 240)
                            }
                            if (bmp != null) {
                                Box(
                                    Modifier
                                        .size(58.dp)
                                        .background(AndrocColor.Medium, RoundedCornerShape(8.dp))
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickableNoRipple { attachmentPreview = index },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "查看附件",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(18.dp)
                                    .background(MaterialTheme.colorScheme.error, CircleShape)
                                    .clickableNoRipple { onRemoveAttachment(index) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "移除",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
                attachmentPreview?.let { index ->
                    ZoomableImagePagerDialog(
                        attachments.map { "data:${it.mime};base64,${it.base64}" },
                        index,
                        "附件图片",
                    ) { attachmentPreview = null }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .background(AndrocColor.Soft, CircleShape)
                        .clickableNoRipple { actionsOpen = !actionsOpen },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = if (actionsOpen) "收起" else "添加",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp).rotate(rotation),
                    )
                }
                AnimatedVisibility(
                    visible = actionsOpen,
                    enter = androidx.compose.animation.fadeIn(
                        animationSpec = tween(durationMillis = 110),
                    ) + androidx.compose.animation.scaleIn(
                        initialScale = 0.92f,
                        animationSpec = tween(
                            durationMillis = 140,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                    ),
                    exit = androidx.compose.animation.fadeOut(
                        animationSpec = tween(durationMillis = 90),
                    ) + androidx.compose.animation.scaleOut(
                        targetScale = 0.92f,
                        animationSpec = tween(
                            durationMillis = 100,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                    ),
                ) {
                    Row(
                        Modifier.padding(start = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComposerAction(Icons.Rounded.AddPhotoAlternate, "图片", 26, MaterialTheme.colorScheme.primary, onPickImage)
                        ComposerAction(Icons.Rounded.NoteAdd, "文件", 24, MaterialTheme.colorScheme.primary, onPickFile)
                        ComposerAction(Icons.Rounded.Terminal, "命令", 23, MaterialTheme.colorScheme.primary, onPickCommand)
                    }
                }
                Spacer(Modifier.width(6.dp))
                val hint = when {
                    !busy -> "发消息给 opencode…"
                    model.sendMode == "steer" -> "运行中 · 引导当前回答"
                    model.sendMode == "interrupt" -> "运行中 · 中断后发送"
                    else -> "运行中 · 结束后再发"
                }
                // 自绘输入框：比 OutlinedTextField 的默认内边距紧凑，清空按钮能贴右上角
                Surface(
                    color = AndrocColor.Medium,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                ) {
                    Box(
                        Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = value,
                            onValueChange = onChange,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            maxLines = 5,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .padding(end = if (value.isEmpty()) 0.dp else 24.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (value.isEmpty() && !actionsOpen) {
                                        Text(
                                            hint,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                        // 清空按钮贴在输入框右上角；点了先弹确认，避免误删刚打的字
                        if (value.isNotEmpty()) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickableNoRipple { confirmClear = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "清空输入",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                val hasContent = value.isNotBlank() || attachments.isNotEmpty()
                val stopMode = !hasContent && busy
                FloatingActionButton(
                    onClick = {
                        when {
                            hasContent -> onSend()
                            stopMode -> onStop()
                        }
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .alpha(if (hasContent || stopMode) 1f else 0.45f),
                    containerColor = when {
                        hasContent -> AndrocColor.Soft
                        stopMode -> MaterialTheme.colorScheme.error
                        else -> AndrocColor.Medium
                    },
                    contentColor = when {
                        hasContent -> MaterialTheme.colorScheme.onPrimary
                        stopMode -> MaterialTheme.colorScheme.onError
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    shape = CircleShape,
                ) {
                    Icon(
                        if (stopMode) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = if (stopMode) "停止" else "发送",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            }
            footer()
        }
    }

    if (confirmClear) {
        AppDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空输入？") },
            text = {
                Text(
                    "只会清空输入框里还没发出去的文字，已附加的图片/文件不受影响。",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onChange("")
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DialogBackButton(onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(32.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = AndrocColor.MediumStrong,
            contentColor = AndrocColor.OnMedium,
        ),
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "返回",
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun InfoChip(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .height(34.dp)
            .background(AndrocColor.Medium, shape)
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 输入区下方的一排状态底栏：ctx / 命中 / 颗粒度 / Git / ↑↓ / 花费。
 * 不横向滚动；其余信息（上下文、tokens、显示细节、Git、打开的会话）在顶栏「⋮」里。
 */
@Composable
private fun ChatStatusBar(
    model: AppModel,
    tokens: Tokens?,
    hitLabel: String,
    hitColor: Color,
    costLabel: String?,
    goLabel: String? = null,
    goColor: Color = Color.Unspecified,
    onUsage: () -> Unit = {},
    contextPct: Double?,
    contextColor: Color,
    onToggleDetail: () -> Unit,
    onGit: () -> Unit,
    onCache: () -> Unit,
    onFiles: () -> Unit = {},
    onTerminal: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusChip2("ctx", contextPct?.let { "${it.roundToInt()}%" } ?: "—", contextColor)
        StatusChip2("命中", hitLabel, hitColor, onClick = onCache)
        StatusChip2("显示", detailLevelLabel(model.detailLevel), onClick = onToggleDetail)
        StatusIcon(Icons.Outlined.AccountTree, "Git", onGit)
        StatusIcon(Icons.Rounded.FolderOpen, "文件", onFiles)
        StatusIcon(Icons.Rounded.Terminal, "终端", onTerminal)
        if (costLabel != null) {
            StatusChip2("花费", costLabel)
        } else if (goLabel != null) {
            StatusChip2("Go", goLabel, goColor, onClick = onUsage)
        } else {
            StatusChip2("花费", "—")
        }
    }

}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BarSlot(
    weight: Float,
    content: @Composable () -> Unit,
) {
    Box(Modifier.weight(weight), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun BarText(
    label: String,
    value: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier)
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label.isNotBlank()) {
            Text(
                label,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
            if (value.isNotBlank()) Spacer(Modifier.width(2.dp))
        }
        if (value.isNotBlank()) Text(
            value,
            fontSize = 9.sp,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun BarText2(
    title: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier)
            .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            value,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun BarDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(12.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
    )
}

@Composable
private fun TokenInline(tokens: Tokens?, onClick: (() -> Unit)? = null) {
    Text(
        "↑ ${tokens?.let { formatTokens(it.input) } ?: "—"}  ↓ ${tokens?.let { formatTokens(it.output) } ?: "—"}",
        fontSize = 9.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier)
            .padding(horizontal = 5.dp),
    )
}

@Composable
private fun StatusChip2(
    title: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .heightIn(min = 32.dp)
            .background(AndrocColor.Medium, RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            title,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            value,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun StatusIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(32.dp)
            .background(AndrocColor.Medium, RoundedCornerShape(10.dp))
            .clickableNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StatusChip(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val shape = RoundedCornerShape(10.dp)
    // 全部胶囊共用同一个中强调底；强调项只把文字换成深主题色。
    val bg = AndrocColor.Medium
    val fg = if (emphasized) AndrocColor.Deep else valueColor
    Row(
        modifier
            .height(24.dp)
            .background(bg, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (label.isNotBlank()) {
            Text(
                label,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (value.isNotBlank()) Text(
            value,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 顶栏右侧：tokens 上下两行（上是输入、下是输出），单位自动 k / M。 */
@Composable
private fun TokenStack(tokens: Tokens?, onClick: (() -> Unit)? = null) {
    // 和左边胶囊同一套中强调底，左对齐，上下两行
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AndrocColor.Medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(
            tokens?.let { "↑ ${formatTokens(it.input)}" } ?: "↑ —",
            fontSize = 9.sp,
            lineHeight = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            tokens?.let { "↓ ${formatTokens(it.output)}" } ?: "↓ —",
            fontSize = 9.sp,
            lineHeight = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun MetaText(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
) {
    Text(
        text,
        fontSize = 9.5.sp,
        lineHeight = 11.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier,
    )
}

@Composable
private fun MetaDot() {
    Text(
        "·",
        fontSize = 9.5.sp,
        lineHeight = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.padding(horizontal = 3.dp),
    )
}

/** 调试开关：为 true 时显示宽度滑块，用来验证不同宽度下的分列；正式使用保持 false。 */
private const val DEBUG_WIDTH_SLIDER = false

/** 胶囊列数：按尺寸给目标宽度，列数随可用宽度自动增加（手机约 3/2/1，横屏更多）。 */
private fun capsuleColumns(level: String, width: androidx.compose.ui.unit.Dp): Int {
    // 小：手机两列；中/大：手机一列，宽屏（横屏/平板）按宽度自动变两列
    val target = if (level == "compact") 168.dp else 340.dp
    // 用四舍五入而不是截断：手机内容宽约 328dp 时 (328+3)/168 = 1.97，
    // 截断成 1 列就永远摆不出贪吃蛇（实测就是这个问题）。
    return (((width + 3.dp) / target).roundToInt()).coerceAtLeast(1)
}

/** 小 = 两行；中 = 四行；大 = 六行。 */
private fun capsuleLines(level: String): Int = when (level) {
    "compact" -> 2
    "full" -> 4
    else -> 6
}

/** 估算一张卡片占几行，用来把后续卡片补到最矮的列（贪吃蛇）。 */
private fun partLines(part: Part, level: String): Int = when (part) {
    is Part.Reasoning -> capsuleLines(level)
    is Part.Tool -> {
        val name = part.name.lowercase()
        when {
            name in setOf("shell", "bash", "sh") -> capsuleLines(level)
            part.name in setOf("edit", "patch", "multiedit") -> capsuleLines(level)
            else -> capsuleLines(level)
        }
    }
    else -> 1
}

/** 按「最矮的列」分配卡片：下一张自动补进上一行留下的空位，而不是另起一行。 */
private fun bucketParts(parts: List<Part>, level: String, columns: Int): List<List<Part>> {
    val buckets = List(columns) { mutableListOf<Part>() }
    val heights = IntArray(columns)
    parts.forEach { part ->
        val index = heights.indices.minByOrNull { heights[it] } ?: 0
        buckets[index] += part
        heights[index] += partLines(part, level)
    }
    return buckets
}

private fun detailLevelLabel(level: String): String = when (level) {
    "compact" -> "小"
    "full" -> "中"
    else -> "大"
}

private fun nextDetailLevel(level: String): String = when (level) {
    "compact" -> "full"
    "full" -> "expanded"
    else -> "compact"
}

@Composable
private fun ComposerAction(
    icon: ImageVector,
    label: String,
    size: Int,
    tint: Color,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size.dp))
    }
}

/** 思考详情打开时记住来源：live 表示底部流式区，内容要继续跟着 model.liveReasoning 长。 */
private data class ReasoningView(val text: String, val live: Boolean, val rate: Double? = null)

/** 点开的状态类卡片：markdown 表示详情要按 Markdown 渲染（如上下文压缩摘要）。 */
private data class CardView(val title: String, val body: String, val markdown: Boolean = false)

/**
 * 精简模式卡片里的数字：最多 5 位直接显示；6–8 位压成 k；9 位及以上压成 m。
 */
private fun compactCount(n: Int): String = when {
    n < 100_000 -> n.toString()
    n < 100_000_000 -> "${(n + 500) / 1000}k"
    else -> "${(n + 500_000) / 1_000_000}m"
}

/** 长按胶囊分享的文本：标题 + 状态 + 原始输入/输出/错误（不是卡片里的截断预览）。 */
private fun cardShareText(
    title: String,
    status: String? = null,
    input: String? = null,
    output: String? = null,
    diff: String? = null,
    error: String? = null,
): String = buildString {
    append("# ").append(title).append('\n')
    if (!status.isNullOrBlank()) append("\n状态：").append(status).append('\n')
    if (!input.isNullOrBlank()) append("\n## 输入\n\n```\n").append(input.trim()).append("\n```\n")
    if (!diff.isNullOrBlank()) append("\n## 修改\n\n```diff\n").append(diff.trim()).append("\n```\n")
    if (!output.isNullOrBlank()) append("\n## 输出\n\n```\n").append(output.trim()).append("\n```\n")
    if (!error.isNullOrBlank()) append("\n## 错误\n\n").append(error.trim()).append('\n')
}.trimEnd() + "\n"

/**
 * 胶囊卡片：纯内容 + 悬浮在右上角的图标，不占横/纵空间；命中率用左侧贴边色条。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactPartChip(
    icon: ImageVector,
    preview: String,
    tint: Color,
    rate: Double? = null,
    highlight: Boolean = false,
    previewLines: Int = 2,
    head: String = "",
    headLines: Int = 0,
    image: String? = null,
    diff: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** 长按分享的正文（完整输入/输出，不是卡片里的预览）；图片卡直接分享图片。 */
    shareText: String? = null,
    shareName: String = "card",
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val lineStep = 16.dp
    // 头部行数由档位决定：即使内容还没到，也按约定行数留出位置并画横线，
    // 这样 shell/edit 卡片出现后不会再因为「命令/文件名到了」抖一下。
    val split = headLines > 0
    // 横线不占高度：大中小同档位的卡片高度必须完全一致
    val dividerHeight = if (split) 1.dp else 0.dp
    // 高度按「约定的行数」算，不按实际内容：还没有内容时也保持标准高度，不会比别人矮
    val cardHeight = 6.dp + lineStep * (previewLines + headLines.coerceAtLeast(0))
    val accent = if (highlight) MaterialTheme.colorScheme.primary else tint
    val rateTint = rate?.let { rateColor(it, MaterialTheme.colorScheme.background.luminanceIsDark()) }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    // 图片只解码一次：显示和长按分享共用
    val imageBitmap = remember(image) { image?.let { decodeDataUri(it) } }
    // 长按分享：图片分享图片，其它分享格式化后的输入/输出（大中小三档都走这一个）
    val doShare: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val bmp = imageBitmap
        if (bmp != null) {
            shareImage(context, bmp, shareName)
        } else {
            shareText(
                context,
                shareText ?: listOf(head, preview).filter { it.isNotBlank() }.joinToString("\n\n"),
                shareName,
            )
        }
    }
    // 外层锁死高度并裁剪：内容再多也只能在卡片内部，绝不画到下一张卡上
    Box(modifier.height(cardHeight).clipToBounds()) {
        Surface(
            color = AndrocColor.Medium,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                1.dp,
                if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .clip(RoundedCornerShape(10.dp))
                // 单击打开卡片，长按分享（图片分享图片，其它分享格式化后的输入/输出）
                .combinedClickable(onClick = onClick, onLongClick = { doShare() }),
        ) {
            Row(Modifier.fillMaxSize()) {
                // 纯内容：每行按源文本裁切，不自动换行；只有第一行给左侧图标留位
                // 头部实际只有一行时，把空出来的行让给预览（中 1+4、大 1+6…）
                val headList = if (split) head.split('\n').filter { it.isNotBlank() }.take(headLines) else emptyList()
                val effectivePreview = if (split && head.isBlank()) {
                    // 头部还没内容：留白按约定行数算，预览只拿自己的行数
                    previewLines
                } else {
                    previewLines + ((if (split) headLines else 0) - headList.size).coerceAtLeast(0)
                }
                // 胶囊里去掉所有空行，并按显示行的最小缩进整体左移；详情卡仍是原始内容
                val previewList = dedentLines(
                    preview.split('\n').filter { it.isNotBlank() }.take(effectivePreview),
                    diff = diff,
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 4.dp, top = 3.dp, bottom = 3.dp)
                        .clipToBounds(),
                ) {
                    if (headList.isEmpty() && split) {
                        // 还没拿到命令/文件名：先把头部占位留出来，横线位置不动
                        Spacer(Modifier.height(lineStep * headLines))
                    }
                    headList.forEachIndexed { index, line ->
                        ClipPreviewLine(
                            text = line,
                            lineStep = lineStep,
                            startPad = if (index == 0) 18.dp else 4.dp,
                            alpha = 0.95f,
                        )
                    }
                    if (split) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(dividerHeight)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                    if (image != null) {
                        val bitmap = imageBitmap
                        var zoom by remember(image) { mutableStateOf(false) }
                        if (bitmap != null) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(end = 4.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    // 单击看大图，长按同样分享（图片不再吃掉长按手势）
                                    .combinedClickable(
                                        onClick = { zoom = true },
                                        onLongClick = { doShare() },
                                    ),
                            ) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "图片",
                                    // 按高度或宽度等比缩放，完整显示，不裁切也不拉伸
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (zoom) ZoomableImageDialog(bitmap, "图片") { zoom = false }
                        } else {
                            previewList.forEachIndexed { index, line ->
                                ClipPreviewLine(
                                    text = line,
                                    lineStep = lineStep,
                                    startPad = if (!split && index == 0) 18.dp else 4.dp,
                                    alpha = 0.7f,
                                )
                            }
                        }
                    } else {
                        previewList.forEachIndexed { index, line ->
                            ClipPreviewLine(
                                text = line,
                                lineStep = lineStep,
                                startPad = if (!split && index == 0) 18.dp else 4.dp,
                                alpha = 0.9f,
                                diff = diff,
                            )
                        }
                    }
                }
                // 命中率：右侧一条贴边框的色条，上下顶满
                if (rateTint != null) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(rateTint))
                }
            }
        }
        // 图标放在第一行左侧（不单独占一行）
        Box(Modifier.align(Alignment.TopStart).padding(top = 2.dp, start = 2.dp).size(16.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.fillMaxSize(), tint = accent)
        }
        // 运行中的 shell：右下角一块角标（不是胶囊）。
        // 就是一个长方形，只有**对角**两个角是同样的圆角：左上 10dp、右下 10dp（跟卡片一致），
        // 另外两角是直角 —— 上边一条横线，右边贴着卡片边。
        if (actionLabel != null && onAction != null) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clickableNoRipple(onAction),
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 1.dp, bottom = 2.dp),
                )
            }
        }
    }
}

/** 单行预览：不换行，能显示多少显示多少；右侧可留出图标位置。 */
@Composable
private fun ClipPreviewLine(
    text: String,
    lineStep: androidx.compose.ui.unit.Dp,
    startPad: androidx.compose.ui.unit.Dp,
    alpha: Float,
    diff: Boolean = false,
) {
    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
    val color = when {
        diff && text.startsWith("+") -> if (dark) androidx.compose.ui.graphics.Color(0xFF4ADE80) else androidx.compose.ui.graphics.Color(0xFF17864A)
        diff && text.startsWith("-") -> if (dark) androidx.compose.ui.graphics.Color(0xFFF87171) else androidx.compose.ui.graphics.Color(0xFFC0323D)
        diff && text.startsWith("@@") -> if (dark) androidx.compose.ui.graphics.Color(0xFF7DD3FC) else androidx.compose.ui.graphics.Color(0xFF1D7FA6)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
    }
    Box(Modifier.fillMaxWidth().height(lineStep).padding(start = startPad).clipToBounds()) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(
                // 关掉字体上下留白，避免每行实际高度超过行距、把文字挤到下一张卡上
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

/**
 * 取这些行里最小的缩进，整体左移这么多；缩进不再占卡片左侧。
 * diff 行（+/-/空格开头）先跳过标记，只按标记后面的内容算缩进，这样 diff 也能去缩进。
 */
private fun dedentLines(lines: List<String>, diff: Boolean = false): List<String> {
    if (lines.isEmpty()) return lines
    fun marker(s: String) = if (diff && s.isNotEmpty() && (s[0] == '+' || s[0] == '-' || s[0] == ' ')) 1 else 0
    val minIndent = lines.minOfOrNull { line ->
        val p = marker(line)
        line.substring(p).takeWhile { it == ' ' || it == '\t' }.length
    } ?: 0
    if (minIndent <= 0) return lines
    return lines.map { line ->
        val p = marker(line)
        val body = line.substring(p)
        line.substring(0, p) + body.drop(minIndent.coerceAtMost(body.length))
    }
}

/** 路径太长时只保留尾部：优先「…/上一级/文件名」，放不下就「…/文件名」。 */
private fun tailPath(path: String, max: Int = 22): String {
    val p = path.trim()
    if (p.isEmpty()) return p
    if (p.length <= max) return p
    val parts = p.trimEnd('/').split('/').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return p
    val name = parts.last()
    var tail = name
    if (parts.size >= 2) {
        val withParent = parts[parts.size - 2] + "/" + name
        if (withParent.length + 2 <= max) tail = withParent
    }
    return "…/" + tail
}

/** 精简模式的一行预览：取第一段非空文本，压掉换行和多余空格。 */
private fun compactPreview(text: String, limit: Int = 120): String =
    text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(limit).orEmpty()

/** 从 diff 的 hunk 头取新文件的行号范围：`@@ -a,b +12,4 @@` → `L12–15`。 */
private fun diffLineRange(patch: String): String {
    val m = Regex("""(?m)^@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@""").find(patch) ?: return ""
    val start = m.groupValues[1].toIntOrNull() ?: return ""
    val len = m.groupValues[2].toIntOrNull() ?: 1
    return if (len <= 1) "L$start" else "L$start–${start + len - 1}"
}

/** 卡片条目：part + 它所属那一步的命中率（跨消息合并时每条消息不同）。 */
private data class PartEntry(val part: Part, val rate: Double?)

/** 一个网格段：text 非空表示正文段，否则是一串要放进贪吃蛇网格的卡片。 */
private data class EntryGroup(
    val text: String?,
    val entries: List<PartEntry>,
    /** 整宽卡片（子代理任务）：不和其它胶囊挤在一行。 */
    val fullWidth: Boolean = false,
)

private fun entryGroups(entries: List<PartEntry>): List<EntryGroup> {
    val out = mutableListOf<EntryGroup>()
    var run = mutableListOf<PartEntry>()
    fun flush() {
        if (run.isNotEmpty()) {
            out += EntryGroup(null, run)
            run = mutableListOf()
        }
    }
    for (entry in entries) {
        val part = entry.part
        if (part is Part.Text) {
            flush()
            out += EntryGroup(part.text, emptyList())
        } else if (part is Part.Tool && isSubagentTool(part.name)) {
            // 子代理任务卡整宽，并且把卡片行流断开（跟压缩/报错同级）
            flush()
            out += EntryGroup(null, listOf(entry), fullWidth = true)
        } else {
            run += entry
        }
    }
    flush()
    return out
}

/** 按「最矮的列」分配卡片：下一张自动补进上一行留下的空位。 */
private fun bucketEntries(entries: List<PartEntry>, level: String, columns: Int): List<List<PartEntry>> {
    val buckets = List(columns) { mutableListOf<PartEntry>() }
    val heights = IntArray(columns)
    entries.forEach { entry ->
        // 严格贪吃蛇：所有卡片（含思考）都补到当前最矮的列，横屏利用率最高
        val index = heights.indices.minByOrNull { heights[it] } ?: 0
        buckets[index] += entry
        heights[index] += partLines(entry.part, level)
    }
    return buckets
}

/** 连续的多条普通 assistant 消息合并成一个网格渲染，卡片不再按消息分界。 */
private data class MsgRun(val messages: List<Msg>)

private fun buildRuns(messages: List<Msg>): List<MsgRun> {
    fun hasText(msg: Msg) = msg.parts.any { it is Part.Text } || (msg.parts.isEmpty() && msg.text.isNotBlank())

    val out = mutableListOf<MsgRun>()
    var run = mutableListOf<Msg>()
    fun flush() {
        if (run.isNotEmpty()) {
            out += MsgRun(run)
            run = mutableListOf()
        }
    }
    for (msg in messages) {
        // 连续的 assistant 消息都合并；正文在 PartsMasonry 里单独占一行断开，
        // 正文后面的卡片继续和下一批卡片共用同一个行流，不会被拆成两段
        val plain = msg.isAssistant && msg.error == null
        if (plain) {
            run += msg
        } else {
            flush()
            out += MsgRun(listOf(msg))
        }
    }
    flush()
    return out
}

@Composable
private fun ConversationCard(
    title: String,
    body: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isError: Boolean = false,
    markdown: Boolean = false,
    status: String? = null,
    previewLines: Int = 4,
    /** 重要卡片（如上下文压缩）：图标和字号放大一号，但仍然不是胶囊。 */
    emphasis: Boolean = false,
    onClose: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    if (body.isBlank()) return
    val context = LocalContext.current
    val statusText = status ?: if (isError) "失败" else "完成"
    val statusColor = when {
        isError -> MaterialTheme.colorScheme.error
        statusText.contains("重试") -> Sky
        else -> Accent
    }
    if (detail == "compact") {
        // 错误与重要提示在精简模式下也必须能直接读到内容，不能只剩一行「错误 12」
        if (isError || emphasis) {
            val tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            var expanded by rememberSaveable(body) { mutableStateOf(false) }
            Surface(
                color = tint.copy(alpha = if (isError) 0.12f else 0.08f),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp)
                    .clickableNoRipple {
                        if (onOpen != null) onOpen() else expanded = !expanded
                    },
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp),
                        tint = tint,
                    )
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isError) tint else MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (expanded) Int.MAX_VALUE else if (isError) 3 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            return
        }
        // 普通状态行：一行，点击打开卡片；复制/展开都在详情卡里，行尾不再放按钮
        Row(
            Modifier
                .fillMaxWidth()
                .clickableNoRipple { onOpen?.invoke() }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                compactCount(body.length),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
        return
    }
    var expanded by rememberSaveable(body) { mutableStateOf(false) }
    val showFull = detail == "expanded" || expanded
    Surface(
        color = if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
        else AndrocColor.Medium,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clickableNoRipple {
                if (onOpen != null) onOpen() else expanded = true
            },
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(if (emphasis) 18.dp else 14.dp),
                    tint = if (isError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(if (emphasis) 8.dp else 6.dp))
                Text(
                    title,
                    style = if (emphasis) MaterialTheme.typography.titleSmall
                    else MaterialTheme.typography.labelMedium,
                    fontWeight = if (emphasis) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${body.length} 字",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (!showFull && onOpen != null) {
                    ActionChip("展开") { onOpen.invoke() }
                    Spacer(Modifier.width(4.dp))
                }
                ActionChip("复制") { copyToClipboard(context, body) }
                if (onClose != null) {
                    Text(
                        "关闭",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickableNoRipple(onClose)
                            .padding(start = 8.dp),
                    )
                }
            }
            LeftAccent(
                accent = if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                else if (emphasis) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                if (showFull) {
                    if (markdown) {
                        // 正文按 Markdown 渲染，用正常字号（不压到 10.5sp）
                        Column(Modifier.padding(top = 2.dp)) {
                            AssistantText(body, null)
                        }
                    } else Text(
                        body,
                        style = if (emphasis) MaterialTheme.typography.bodyMedium
                        else MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        body,
                        style = if (emphasis) MaterialTheme.typography.bodyMedium
                        else MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.error
                        // 重要卡片用正文色，不用浅灰
                        else if (emphasis) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = previewLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageItem(
    msg: Msg,
    detail: String,
    baseDir: String = "",
    onBackground: () -> Unit = {},
    onOpenReasoning: (String) -> Unit = {},
    onLongPressUser: (Msg) -> Unit = {},
    onOpenTool: (Part.Tool) -> Unit = {},
    onOpenPath: ((String) -> Unit)? = null,
    onOpenCard: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onOpenSubagent: ((Part.Tool) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    if (msg.isError) {
        ConversationCard(
            title = "错误",
            body = friendlyError(msg.error ?: msg.text.ifBlank { "请求失败" }),
            detail = detail,
            icon = Icons.Rounded.ErrorOutline,
            isError = true,
            onOpen = { onOpenCard("错误", msg.error ?: msg.text, true) },
        )
        return
    }
    if (msg.isCompaction) {
        if (msg.error != null) {
            ConversationCard(
                title = "上下文压缩失败",
                body = msg.error,
                detail = detail,
                icon = Icons.Rounded.Compress,
                isError = true,
                emphasis = true,
                onOpen = { onOpenCard("上下文压缩失败", msg.error ?: "", true) },
            )
        } else {
            ConversationCard(
                title = "上下文压缩",
                body = msg.text,
                detail = detail,
                icon = Icons.Rounded.Compress,
                markdown = true,
                emphasis = true,
                previewLines = 5,
                onOpen = { onOpenCard("上下文压缩", msg.text, true) },
            )
        }
        return
    }
    if (msg.isUser) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                color = AndrocColor.MediumStrong,
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                modifier = Modifier
                    .widthIn(max = 330.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressUser(msg)
                        },
                    ),
            ) {
                Column(Modifier.padding(horizontal = if (detail == "compact") 10.dp else 13.dp, vertical = if (detail == "compact") 6.dp else 9.dp)) {
                    if (msg.images.isNotEmpty()) {
                        val thumb = if (detail == "compact") 64.dp else 104.dp
                        DataUriImageStrip(msg.images, thumb, "消息图片")
                        Spacer(Modifier.height(if (detail == "compact") 3.dp else 4.dp))
                    }
                    Text(
                        msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AndrocColor.OnMedium,
                    )
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxWidth()) {
        // 重试/网络状态不画卡片：它是瞬时的，卡片会在列表底部反复出现消失、把内容顶来顶去。
        // 状态改由输入框上方的实时状态行显示（见 StreamStatusRow）。
        val errText = msg.error
        // 出错的 assistant 消息通常还带着 reasoning/工具部分，不能要求「内容为空」才显示错误卡，
        // 否则错误就整条消失（只有那一小段思考卡）。
        if (errText != null) {
            ConversationCard(
                title = "错误",
                body = friendlyError(errText),
                detail = detail,
                icon = Icons.Rounded.ErrorOutline,
                isError = true,
                onOpen = { onOpenCard("错误", errText, true) },
            )
        }
        val entries = buildList {
            msg.parts.forEach {
                // 空 reasoning（text 为空串）不渲染：否则界面上会多出一个空白「思考」胶囊，
                // 而且它总跟在正在运行的 Shell 后面，看起来像卡住。（2026-12-06 用户报告）
                if (it is Part.Reasoning && it.text.isBlank()) return@forEach
                add(PartEntry(it, msg.tokens?.hitRate))
            }
            if (msg.parts.isEmpty() && msg.text.isNotBlank()) add(PartEntry(Part.Text(msg.text), msg.tokens?.hitRate))
        }
        PartsMasonry(
            entries = entries,
            detail = detail,
            onOpenReasoning = onOpenReasoning,
            onOpenTool = onOpenTool,
            baseDir = baseDir,
            onBackground = onBackground,
            onOpenPath = onOpenPath,
            onOpenSubagent = onOpenSubagent,
        )
    }
}

/** 共享的贪吃蛇网格：把一串卡片（可跨多条 assistant 消息）按最矮列排布，正文单独成段。 */
@Composable
private fun PartsMasonry(
    entries: List<PartEntry>,
    detail: String,
    onOpenReasoning: (String) -> Unit,
    onOpenTool: (Part.Tool) -> Unit,
    baseDir: String = "",
    onBackground: () -> Unit = {},
    onOpenPath: ((String) -> Unit)? = null,
    onOpenSubagent: ((Part.Tool) -> Unit)? = null,
) {
    // 多个分组（正文/网格段）必须有 Column 容器，否则会全部叠在同一个位置
    Column(Modifier.fillMaxWidth()) {
    entryGroups(entries).forEach { group ->
        val text = group.text
        if (group.fullWidth) {
            group.entries.forEach { entry ->
                val part = entry.part
                if (part is Part.Tool) {
                    SubagentCard(
                        part = part,
                        rate = entry.rate,
                        onOpen = if (onOpenSubagent != null) {
                            { onOpenSubagent(part) }
                        } else {
                            { onOpenTool(part) }
                        },
                    )
                }
            }
        } else if (text != null) {
            // 正文永远单独占一行：前后留出间距，卡片的行流在这里强制断开
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                AssistantText(text, onOpenPath)
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 3.dp
                val columns = capsuleColumns(detail, maxWidth)
                // 严格贪吃蛇：按卡片顺序一行填满 columns 个，再开始下一行
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    group.entries.chunked(columns).forEach { rowEntries ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalAlignment = Alignment.Top,
                        ) {
                            rowEntries.forEach { entry ->
                                Box(Modifier.weight(1f)) {
                                    when (val part = entry.part) {
                                        is Part.Reasoning -> ReasoningBlock(
                                            part.text,
                                            detail,
                                            onOpenReasoning = onOpenReasoning,
                                            rate = entry.rate,
                                        )
                                        is Part.Tool -> ToolBlock(
                                            part,
                                            detail,
                                            onOpenTool,
                                            entry.rate,
                                            baseDir,
                                            onBackground,
                                            onOpenPath,
                                        )
                                        else -> {}
                                    }
                                }
                            }
                            // 最后一行不足列数时补空位，保证每张卡宽度一致
                            repeat(columns - rowEntries.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/** 连续 assistant 消息合并后的渲染：所有 parts 共享一个贪吃蛇网格，卡片之间没有消息分界。 */
@Composable
private fun AssistantRunItem(
    messages: List<Msg>,
    detail: String,
    baseDir: String,
    onBackground: () -> Unit,
    onOpenReasoning: (String) -> Unit,
    onOpenTool: (Part.Tool) -> Unit,
    onOpenPath: ((String) -> Unit)? = null,
    onOpenSubagent: ((Part.Tool) -> Unit)? = null,
) {
    // run 里都是不带正文的连续 assistant 消息：按时间正序（旧→新）放进同一个贪吃蛇网格，
    // 后面的卡自动补进前面的空位。
    val entries = buildList {
        messages.reversed().forEach { msg ->
            msg.parts.forEach { add(PartEntry(it, msg.tokens?.hitRate)) }
        }
    }
    PartsMasonry(
        entries = entries,
        detail = detail,
        onOpenReasoning = onOpenReasoning,
        onOpenTool = onOpenTool,
        baseDir = baseDir,
        onBackground = onBackground,
        onOpenPath = onOpenPath,
        onOpenSubagent = onOpenSubagent,
    )
}

@Composable
private fun AssistantText(text: String, onOpenPath: ((String) -> Unit)? = null) {
    if (text.isBlank()) return
    MarkdownText(
        text,
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        onOpenPath = onOpenPath,
    )
}

/** 工具卡片正文最多预览的行数：超过就显示「… 展开」，所有工具共用这一个阈值。 */
private const val TOOL_PREVIEW_LINES = 20

@Composable
private fun LeftAccent(
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent, RoundedCornerShape(2.dp)),
        )
        Box(Modifier.weight(1f).padding(start = 6.dp)) { content() }
    }
}

/**
 * 多行文本的「省略 + 展开」：到固定行数后加省略号，末尾给一个可点的高亮「展开」，
 * 完整内容交给工具详情/思考详情弹窗去看，不在正文里塞滚动条。
 */
@Composable
private fun ClampedText(
    text: String,
    maxLines: Int,
    onExpand: () -> Unit,
    maskColor: Color,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize: androidx.compose.ui.unit.TextUnit = 10.5.sp,
) {
    // 注意：不要用 text 作为 remember 的 key。流式文本每来一段都会把状态重置成 false，
    // 按钮就会「出现→消失→出现」地闪；只从 false 变 true，绝不回退。
    var overflowed by remember { mutableStateOf(false) }
    Box(modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSize,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = {
                if (it.hasVisualOverflow) overflowed = true
            },
        )
        if (overflowed) {
            // 嵌在右下角的小按钮：按钮自己的右下圆角就是卡片圆角，左上做成切角
            Surface(
                color = maskColor,
                shape = RoundedCornerShape(topStart = 12.dp, bottomEnd = 6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clickableNoRipple(onExpand),
            ) {
                Text(
                    "展开",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReasoningBlock(
    text: String,
    detail: String,
    live: Boolean = false,
    onOpenReasoning: (String) -> Unit = {},
    rate: Double? = null,
) {
    val context = LocalContext.current
    if (text.isBlank() && !live) return
    if (detail == "compact" || detail == "full" || detail == "expanded") {
        // 流式开始时（live）文字还没到也先占一张空白卡；已经落盘的空 part 不画卡
        CompactPartChip(
            Icons.Outlined.Psychology,
            text.trim().take(1200),
            MaterialTheme.colorScheme.onSurfaceVariant,
            rate = rate,
            previewLines = capsuleLines(detail),
            shareText = cardShareText("思考", output = text),
            shareName = "reasoning",
        ) { onOpenReasoning(text) }
    } else {
    Surface(
        color = AndrocColor.Medium,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clickableNoRipple { onOpenReasoning(text) },
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Psychology,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "思考",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${text.length} 字",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (detail != "expanded") {
                    ActionChip("展开") { onOpenReasoning(text) }
                    Spacer(Modifier.width(4.dp))
                }
                ActionChip("复制") { copyToClipboard(context, text) }
            }
            // 卡片本身就是唯一容器：不再套一层深色背景 + padding
            LeftAccent(
                accent = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                if (detail == "expanded") {
                    MarkdownText(
                        text,
                        Modifier.fillMaxWidth(),
                        compact = true,
                    )
                } else {
                    Text(
                        text,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun ReasoningDetailCard(
    text: String,
    live: Boolean,
    onClose: () -> Unit,
    title: String = "思考",
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Psychology,
    detail: String = "expanded",
    rate: Double? = null,
    /** 正文可能是 Markdown（上下文压缩摘要等）：无论当前显示档位都按 Markdown 渲染。 */
    markdown: Boolean = false,
) {
    val context = LocalContext.current
    val (contentMin, contentMax) = rememberDialogContentHeight()
    val scroll = rememberScrollState()
    // 流式思考：内容还在长，跟着滚到底部（用户往上翻过就不要再抢）
    LaunchedEffect(text.length, live) {
        if (live && scroll.maxValue - scroll.value < 120) scroll.scrollTo(scroll.maxValue)
    }
    Surface(
        color = AndrocColor.Medium,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp)
            .fillMaxWidth()
            .widthIn(max = 520.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DialogBackButton(onClick = onClose)
                Spacer(Modifier.width(6.dp))
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    title,
                    style = if (markdown) MaterialTheme.typography.titleSmall
                    else MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${text.length} 字",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (rate != null) {
                    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
                    Box(Modifier.size(7.dp).background(rateColor(rate, dark), CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        String.format(java.util.Locale.US, "%.1f%%", rate),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = rateColor(rate, dark),
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                ActionChip("复制") { copyToClipboard(context, text) }
            }
            Column(
                Modifier
                    .padding(top = 10.dp)
                    .heightIn(min = contentMin, max = contentMax)
                    .verticalScroll(scroll)
                    .padding(vertical = 5.dp),
            ) {
                if (detail == "expanded" || markdown) {
                    // 卡片的正文（压缩摘要等）按 Markdown 正常字号渲染
                    MarkdownText(text, Modifier.fillMaxWidth(), compact = !markdown)
                } else {
                    Text(
                        text,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShellBlock(
    text: String,
    command: Boolean,
    maxLines: Int,
    onLines: ((Int) -> Unit)? = null,
) {
    val accent = if (command) Sky else MaterialTheme.colorScheme.outline
    val bg = if (command) Sky.copy(alpha = 0.10f) else AndrocColor.Medium
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .background(bg, RoundedCornerShape(6.dp)),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent),
        )
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { onLines?.invoke(it.lineCount) },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
/** 点开子代理卡：能定位到子会话就进只读页，否则退回工具详情。 */
private fun openSubagent(
    tool: Part.Tool,
    model: AppModel,
    session: com.a2heng.androc.ui.data.SessionInfo,
    context: android.content.Context,
    fallback: () -> Unit,
) {
    val kid = model.subagentSession(tool, session.id)
    if (kid != null) {
        SubagentActivity.start(context, kid.id, kid.shortTitle)
    } else {
        fallback()
    }
}

/**
 * 子代理任务卡：整宽（和压缩/报错同级），点开进入只读的子会话页。
 * 子会话不会出现在会话列表里（由 AppModel 过滤 parentID 非空的会话）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubagentCard(
    part: Part.Tool,
    rate: Double?,
    onOpen: () -> Unit,
) {
    val running = part.status == "running"
    val failed = part.status == "error" || part.status == "failed"
    val statusColor = when {
        failed -> MaterialTheme.colorScheme.error
        running -> Sky
        else -> Accent
    }
    val statusText = when {
        failed -> "失败"
        running -> "运行中"
        part.status.isBlank() || part.status == "unknown" -> ""
        else -> "完成"
    }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
    val rateTint = rate?.let { rateColor(it, dark) }
    val title = firstLineText(part.input).ifBlank { "子代理任务" }
    // 结果是子代理的最终回复：只取前几行当预览
    val preview = part.output.trim().lineSequence()
        .filter { it.isNotBlank() }
        .take(3)
        .joinToString("\n")
    Surface(
        color = AndrocColor.Medium,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (running) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            // 子代理卡要和「一整行工具卡」一样宽：不吃左右内边距，只在上下留一点缝隙
            .padding(vertical = 2.dp)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    shareText(
                        context,
                        cardShareText(
                            "子代理",
                            part.status,
                            input = part.input,
                            output = part.output,
                        ),
                        "subagent",
                    )
                },
            ),
    ) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        toolIcon(part.name),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (failed) MaterialTheme.colorScheme.error
                        else if (running) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (statusText.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (preview.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 命中率：右侧贴边色条（和胶囊一致）
            if (rateTint != null) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(rateTint))
            }
        }
    }
}

@Composable
private fun ToolBlock(
    part: Part.Tool,
    detail: String,
    onOpen: (Part.Tool) -> Unit,
    rate: Double? = null,
    baseDir: String = "",
    onBackground: () -> Unit = {},
    onOpenFile: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val hasDiff = part.diff.isNotBlank()
    val cleanPatch = if (hasDiff) cleanDiff(part.diff) else ""
    val hasOutput = part.output.isNotBlank()
    val hasImages = part.images.isNotEmpty()
    val hasError = part.error.isNotBlank()
    val statusColor = when (part.status) {
        "completed", "success" -> Accent
        "error", "failed" -> MaterialTheme.colorScheme.error
        "running" -> Sky
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // 图标颜色：普通工具/思考统一用中性灰，运行中的 shell 主题色，错误红
    val iconTint = when {
        part.status == "error" || part.status == "failed" -> MaterialTheme.colorScheme.error
        part.name.lowercase() in setOf("shell", "bash", "sh") && part.status == "running" ->
            MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val runningShell = part.name.lowercase() in setOf("shell", "bash", "sh") && part.status == "running"
    var backgrounded by remember(part.toolID) { mutableStateOf(false) }
    // 适中模式 Shell 正文共用 4 行：命令最多 2 行，输出拿走剩下的（1 行命令 → 3 行输出）
    var shellCmdLines by remember(part.toolID) { mutableStateOf(2) }

    val isShellTool = part.name.lowercase() in setOf("shell", "bash", "sh")
    val isEditTool = part.name in setOf("edit", "patch", "multiedit")
    val isWriteTool = part.name == "write"
    val isReadTool = part.name.lowercase() == "read"
    val inputPath = if (isReadTool || isEditTool || isWriteTool) firstLineText(part.input) else ""
    val relPath = shortToolPath(inputPath, baseDir)
    val readRange = if (isReadTool) {
        Regex("""lines? (\d+)[-–](\d+)""").find(part.output)?.let { "L${it.groupValues[1]}–${it.groupValues[2]}" }
    } else {
        null
    }
    val writeLineCount = if (isWriteTool) part.payload.lineSequence().count() else 0
    val addLines = if (isEditTool) cleanPatch.lineSequence().count { it.startsWith("+") } else 0
    val delLines = if (isEditTool) cleanPatch.lineSequence().count { it.startsWith("-") } else 0
    val readBody = if (isReadTool) part.output.substringAfter('\n', part.output) else ""

    if (detail == "compact" || detail == "full" || detail == "expanded") {
        // 第一行：名称 + 关键参数；小 1 行预览，中/大 3 行预览（合计四行）
        val preview = (when {
            isShellTool -> part.output.trim()
            isEditTool -> cleanPatch.lineSequence()
                .filter { it.startsWith("+") || it.startsWith("-") }
                .joinToString("\n")
            isWriteTool -> part.payload.trim()
            isReadTool -> readBody.trim()
            else -> part.output.trim()
        }).take(1200)
        // 读到图片：卡片里直接显示缩略图，点图看大图；中/大在顶部加图片路径
        if (part.images.isNotEmpty()) {
            val total = capsuleLines(detail)
            val withHead = detail != "compact"
            CompactPartChip(
                Icons.Outlined.Image,
                preview,
                iconTint,
                rate = rate,
                previewLines = (total - if (withHead) 1 else 0).coerceAtLeast(1),
                head = if (withHead) tailPath(inputPath.ifBlank { firstLineText(part.input) }) else "",
                headLines = if (withHead) 1 else 0,
                image = part.images.first(),
                shareText = cardShareText(toolDisplayName(part.name), part.status, input = part.input, output = part.output),
                shareName = "image",
            ) { onOpen(part) }
        } else if (isShellTool) {
        // 跑着的 shell：明显的主题色高亮；已完成/其它工具恢复常态色
            // 小 1+1，中 2+3，大 2+5（命令行 + 输出行）
            val (headLines, outLines) = when (detail) {
                "compact" -> 1 to 1
                "full" -> 2 to 3
                else -> 2 to 5
            }
            // 第一行就是命令行本身；**内容没到就什么都不显示**，不要拿工具名兜底
            // （之前会先闪一下 "shell" 再被真实命令顶掉）
            val shellHead = part.input.trim().take(600)
            CompactPartChip(
                toolIcon(part.name),
                part.output.trim().take(1200),
                iconTint,
                rate = rate,
                highlight = part.status == "running",
                previewLines = outLines,
                head = shellHead,
                headLines = headLines,
                actionLabel = if (part.status == "running") "后台运行" else null,
                onAction = if (part.status == "running") onBackground else null,
                shareText = cardShareText(part.name, part.status, input = part.input, output = part.output),
                shareName = "shell",
            ) { onOpen(part) }
        } else if (isEditTool) {
            // edit：卡片只留文件名，行号留给点进去的详情卡；剩下的行全给 diff
            val total = capsuleLines(detail)
            CompactPartChip(
                toolIcon(part.name),
                preview,
                iconTint,
                rate = rate,
                previewLines = (total - 1).coerceAtLeast(1),
                head = tailPath(inputPath),
                headLines = 1,
                diff = true,
                shareText = cardShareText(
                    part.name,
                    part.status,
                    input = inputPath,
                    diff = cleanPatch.ifBlank { part.diff },
                ),
                shareName = "edit",
            ) { onOpen(part) }
        } else if (isWriteTool) {
            // write：上面一行是尾部文件名（…/上一级/文件），下面接内容
            val total = capsuleLines(detail)
            CompactPartChip(
                toolIcon(part.name),
                preview,
                iconTint,
                rate = rate,
                previewLines = (total - 1).coerceAtLeast(1),
                head = tailPath(inputPath),
                headLines = 1,
                shareText = cardShareText(
                    "write",
                    part.status,
                    input = inputPath,
                    output = part.payload.ifBlank { part.output },
                ),
                shareName = "write",
            ) { onOpen(part) }
        } else {
            CompactPartChip(
                toolIcon(part.name),
                preview,
                iconTint,
                rate = rate,
                previewLines = capsuleLines(detail),
                shareText = cardShareText(part.name, part.status, input = part.input, output = part.output),
                shareName = part.name.ifBlank { "tool" },
            ) { onOpen(part) }
        }
        return
    }

    val isExpanded = detail == "expanded"
    val displayName = toolDisplayName(part.name)
    val subtitle = when {
        isReadTool -> listOfNotNull(relPath.ifBlank { null }, readRange).joinToString(" · ")
        isWriteTool -> listOfNotNull(relPath.ifBlank { null }, "${writeLineCount} 行").joinToString(" · ")
        isEditTool -> listOfNotNull(
            relPath.ifBlank { null },
            if (addLines + delLines > 0) "+$addLines −$delLines" else null,
        ).joinToString(" · ")
        else -> ""
    }
    Surface(
        color = AndrocColor.Medium,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clickableNoRipple { onOpen(part) },
    ) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            val summary = part.input.lineSequence().firstOrNull()?.take(140).orEmpty()
            val extra = when {
                hasImages -> "图片"
                hasDiff -> "diff"
                part.payload.isNotBlank() -> "内容"
                hasOutput -> "输出"
                hasError -> "错误"
                else -> ""
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(toolIcon(part.name), contentDescription = null, modifier = Modifier.size(15.dp), tint = statusColor)
                Spacer(Modifier.width(6.dp))
                Text(part.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(6.dp))
                Text(
                    summary,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (runningShell && !backgrounded) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "后台",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickableNoRipple {
                                backgrounded = true
                                onBackground()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                if (rate != null) {
                    Spacer(Modifier.width(6.dp))
                    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
                    Text(
                        rateLabel(rate),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = rateColor(rate, dark),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(48.dp),
                    )
                } else if (extra.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        extra,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor.copy(alpha = 0.9f),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(48.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                ActionChip("复制") { copyToClipboard(context, toolCopyText(part)) }
            }
            if (subtitle.isNotBlank()) {
                val canOpenFile = (isReadTool || isEditTool || isWriteTool) &&
                    inputPath.isNotBlank() && onOpenFile != null
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = if (canOpenFile) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .then(
                            if (canOpenFile) Modifier.clickableNoRipple { onOpenFile!!(inputPath) }
                            else Modifier,
                        ),
                )
            }

            if (isShellTool) {
                if (part.input.isNotBlank()) {
                    ShellBlock(
                        part.input.take(4000),
                        command = true,
                        maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                        onLines = { if (!isExpanded) shellCmdLines = it.coerceIn(1, 2) },
                    )
                }
                if (hasOutput) {
                    LeftAccent(
                        accent = Sky,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        if (isExpanded) {
                            Text(
                                part.output.takeLast(30000),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                part.output.takeLast(12000),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (part.input.isBlank()) 4 else (4 - shellCmdLines).coerceIn(1, 3),
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            } else {
                if (!isReadTool && !isEditTool && !isWriteTool && part.input.isNotBlank()) {
                    Text(
                        part.input.lineSequence().firstOrNull()?.take(220) ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (isReadTool && readBody.isNotBlank()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .background(
                                AndrocColor.Medium,
                                RoundedCornerShape(6.dp),
                            )
                            .padding(6.dp),
                    ) {
                        if (isExpanded) {
                            Text(
                                readBody.take(30000),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                readBody.take(20000),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (hasImages) {
                    DataUriImageStrip(
                        part.images,
                        104.dp,
                        "工具图片",
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
                if (hasDiff) {
                    if (isExpanded) {
                        DiffView(cleanPatch)
                    } else {
                        // 和其它工具一致：适中模式统一预览 4 行；点击整张卡片看完整 diff。
                        DiffView(cleanPatch, maxLines = 4)
                    }
                }
                if (isWriteTool && part.payload.isNotBlank()) {
                    if (isExpanded) {
                        Text(
                            part.payload.take(30000),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 5.dp)
                                .background(
                                    AndrocColor.Medium,
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(6.dp),
                        )
                    } else {
                        Text(
                            part.payload.take(12000),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 5.dp)
                                .background(
                                    AndrocColor.Medium,
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(8.dp),
                        )
                    }
                }
                if (hasOutput && !isWriteTool && !isReadTool && (!isEditTool || !hasDiff)) {
                    if (isExpanded) {
                        Text(
                            part.output.takeLast(30000),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                        )
                    } else {
                        Text(
                            part.output.takeLast(12000),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                        )
                    }
                }
            }
            if (hasError) {
                Text(
                    part.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolDetailCard(
    part: Part.Tool,
    baseDir: String = "",
    onClose: () -> Unit,
    onOpenFile: ((String) -> Unit)? = null,
    rate: Double? = null,
) {
    val context = LocalContext.current
    val (contentMin, contentMax) = rememberDialogContentHeight()
    val isShellTool = part.name.lowercase() in setOf("shell", "bash", "sh")
    val isWriteTool = part.name == "write"
    val isEditTool = part.name in setOf("edit", "patch", "multiedit")
    val isReadTool = part.name.lowercase() == "read"
    val displayName = toolDisplayName(part.name)
    val inputPath = if (isReadTool || isEditTool || isWriteTool) firstLineText(part.input) else ""
    val relPath = shortToolPath(inputPath, baseDir)
    val readRange = if (isReadTool) {
        Regex("""lines? (\d+)[-–](\d+)""").find(part.output)?.let { "L${it.groupValues[1]}–${it.groupValues[2]}" }
    } else {
        null
    }
    val subtitle = when {
        isReadTool -> listOfNotNull(relPath.ifBlank { null }, readRange).joinToString(" · ")
        isWriteTool -> relPath
        isEditTool -> relPath
        else -> ""
    }
    val readBody = if (isReadTool) part.output.substringAfter('\n', part.output) else ""
    val statusColor = when (part.status) {
        "completed", "success" -> Accent
        "error", "failed" -> MaterialTheme.colorScheme.error
        "running" -> Sky
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
                color = AndrocColor.Medium,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 8.dp)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DialogBackButton(onClick = onClose)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            toolIcon(part.name),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = statusColor,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            part.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            part.input.lineSequence().firstOrNull()?.take(140).orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (rate != null) {
                            Spacer(Modifier.width(6.dp))
                            val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
                            Text(
                                rateLabel(rate),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = rateColor(rate, dark),
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.width(44.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        ActionChip("复制") { copyToClipboard(context, toolCopyText(part)) }
                    }
                    if (subtitle.isNotBlank()) {
                        val canOpenFile = (isReadTool || isEditTool || isWriteTool) &&
                            inputPath.isNotBlank() && onOpenFile != null
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = if (canOpenFile) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .then(
                                    if (canOpenFile) Modifier.clickableNoRipple {
                                        onClose()
                                        onOpenFile!!(inputPath)
                                    } else Modifier,
                                ),
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Column(
                        Modifier
                            .heightIn(min = contentMin, max = contentMax)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 5.dp),
                    ) {
                        if (isReadTool) {
                            if (readBody.isNotBlank()) {
                                Text(
                                    readBody.take(30000),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        } else if (isWriteTool) {
                            if (part.payload.isNotBlank()) {
                                Text(
                                    part.payload.take(20000),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            } else {
                                Text(
                                    "（没有写入内容）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            if (part.input.isNotBlank()) {
                                if (isShellTool) {
                                    ShellBlock(part.input, command = true, maxLines = Int.MAX_VALUE)
                                } else {
                                    Text(
                                        part.input,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (part.diff.isNotBlank()) {
                                DiffView(cleanDiff(part.diff))
                            }
                            if (part.output.isNotBlank() && (isShellTool || !isEditTool)) {
                                Spacer(Modifier.height(6.dp))
                                if (isShellTool) {
                                    ShellBlock(
                                        part.output.takeLast(30000),
                                        command = false,
                                        maxLines = Int.MAX_VALUE,
                                    )
                                } else {
                                    Text(
                                        part.output,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (part.images.isNotEmpty()) {
                            DataUriImageStrip(
                                part.images,
                                128.dp,
                                "工具图片",
                                Modifier.fillMaxWidth().padding(top = 6.dp),
                            )
                        }
                        if (part.error.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                part.error,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
}

@Composable
private fun FilePreviewCard(model: AppModel, path: String, onClose: () -> Unit) {
    val (contentMin, contentMax) = rememberDialogContentHeight()
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 6.dp,
        modifier = Modifier
            .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp)
            .fillMaxWidth()
            .widthIn(max = 720.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DialogBackButton(onClick = onClose)
                Spacer(Modifier.width(4.dp))
                Text(
                    path.substringAfterLast('/'),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                path.substringBeforeLast('/'),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Box(
                Modifier
                    .heightIn(min = contentMin, max = contentMax)
                    .padding(vertical = 4.dp),
            ) {
                FilePreviewContent(model, path, Modifier.fillMaxSize())
            }
        }
    }
}

private fun toolStatusLabel(part: Part.Tool): String = when {
    part.exitCode != null && part.exitCode != 0L -> "exit ${part.exitCode}"
    part.status == "completed" || part.status == "success" -> "完成"
    part.status == "running" -> "运行中"
    part.status == "error" || part.status == "failed" -> "失败"
    else -> part.status.ifBlank { "—" }
}

private fun toolCopyText(part: Part.Tool): String = buildString {
    if (part.input.isNotBlank()) append(part.input)
    if (part.output.isNotBlank()) {
        if (isNotEmpty()) append("\n\n")
        append(part.output)
    }
    if (part.error.isNotBlank()) {
        if (isNotEmpty()) append("\n\n")
        append(part.error)
    }
    if (part.diff.isNotBlank()) {
        if (isNotEmpty()) append("\n\n")
        append(part.diff)
    }
}.trim()

@Composable
private fun InnerTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AndrocColor.MediumStrong else AndrocColor.Medium,
        contentColor = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickableNoRipple(onClick),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun cardIcon(title: String): androidx.compose.ui.graphics.vector.ImageVector = when {
    title.startsWith("上下文压缩") -> Icons.Rounded.Compress
    title == "错误" -> Icons.Rounded.ErrorOutline
    title == "状态" -> Icons.Rounded.Sync
    else -> Icons.Rounded.Info
}

@Composable
private fun ActionChip(text: String, onClick: () -> Unit) {
    Surface(
        color = AndrocColor.MediumStrong,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.clickableNoRipple(onClick),
    ) {
        Text(
            text,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun CopyColumn(onClick: () -> Unit) {
    Box(Modifier.width(42.dp), contentAlignment = Alignment.CenterEnd) {
        CopyLabel(onClick = onClick)
    }
}

@Composable
private fun CopyLabel(text: String = "复制", onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clickableNoRipple(onClick)
            .padding(start = 8.dp),
    )
}

/** 复制用户消息到系统剪贴板。 */
private fun copyToClipboard(context: Context, text: String) {
    if (text.isBlank()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("OpenCode message", text))
    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
}

/** 子代理任务卡：task（旧）/ subagent / agent 三种名字都算。 */
private fun isSubagentTool(name: String): Boolean =
    name.lowercase() in setOf("task", "subagent", "agent")

private fun toolDisplayName(name: String): String = when (name.lowercase()) {
    "read" -> "读取"
    "write" -> "写入"
    "edit", "patch", "multiedit" -> "编辑"
    "shell", "bash", "sh" -> "命令"
    "grep", "search" -> "搜索"
    "glob" -> "查找文件"
    "webfetch", "fetch" -> "抓取网页"
    "websearch" -> "网页搜索"
    "task", "subagent" -> "子任务"
    else -> name
}

/** 去掉 patch 自带的文件头（Index/====/---/+++），路径已经在卡片副标题里显示一次了。 */
private fun cleanDiff(diff: String): String =
    diff.lineSequence()
        .filterNot { line ->
            line.startsWith("Index: ") ||
                line.startsWith("diff --git ") ||
                line.startsWith("--- ") ||
                line.startsWith("+++ ") ||
                (line.isNotEmpty() && line.all { it == '=' })
        }
        .joinToString("\n")
        .trim()

private fun firstLineText(text: String): String =
    text.lineSequence().firstOrNull()?.trim().orEmpty()

private fun shortToolPath(path: String, baseDir: String): String {
    val p = path.trim()
    if (p.isEmpty()) return ""
    val base = baseDir.trimEnd('/')
    if (base.isNotEmpty() && p.startsWith("$base/")) return p.removePrefix("$base/")
    val parts = p.trim('/').split('/').filter { it.isNotEmpty() }
    return when {
        parts.size <= 2 -> p
        else -> "…/" + parts.takeLast(2).joinToString("/")
    }
}

@Composable
private fun Footer(msg: Msg) {
    val tokens = msg.tokens ?: return
    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
    val color = rateColor(tokens.hitRate, dark)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(color, RoundedCornerShape(4.dp)),
        )
        Text(
            "命中 ${rateLabel(tokens.hitRate)}",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "in ${formatTokens(tokens.input)} · cache ${formatTokens(tokens.cacheRead)} · out ${formatTokens(tokens.outputAll)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (msg.cost > 0) {
            Text(
                formatCost(msg.cost),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LiveBubble(
    model: AppModel,
    detail: String,
    text: String = model.liveText,
    reasoning: String = model.liveReasoning,
    sending: Boolean = model.sending,
    onOpenReasoning: (String) -> Unit = {},
    onOpenPath: ((String) -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        // 不再单独画「流式思考卡」：思考卡只从消息网格里出（displayMessage 会补进去），
        // 避免它先在末尾新起一行、随后又跳进上一行的抖动。
        val showLiveReasoning = false
        if (showLiveReasoning) {
            // 和消息网格一样留 2dp 上下内边距：卡片从流式区移进消息时总高度不变（否则会跳 14px）
            Box(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
            // 和消息网格同一套列数：小/中/大随宽度自动，横屏自动增加列
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 3.dp
                val columns = capsuleColumns(detail, maxWidth)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Box(Modifier.weight(1f)) {
                        ReasoningBlock(reasoning, detail, live = true, onOpenReasoning = onOpenReasoning)
                    }
                    repeat(columns - 1) { Spacer(Modifier.weight(1f)) }
                }
            }
            }
        }
        if (text.isNotBlank() && !model.liveTextSettled) {
            AssistantText(text, onOpenPath)
        } else if (sending) {
            // 重试/网络抖动只在这里显示，不占消息列表：位置固定，不会把上面的卡片顶来顶去
            val retry = model.messages.lastOrNull()?.takeIf { it.isAssistant && it.retryAttempt != null }
            var now by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(retry?.retryAt) {
                if (retry != null) {
                    while (true) {
                        delay(1000)
                        now = System.currentTimeMillis()
                    }
                }
            }
            val line = if (retry != null) {
                buildString {
                    append("网络重试 ").append(retry.retryAttempt).append(" 次")
                    retry.retryAt?.let { at ->
                        append(" · ").append(((at - now) / 1000).coerceAtLeast(0)).append("s 后重试")
                    }
                }
            } else {
                model.statusLine.ifBlank { "正在生成…" }
            }
            Row(
                Modifier.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    line,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 子代理会话的只读页：完整沿用聊天里的卡片样式，默认「小」档，没有输入框、模型/模式选择。
 * 内容每 2s 拉一次，子代理还在跑的时候能看到它长出来。
 */
@Composable
fun SubagentScreen(
    model: AppModel,
    sessionID: String,
    title: String,
    onBack: () -> Unit,
) {
    var messages by remember(sessionID) { mutableStateOf<List<Msg>>(emptyList()) }
    var loading by remember(sessionID) { mutableStateOf(true) }
    var detailTool by remember { mutableStateOf<Part.Tool?>(null) }
    var reasoningView by remember { mutableStateOf<ReasoningView?>(null) }
    var cardView by remember { mutableStateOf<CardView?>(null) }
    LaunchedEffect(sessionID) {
        while (true) {
            messages = model.sessionMessages(sessionID)
            loading = false
            delay(2000)
        }
    }
    val info = model.sessionById(sessionID)
    val context = LocalContext.current
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // 顶部：返回 + 标题 + 子代理信息（没有输入框、模型、模式）
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickableNoRipple(onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "返回",
                    modifier = Modifier.size(20.dp).rotate(90f),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title.ifBlank { info?.shortTitle ?: "子代理" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        "子代理",
                        info?.agent?.takeIf { it.isNotBlank() },
                        "${messages.size} 条",
                        if (info?.busy == true) "运行中" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        androidx.compose.material3.HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
        if (loading && messages.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "正在读取子代理会话…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                messages.forEach { msg ->
                    MessageItem(
                        msg = model.displayMessage(msg),
                        detail = "compact",
                        baseDir = info?.directory.orEmpty(),
                        onOpenReasoning = { reasoningView = ReasoningView(it, live = false) },
                        onOpenTool = { detailTool = it },
                        onOpenCard = { t, b, md -> cardView = CardView(t, b, md) },
                        onOpenSubagent = { tool ->
                            model.subagentSession(tool, sessionID)?.let { kid ->
                                SubagentActivity.start(context, kid.id, kid.shortTitle)
                            }
                        },
                    )
                }
            }
        }
    }
    detailTool?.let { tool ->
        DetailOverlay(onDismiss = { detailTool = null }) { close ->
            ToolDetailCard(tool, info?.directory.orEmpty(), close, null)
        }
    }
    reasoningView?.let { view ->
        DetailOverlay(onDismiss = { reasoningView = null }) { close ->
            ReasoningDetailCard(view.text, false, close, detail = "compact")
        }
    }
    cardView?.let { card ->
        DetailOverlay(onDismiss = { cardView = null }) { close ->
            ReasoningDetailCard(
                card.body, false, close, card.title, cardIcon(card.title), "compact",
                markdown = card.markdown,
            )
        }
    }
}

@Composable
private fun RevertOptionRow(
    title: String,
    desc: String,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        color = AndrocColor.Medium,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickableNoRipple { onClick() },
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    danger -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Spacer(Modifier.height(2.dp))
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 暂存回退期间输入框上方的提示条：发送消息即确认，之前可以撤销。 */
@Composable
private fun RevertNoticeBar(onUndo: () -> Unit) {
    Surface(
        color = AndrocColor.Medium,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "已回退，发送新消息后生效",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onUndo,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
            ) {
                Text("撤销回退", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PendingRows(model: AppModel, onWithdraw: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 150.dp)
            .animateContentSize(tween(durationMillis = 100))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        model.queue.forEach { item ->
            // 胶囊行：比整张卡片更紧凑，多条时也不会把输入栏顶得很高
            Surface(
                color = AndrocColor.Pill,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .padding(start = 3.dp, end = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { model.withdrawQueued(item.id) { restored -> onWithdraw(restored) } },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            androidx.compose.ui.res.painterResource(com.a2heng.androc.ui.R.drawable.ic_return_horizontal),
                            contentDescription = "撤回编辑",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        item.text,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { model.cancelQueued(item.id) },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "移除",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallScrollToBottom(modifier: Modifier = Modifier, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        containerColor = AndrocColor.Medium,
        contentColor = MaterialTheme.colorScheme.primary,
        shape = CircleShape,
    ) {
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "回到底部", modifier = Modifier.size(22.dp))
    }
}

/** 选一张图 -> 最长边压到 1600px -> JPEG 85 -> inline base64（opencode 的 files[].uri）。 */
fun loadImageAttachment(context: Context, uri: Uri): Attachment? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
    val bitmap = BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return@runCatching null
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
    Attachment(
        name = "image_${System.currentTimeMillis()}.jpg",
        mime = "image/jpeg",
        base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP),
    )
}.getOrNull()

/** opencode 原生命令 + 本 App 的客户端命令（去重）。 */
private fun builtinClientCommands(): List<CommandInfo> = listOf(
    CommandInfo("compact", "压缩当前会话的上下文"),
    CommandInfo("interrupt", "中断当前回答"),
    CommandInfo("model", "切换模型"),
    CommandInfo("agent", "切换 Agent"),
    CommandInfo("usage", "查看 OpenCode Go 额度"),
    CommandInfo("reload", "重新加载服务端配置"),
)

private fun allCommands(model: AppModel): List<CommandInfo> =
    model.commands + builtinClientCommands().filter { extra ->
        model.commands.none { it.name == extra.name }
    }

@Composable
private fun SendModeItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "当前",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        onClick = onClick,
    )
}

// ---------------------------------------------------------------------------
// 表单（opencode 的 question / 结构化输入）
// ---------------------------------------------------------------------------

@Composable
private fun FormDialog(form: FormInfo, onDismiss: () -> Unit, onSubmit: (JsonObject) -> Unit) {
    val values = remember(form.id) { mutableStateMapOf<String, String>() }
    val bools = remember(form.id) { mutableStateMapOf<String, Boolean>() }
    val multis = remember(form.id) { mutableStateMapOf<String, Set<String>>() }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(form.title) },
        text = {
            // AppDialog 的内容区本身已经 verticalScroll；再套一层会拿到无限高度约束并闪退。
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                form.fields.forEach { field ->
                    FieldEditor(field, values, bools, multis)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val answer = buildJsonObject {
                    form.fields.forEach { f ->
                        when (f.type) {
                            "boolean" -> put(f.key, JsonPrimitive(bools[f.key] ?: f.defaultBool ?: false))
                            "multiselect" -> put(
                                f.key,
                                buildJsonArray {
                                    (multis[f.key] ?: emptySet()).forEach { add(JsonPrimitive(it)) }
                                },
                            )
                            "integer" -> values[f.key]?.toLongOrNull()?.let { put(f.key, JsonPrimitive(it)) }
                            "number" -> values[f.key]?.toDoubleOrNull()?.let { put(f.key, JsonPrimitive(it)) }
                            else -> {
                                // 选了选项就用选项，否则用自定义输入
                                val chosen = multis[f.key]?.firstOrNull()
                                put(f.key, JsonPrimitive(chosen ?: values[f.key] ?: ""))
                            }
                        }
                    }
                }
                onSubmit(answer)
            }) { Text("提交") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun FieldEditor(
    field: FormField,
    values: MutableMap<String, String>,
    bools: MutableMap<String, Boolean>,
    multis: MutableMap<String, Set<String>>,
) {
    Column {
        Text(
            field.title + if (field.required) " *" else "",
            style = MaterialTheme.typography.labelLarge,
        )
        if (field.description.isNotBlank()) {
            Text(
                field.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when (field.type) {
            "boolean" -> Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    bools[field.key] = !(bools[field.key] ?: field.defaultBool ?: false)
                }) {
                    Text(if (bools[field.key] ?: field.defaultBool ?: false) "是" else "否")
                }
            }
            "string" -> {
                val focusManager = LocalFocusManager.current
                // 点击输入框就用 press 事件取消单选：光靠 onFocusChanged 时，输入框已经聚焦就不会再触发
                val interaction = remember(field.key) { MutableInteractionSource() }
                LaunchedEffect(interaction, field.key) {
                    interaction.interactions.collect { event ->
                        if (event is PressInteraction.Press && field.type != "multiselect") {
                            if (!multis[field.key].isNullOrEmpty()) multis[field.key] = emptySet()
                        }
                    }
                }
                // 选项在上面，自定义输入在最下面
                if (field.options.isNotEmpty()) {
                    OptionChips(field, multis, values) {
                        // 选选项 = 关掉自定义回答：清空文字并收起焦点，两块互相排斥
                        values[field.key] = ""
                        focusManager.clearFocus()
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "或自定义回答",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val singleChosen = field.options.isNotEmpty() &&
                    field.type != "multiselect" &&
                    !multis[field.key].isNullOrEmpty()
                OutlinedTextField(
                    value = values[field.key] ?: field.defaultText ?: "",
                    onValueChange = {
                        values[field.key] = it
                        // 自己输入时，上面的单选选项自动取消
                        if (field.type != "multiselect") multis[field.key] = emptySet()
                    },
                    placeholder = {
                        Text(
                            field.placeholder.ifBlank {
                                when {
                                    singleChosen -> "点这里输入自定义回答（会取消上面的选择）"
                                    field.options.isNotEmpty() -> "或者直接输入…"
                                    else -> ""
                                }
                            },
                        )
                    },
                    interactionSource = interaction,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
            }
            "multiselect" -> OptionChips(field, multis, values)
            else -> OutlinedTextField(
                value = values[field.key] ?: field.defaultText ?: "",
                onValueChange = { values[field.key] = it },
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
    }
}

@Composable
private fun OptionChips(
    field: FormField,
    multis: MutableMap<String, Set<String>>,
    values: MutableMap<String, String>,
    onPicked: () -> Unit = {},
) {
    // 用不可变 Set 放在 state map 里：每次点击整体替换，避免 list 变异不触发重组 / 状态错乱
    val selected = multis[field.key] ?: emptySet()
    val primary = MaterialTheme.colorScheme.primary
    val isMulti = field.type == "multiselect"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        field.options.forEach { option ->
            val isSelected = option.value in selected
            Surface(
                color = if (isSelected) AndrocColor.MediumStrong
                else AndrocColor.Medium,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isSelected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickableNoRipple {
                        // 与官方前端一致：单选再点同一项不会取消；多选是切换；
                        // 选选项 = 关掉自定义回答（清空文字并收键盘），两块互斥。
                        if (isMulti) {
                            multis[field.key] =
                                if (isSelected) selected - option.value else selected + option.value
                        } else {
                            multis[field.key] = setOf(option.value)
                            onPicked()
                        }
                    },
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 选中状态一定要看得出来：单选是圆点，多选是打勾方块
                    val markShape = if (isMulti) RoundedCornerShape(4.dp) else CircleShape
                    Box(
                        Modifier
                            .size(16.dp)
                            .border(1.5.dp, if (isSelected) primary else MaterialTheme.colorScheme.outline, markShape)
                            .background(if (isSelected) primary else Color.Transparent, markShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .background(MaterialTheme.colorScheme.onPrimary, CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            option.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = if (isSelected) AndrocColor.OnMedium
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        if (option.description.isNotBlank()) {
                            Text(
                                option.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
