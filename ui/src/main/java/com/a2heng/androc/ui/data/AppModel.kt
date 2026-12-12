package com.a2heng.androc.ui.data

import android.app.Application
import com.a2heng.androc.ui.BuildConfig
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import org.connectbot.terminal.TerminalDimensions
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory
import com.a2heng.androc.ui.ConnectionService
import com.a2heng.androc.ui.OverlayBubble
import com.a2heng.androc.ui.ServerModelHost
import com.a2heng.androc.ui.ServerModelWriter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

class AppModel(app: Application) : AndroidViewModel(app) {

    init {
        if (BuildConfig.DEBUG) DebugState.attach(this)
    }

    private val prefs = app.getSharedPreferences("opencode-mobile", Application.MODE_PRIVATE)

    // 打开的会话（卷帘里的标签）：只在用户手动 × 或删除会话时才移除，
    // 并且持久化，重启 App 后仍然在。运行中/有后台 shell 不会自动塞进来。
    private fun persistOpenSessions() {
        prefs.edit()
            .putString("open_sessions", openSessions.joinToString("\n") { it.id })
            .apply()
    }

    private fun restoreOpenSessions() {
        if (openSessions.isNotEmpty()) return
        val ids = prefs.getString("open_sessions", "").orEmpty()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (ids.isEmpty()) return
        val restored = ids.mapNotNull { id -> sessions.firstOrNull { it.id == id } }
        if (restored.isNotEmpty()) openSessions = restored.take(20)
    }

    // ---- 连接 ---------------------------------------------------------------
    var serverUrl by mutableStateOf(prefs.getString("url", "") ?: "")
        private set
    var password by mutableStateOf(prefs.getString("password", "") ?: "")
        private set
    var connected by mutableStateOf(false)
        private set
    var connecting by mutableStateOf(false)
        private set
    /**
     * 自动连接（冷启动 / 切服务器）进行中：此时先留在主界面，
     * 连上了就直接跳过登录页，连不上再退回登录页。
     */
    var autoConnecting by mutableStateOf(false)
        private set
    var connectionError by mutableStateOf<String?>(null)
        private set
    var serverVersion by mutableStateOf("")
        private set
    var homeDir by mutableStateOf("")
    /** 服务器/本机真正用于“Home”胶囊的目录；远程 Windows 取 %USERPROFILE%。 */
    var filesHome by mutableStateOf("")
        private set
    private var filesHomeTried = false
        private set

    /**
     * 连接过的服务器（地址 + 密码）。只有真正 ping 通过才写入，
     * 登录页可以直接下拉选择并自动回填。
     */
    var savedConnections by mutableStateOf(loadSavedConnections())
        private set

    /** 底部服务器条固定显示的服务器（按进入顺序稳定排列）。 */
    var pinnedServers by mutableStateOf(
        prefs.getString("pinned_servers", "").orEmpty()
            .split(",")
            .filter { it.isNotBlank() },
    )
        private set

    fun togglePinnedServer(url: String) {
        val next = if (url in pinnedServers) pinnedServers - url else pinnedServers + url
        pinnedServers = next
        prefs.edit().putString("pinned_servers", next.joinToString(",")).apply()
    }

    private fun loadSavedConnections(): List<SavedConnection> {
        val raw = prefs.getString("saved_connections", "").orEmpty()
        if (raw.isBlank()) {
            // 老版本只存了一个 url/password，升级后先把它当成第一条；
            // 用户把列表删空后要尊重空列表，不能再从 url 复活。
            if (prefs.getBoolean("saved_connections_v1", false)) return emptyList()
            val legacyUrl = prefs.getString("url", "").orEmpty()
            if (legacyUrl.isBlank()) return emptyList()
            return listOf(
                SavedConnection(
                    OcClient.normalize(legacyUrl),
                    prefs.getString("password", "").orEmpty(),
                    connectionKindOf(legacyUrl),
                ),
            )
        }
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 2) return@mapNotNull null
            runCatching {
                val url = String(android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP))
                val pwd = String(android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP))
                val kind = parts.getOrNull(2)
                    ?.let { String(android.util.Base64.decode(it, android.util.Base64.NO_WRAP)) }
                    ?.let { name -> ConnectionKind.entries.firstOrNull { it.name == name } }
                    ?: connectionKindOf(url)
                if (url.isBlank()) null else SavedConnection(url, pwd, kind)
            }.getOrNull()
        }.toList()
    }

    private fun persistSavedConnections() {
        val enc = { s: String ->
            android.util.Base64.encodeToString(s.toByteArray(), android.util.Base64.NO_WRAP)
        }
        prefs.edit()
            .putString(
                "saved_connections",
                savedConnections.joinToString("\n") {
                    val kind = android.util.Base64.encodeToString(
                        it.kind.name.toByteArray(),
                        android.util.Base64.NO_WRAP,
                    )
                    enc(it.url) + "|" + enc(it.password) + "|" + kind
                },
            )
            .putBoolean("saved_connections_v1", true)
            .apply()
    }

    /** 连接成功后调用：同地址只保留一条，最近使用的排在最前。 */
    fun rememberConnection(
        url: String,
        pwd: String,
        kind: ConnectionKind? = null,
    ) {
        val normalized = OcClient.normalize(url)
        if (normalized.isBlank()) return
        val entry = SavedConnection(normalized, pwd, kind ?: connectionKindOf(normalized))
        val next = listOf(entry) + savedConnections.filterNot { it.url == normalized }
        savedConnections = next.take(12)
        persistSavedConnections()
    }

    /** 某个分类下的已保存连接（本机 / 局域网 / 远程），最近使用在前。 */
    fun savedConnectionsOf(kind: ConnectionKind): List<SavedConnection> =
        savedConnections.filter { it.kind == kind }

    fun forgetConnection(url: String) {
        savedConnections = savedConnections.filterNot { it.url == url }
        persistSavedConnections()
    }

    /** 输入地址时按规范化后的地址匹配已保存的连接，用来回填密码。 */
    fun savedConnectionFor(input: String): SavedConnection? {
        if (input.isBlank()) return null
        val normalized = runCatching { OcClient.normalize(input) }.getOrNull() ?: return null
        return savedConnections.firstOrNull { it.url == normalized }
    }

    /**
     * 本机内核还是远程服务器。只用于设置页展示插件，不参与连接逻辑。
     */
    fun isLocalServer(): Boolean = isLocalUrl(serverUrl)

    /** 目录在手机应用私有路径下：即使是通过局域网地址连的本机，也按本机 Git 处理。 */
    private fun isPhoneLocalDir(dir: String): Boolean =
        dir.startsWith("/data/data/") || dir.startsWith("/data/user/0/")

    /** 当前是否使用「手机本机 Git」（目录在应用私有路径下也算）。 */
    val localGitActive: Boolean
        get() = LocalGit.available() &&
            (isLocalUrl(serverUrl) || isPhoneLocalDir(gitDirectory.orEmpty()))

    fun isLocalUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val host = runCatching { java.net.URI(url).host }
            .getOrNull()?.lowercase() ?: return false
        return host == "127.0.0.1" || host == "localhost" ||
            host == "::1" || host == "[::1]"
    }

    /**
     * 连接选择器的顺序：本机永远第一，其余保持“最近使用”顺序。
     */
    fun savedConnectionsSorted(): List<SavedConnection> {
        return savedConnections.sortedByDescending { if (isLocalUrl(it.url)) 1 else 0 }
    }

    /**
     * full 构建把 kernel/tools 都打在 APK 里；standalone UI 构建传 false。
     * PackManager 落地后，这两个值改由安装状态驱动。
     */
    var kernelBundled by mutableStateOf(false)
        private set
    var toolsBundled by mutableStateOf(false)
        private set

    fun setBundled(kernel: Boolean, tools: Boolean) {
        kernelBundled = kernel
        toolsBundled = tools
    }


    /**
     * 切换到另一个已保存的服务器。先断开（取消流、清空当前会话），
     * 再用新地址连接；失败会停在登录页，不会把两个服务器的会话混在一起。
     */
    fun switchTo(saved: SavedConnection) {
        if (saved.url == serverUrl && connected) return
        val keepUi = connected
        disconnect()
        serverUrl = saved.url
        password = saved.password
        if (keepUi) {
            // 不闪回登录页：先把这个服务器上次的列表贴回来，连接在后台完成。
            autoConnecting = true
            sessions = sessionsByServer[saved.url] ?: emptyList()
        }
        connectSmart(saved.url, saved.password)
    }

    fun switchTo(url: String, pwd: String) {
        val normalized = OcClient.normalize(url)
        switchTo(SavedConnection(normalized, pwd, connectionKindOf(normalized)))
    }

    /**
     * 运行中发送方式。opencode 的 delivery 只有 steer / queue，且**默认是 steer**
     * （见 core/src/session/session.ts：input.delivery ?? "steer"）。
     * 「中断后发送」是本 App 的客户端行为，不是 opencode 的 delivery。
     */
    var sendMode by mutableStateOf(
        run {
            if (!prefs.getBoolean("send_mode_v2", false)) {
                prefs.edit()
                    .putString("send_mode", "steer")
                    .putBoolean("send_mode_v2", true)
                    .apply()
            }
            prefs.getString("send_mode", "steer") ?: "steer"
        },
    )
        private set

    /** 退出应用后在桌面显示的会话悬浮窗；需要 SYSTEM_ALERT_WINDOW 权限。 */
    var overlayBubble by mutableStateOf(prefs.getBoolean("overlay_bubble", false))
        private set

    fun updateOverlayBubble(enabled: Boolean) {
        overlayBubble = enabled
        prefs.edit().putBoolean("overlay_bubble", enabled).apply()
        OverlayBubble.refresh(getApplication())
    }

    var overlayOpacity by mutableStateOf(prefs.getString("overlay_opacity", "semi") ?: "semi")
        private set
    var overlayStyle by mutableStateOf(prefs.getString("overlay_style", "follow") ?: "follow")
        private set

    fun updateOverlayOpacity(key: String) {
        overlayOpacity = key
        prefs.edit().putString("overlay_opacity", key).apply()
        OverlayBubble.refresh(getApplication())
    }

    fun updateOverlayStyle(key: String) {
        overlayStyle = key
        prefs.edit().putString("overlay_style", key).apply()
        OverlayBubble.refresh(getApplication())
    }

    /** 聊天显示：compact（精简，工具一行 + 点击气泡看详情）/ full（完整，全部展开） */
    var detailLevel by mutableStateOf(
        (prefs.getString("detail_level", "full") ?: "full").let {
            if (it == "normal" || it == "verbose") "full" else it
        },
    )
        private set

    /** 会话列表排序：true=按文件夹分组，false=按时间 */
    var sessionsGroupByFolder by mutableStateOf(prefs.getBoolean("sessions_group_by_folder", true))
        private set

    /**
     * 平板模式：开启后左右分栏（列表 + 聊天，文件/终端也是双列）；
     * 关闭时哪怕横屏也和手机一样。默认关闭，用户可在设置里打开。
     */
    var tabletMode by mutableStateOf(prefs.getBoolean("tablet_mode", false))
        private set

    /** 平板模式的分栏是否收起（收起后只留最左侧 rail，主区域单列）。 */
    var sidebarCollapsed by mutableStateOf(prefs.getBoolean("sidebar_collapsed", false))
        private set

    /** 聊天底部气泡的位置：bottom（右下角）/ top（右上角）。 */
    var bubblePosition by mutableStateOf(prefs.getString("bubble_position", "bottom") ?: "bottom")
        private set

    /** 主题色：mono（默认）/ dynamic（Material You）/ custom（自定义强调色）/ 预设色名 */
    var themeMode by mutableStateOf(prefs.getString("theme_mode", "mono") ?: "mono")
        private set

    /** 自定义强调色（ARGB）。themeMode == "custom" 时生效。 */
    var themeCustomColor by mutableStateOf(prefs.getLong("theme_custom_color", 0xFF8FA3B8))
        private set

    /** 外观：system（默认）/ light / dark */
    var appearance by mutableStateOf(prefs.getString("appearance", "system") ?: "system")
        private set

    /** 服务端默认模型（只读；新会话的最终兜底） */
    var serverDefaultModel by mutableStateOf<ModelRef?>(null)
        private set

    /** 新会话默认模式；没有会话时在设置里选，创建会话后自动应用 */
    var defaultAgent by mutableStateOf(prefs.getString("default_agent", "") ?: "")

    /** 前端最近使用的模型；新会话优先用它，而不是改服务器默认 */
    var recentModel by mutableStateOf<ModelRef?>(
        run {
            val id = prefs.getString("recent_model_id", "") ?: ""
            val provider = prefs.getString("recent_model_provider", "") ?: ""
            val variant = prefs.getString("recent_model_variant", "")?.takeIf { it.isNotBlank() }
            if (id.isBlank() || provider.isBlank()) null else ModelRef(id, provider, variant)
        },
    )
        private set

    /** 从其它应用分享进来的内容，等聊天页消费 */
    var pendingDraft by mutableStateOf<String?>(null)
        private set
    var pendingAttachment by mutableStateOf<Attachment?>(null)
        private set
    var shells by mutableStateOf<List<ShellInfo>>(emptyList())
        private set

    /** 当前会话的 /goal 状态；没有目标或服务端不支持时是 null。 */
    var goal by mutableStateOf<GoalState?>(null)
        private set

    fun loadGoal(sessionID: String = current?.id.orEmpty(), directory: String? = current?.directory) {
        if (sessionID.isBlank()) {
            goal = null
            return
        }
        val c = client ?: return
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) {
                runCatching { c.goal(sessionID, directory) }.getOrNull()
            }
            if (current?.id == sessionID) goal = fresh
        }
    }

    /** 目标的 pause / resume / clear：走服务端 `/goal` 命令，和手动输入命令完全同一条路径。 */
    fun goalControl(action: String) {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.runCommand(s.id, "goal", action) }
                if (action == "clear") goal = null
                loadGoal(s.id, s.directory)
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun refreshShells(directory: String? = current?.directory) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                // 只保留正在跑的；跑完的在服务端队列里自然消失，不需要本地留档。
                // 服务端的 shell 是 location 作用域的：会话目录和默认 location 各查一次再合并，
                // 避免同一个会话的 shell 因为创建时的 location 不同而漏掉。
                shells = withContext(Dispatchers.IO) {
                    val scoped = runCatching { c.shells(directory) }.getOrDefault(emptyList())
                    val fallback = if (directory != null) {
                        runCatching { c.shells(null) }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    (scoped + fallback).distinctBy { it.id }
                }.filter { it.status.isEmpty() || it.status == "running" }
            } catch (_: Exception) {
            }
        }
    }

    suspend fun loadShellOutput(id: String, cursor: Int = 0, limit: Int = 65536): ShellOutputPage? {
        val c = client ?: return null
        return withContext(Dispatchers.IO) {
            runCatching { c.shellOutputPage(id, current?.directory, cursor, limit) }.getOrNull()
        }
    }

    fun stopShell(id: String) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.stopShell(id, current?.directory) }
                refreshShells()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /** 版本号来自包管理器（library 模块没有 BuildConfig.VERSION_NAME）。 */
    val appVersion: String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")
    var checkingUpdate by mutableStateOf(false)
        private set
    var updateMessage by mutableStateOf<String?>(null)
        private set
    var updateInfo by mutableStateOf<UpdateInfo?>(null)
        private set
    var downloadingUpdate by mutableStateOf(false)
        private set
    var updateProgress by mutableStateOf(0)
        private set

    var client: OcClient? = null
        private set

    // ---- 会话 ---------------------------------------------------------------
    var sessions by mutableStateOf<List<SessionInfo>>(emptyList())
        private set

    /** 全部会话（含子代理会话）。子会话不进列表，只在 task 卡里点开查看。 */
    private var allSessions: List<SessionInfo> = emptyList()
    var activeIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** 每个「活跃会话」第一次被观察为 active 的时间；用于稳定的"先活动在上"排序。 */
    var activeSince by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    /**
     * 置顶会话的固定展示顺序（最早进入置顶的在最前）。
     * 只要置顶还在有效期内，顺序就永远不变：切屏、刷新、退出 App 都保持。
     */
    var activeOrder by mutableStateOf<List<String>>(emptyList())
        private set

    /** 上次运行保存的置顶顺序与最后活跃时间：重启后按原顺序恢复，过期的丢掉。 */
    private val savedPinOrder: List<String> =
        prefs.getString("pin_order", "").orEmpty().split(",").filter { it.isNotBlank() }
    private val savedPinLastSeen: Map<String, Long> =
        prefs.getString("pin_last_seen", "").orEmpty().split(",")
            .mapNotNull { item ->
                val id = item.substringBefore(':')
                val at = item.substringAfter(':', "").toLongOrNull()
                if (id.isBlank() || at == null) null else id to at
            }
            .toMap()

    /** 把当前置顶顺序与最后活跃时间写回磁盘。 */
    private var lastPinPersist = 0L

    private fun persistPins() {
        prefs.edit()
            .putString("pin_order", activeOrder.joinToString(","))
            .putString(
                "pin_last_seen",
                activeOrder.joinToString(",") { "$it:${lastSeenActive[it] ?: 0L}" },
            )
            .apply()
    }

    /**
     * 会话结束后不会立刻变成「不活跃」：最后一次观察到它 active 之后的一个宽限期内
     * 仍算活跃（只影响列表分组/排序，不影响真正的 busy 判断）。
     * 这样刚聊完的会话不会马上掉到下面，两个会话也不会因为其中一个结束而互换位置。
     */
    private val lastSeenActive = mutableMapOf<String, Long>()

    /** 手动「取消置顶」的会话：不再算活跃，直到它下一次真的开始跑。 */
    var hiddenHot by mutableStateOf<Set<String>>(emptySet())
        private set

    init {
        // 恢复上次的置顶顺序：只在有效期内的保留，顺序原样不动。
        val now = System.currentTimeMillis()
        savedPinLastSeen.forEach { (id, at) -> lastSeenActive[id] = at }
        activeOrder = savedPinOrder.filter { id ->
            now - (savedPinLastSeen[id] ?: 0L) < ACTIVE_GRACE_MS
        }
        if (activeOrder != savedPinOrder) persistPins()
    }

    /** 仍然算「活跃」：正在跑，或者刚结束不到 [ACTIVE_GRACE_MS]。 */
    fun isHot(sessionID: String, now: Long = System.currentTimeMillis()): Boolean =
        sessionID !in hiddenHot && (sessionID in activeIds || now - (lastSeenActive[sessionID] ?: 0L) < ACTIVE_GRACE_MS)

    /** 列表菜单里的「取消置顶」：清掉活跃标记，立刻落回普通列表；下次真正运行会自动恢复。 */
    fun cancelHot(sessionID: String) {
        hiddenHot = hiddenHot + sessionID
        lastSeenActive.remove(sessionID)
        if (sessionID in activeSince) activeSince = activeSince - sessionID
        if (sessionID in activeOrder) {
            activeOrder = activeOrder - sessionID
            persistPins()
        }
    }

    private fun applyActiveIds(next: Set<String>) {
        val now = System.currentTimeMillis()
        // 每轮都刷新「最后一次活跃时间」（即便集合没变），否则长时间运行后停止会立刻过期
        if (next.isNotEmpty()) next.forEach { lastSeenActive[it] = now }
        // 会话重新开始跑：清掉手动的「取消置顶」，下一轮结束仍然按活跃展示
        if (hiddenHot.isNotEmpty()) {
            val back = next.filter { it in hiddenHot }
            if (back.isNotEmpty()) hiddenHot = hiddenHot - back.toSet()
        }
        // 固定展示顺序：后加入置顶的排在后面；仍在有效期内的保持原位，绝不重排。
        // 同一轮一起变活跃时按 id 排序，保证结果确定、不会来回颠倒。
        val order = activeOrder.toMutableList()
        next.filter { it !in order && it !in hiddenHot }
            .sorted()
            .forEach { order.add(it) }
        order.removeAll { id -> id !in next && now - (lastSeenActive[id] ?: 0L) >= ACTIVE_GRACE_MS }
        if (order != activeOrder) {
            activeOrder = order
            persistPins()
        } else if (next.isNotEmpty() && now - lastPinPersist >= 30_000L) {
            // 顺序没变，但最后活跃时间在走：定期落盘，重启后置顶不会因为时间戳太旧被误删。
            lastPinPersist = now
            persistPins()
        }
        if (next == activeIds) return
        // 活动集合没变时不要新建 map，避免会话列表因为 activeSince 引用变化整表重组。
        if (activeSince.keys != next) {
            val since = activeSince.toMutableMap()
            next.forEach { if (since[it] == null) since[it] = now }
            // 已经过了宽限期、又不在运行中的，忘掉它的开始时间
            since.keys.toList().forEach { id ->
                if (id !in next && now - (lastSeenActive[id] ?: 0L) >= ACTIVE_GRACE_MS) since.remove(id)
            }
            activeSince = since
        }
        activeIds = next
    }
    var sessionsLoading by mutableStateOf(false)
        private set
    var current by mutableStateOf<SessionInfo?>(null)

    /** 最近打开过的会话（顶部下拉里展示的“活着的标签页”） */
    var openSessions by mutableStateOf<List<SessionInfo>>(emptyList())
        private set
    var messages by mutableStateOf<List<Msg>>(emptyList())
        private set
    var messagesLoading by mutableStateOf(false)
        private set
    var sending by mutableStateOf(false)
        private set
    var liveText by mutableStateOf("")
        private set
    var liveReasoning by mutableStateOf("")
        private set
    /** 当前流式思考/正文所属的 assistant 消息 ID；换步时先清空，避免把上一步的内容带到下一行 */
    private var liveAssistantID = ""

    /** 正在流式输出的 assistant 消息 id（空表示没有）；列表用它决定哪个 run 不拆行。 */
    val liveAssistantId: String get() = liveAssistantID
    /** 思考已经 started（可能还没收到第一个 delta）：UI 用它在空文本时先占一张空白卡 */
    var liveReasoningActive by mutableStateOf(false)
        private set
    var statusLine by mutableStateOf("")
        private set
    var queue by mutableStateOf<List<Queued>>(emptyList())
        private set
    /** 是否还能往更早翻页（服务端 cursor.next 非空）。 */
    var hasOlderMessages by mutableStateOf(false)
        private set
    var loadingOlderMessages by mutableStateOf(false)
        private set
    private var olderCursor: String? = null
    private data class CachedMessages(val messages: List<Msg>, val cursor: String?)
    /** 每个打开过的会话的已加载消息，切回来不重新拉；最多 8 个。 */
    private val sessionMessageCache = mutableMapOf<String, CachedMessages>()
    /** 每个服务器最近一次的会话列表：切换服务器时先显示旧数据，再后台刷新。 */
    private val sessionsByServer = mutableMapOf<String, List<SessionInfo>>()
    val queuedCount: Int get() = queue.size
    var lastError by mutableStateOf<String?>(null)
        private set

    // ---- 权限 / 表单 --------------------------------------------------------
    var permissions by mutableStateOf<List<PermissionReq>>(emptyList())
        private set
    var forms by mutableStateOf<List<FormInfo>>(emptyList())
        private set

    // ---- 模型 / Agent -------------------------------------------------------
    var agents by mutableStateOf<List<JsonObject>>(emptyList())
        private set
    var models by mutableStateOf<List<JsonObject>>(emptyList())
        private set
    var commands by mutableStateOf<List<CommandInfo>>(emptyList())
        private set
    /** modelID -> context window */
    var contextLimits by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    /** modelID -> 来源分组：0 免费 / 1 opencode go / 2 opencode console / 3 其它 */
    var modelGroupById by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    /** 模型 Provider / 集成；用于“连接 API / OAuth”。 */
    var integrations by mutableStateOf<List<IntegrationInfo>>(emptyList())
        private set
    var integrationBusy by mutableStateOf<String?>(null)
        private set

    // ---- OpenCode Go 额度 ---------------------------------------------------
    var goLimits by mutableStateOf<UsageLimitsInfo?>(null)
        private set
    var goActivity by mutableStateOf<GoActivity?>(null)
        private set
    var goUsageLoading by mutableStateOf(false)
        private set
    var goUsageError by mutableStateOf<String?>(null)
        private set
    var goUsageFetchedAt by mutableStateOf(0L)
        private set
    private var goUsageJob: Job? = null

    /**
     * 读取 Go 额度：`/api/experimental/usage/limits` 给三个窗口的百分比，
     * Console 的 `/api/activity/go` 给每日累计曲线。曲线失败不影响百分比。
     */
    fun loadGoUsage(directory: String? = current?.directory, force: Boolean = false) {
        val c = client ?: return
        if (!force && goUsageFetchedAt > 0 && System.currentTimeMillis() - goUsageFetchedAt < 60_000) return
        goUsageJob?.cancel()
        goUsageLoading = true
        goUsageError = null
        goUsageJob = viewModelScope.launch {
            try {
                val limits = withContext(Dispatchers.IO) { c.usageLimits(directory) }
                goLimits = limits
                if (limits?.go == null) {
                    goActivity = null
                    goUsageError = "这个 OpenCode Console 没有 Go 额度"
                    return@launch
                }
                // usage/limits 会顺手刷新过期的 Console 凭据；刷新后再读凭据拿每日用量。
                goActivity = withContext(Dispatchers.IO) {
                    runCatching {
                        val credential = parseConsoleCredential(c.credentials()) ?: return@runCatching null
                        c.goActivity(credential)
                    }.getOrNull()
                }
                goUsageFetchedAt = System.currentTimeMillis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                goUsageError = e.message ?: "读取 Go 额度失败"
            } finally {
                goUsageLoading = false
            }
        }
    }

    // ---- 缓存看板 -----------------------------------------------------------
    var caches by mutableStateOf<List<SessionCache>>(emptyList())
        private set
    var cacheLoading by mutableStateOf(false)
        private set
    var cacheError by mutableStateOf<String?>(null)
        private set
    var cacheFetchedAt by mutableStateOf(0L)
        private set

    /** 单个会话的缓存详情（从会话列表点命中率进入） */
    var cacheDetail by mutableStateOf<SessionCache?>(null)
        private set
    var cacheDetailLoading by mutableStateOf(false)
        private set
    var cacheDetailError by mutableStateOf<String?>(null)
        private set
    /** 内存缓存：同一个会话第二次打开直接秒开，后台再刷新。 */
    private val cacheDetailCache = mutableMapOf<String, SessionCache>()
    private var cacheDetailJob: Job? = null

    fun loadCacheDetail(session: SessionInfo) {
        val c = client ?: return
        val cached = cacheDetailCache[session.id]
        if (cached != null) {
            cacheDetail = cached
            cacheDetailLoading = false
            cacheDetailError = null
        } else {
            cacheDetailLoading = true
            cacheDetailError = null
        }
        cacheDetailJob?.cancel()
        cacheDetailJob = viewModelScope.launch {
            try {
                // 只取最新一页（200 条）算步骤；总量用服务端的 session.tokens，不再拉全历史
                val page = withContext(Dispatchers.IO) {
                    c.messagesPage(session.id, limit = 100, order = "desc")
                }
                val detail = withContext(Dispatchers.Default) {
                    SessionCache(session, stepsOf(page.messages), session.tokens)
                }
                if (cacheDetailCache.size >= 12) {
                    cacheDetailCache.keys.firstOrNull { it != session.id }?.let { cacheDetailCache.remove(it) }
                }
                cacheDetailCache[session.id] = detail
                if (cacheTarget?.id == session.id) cacheDetail = detail
            } catch (e: Exception) {
                if (cacheTarget?.id == session.id && cached == null) cacheDetailError = e.message
            } finally {
                if (cacheTarget?.id == session.id) cacheDetailLoading = false
            }
        }
    }

    fun clearCacheDetail() {
        cacheDetail = null
        cacheDetailError = null
    }

    // ---- 上下文用量 ---------------------------------------------------------
    var contextUsage by mutableStateOf<ContextUsage?>(null)
        private set
    var contextUsageLoading by mutableStateOf(false)
        private set

    fun loadContextUsage(sessionID: String? = current?.id) {
        val id = sessionID ?: return
        val c = client ?: return
        if (contextUsageLoading) return
        contextUsageLoading = true
        viewModelScope.launch {
            try {
                contextUsage = withContext(Dispatchers.IO) { c.contextUsage(id) }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            } finally {
                contextUsageLoading = false
            }
        }
    }

    var contextRaw by mutableStateOf<ContextRaw?>(null)
        private set
    var contextRawLoading by mutableStateOf(false)
        private set

    fun loadContextRaw(sessionID: String? = current?.id) {
        val id = sessionID ?: return
        val c = client ?: return
        if (contextRawLoading) return
        contextRawLoading = true
        viewModelScope.launch {
            try {
                contextRaw = withContext(Dispatchers.IO) { c.contextRaw(id) }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            } finally {
                contextRawLoading = false
            }
        }
    }

    fun clearContextUsage() {
        contextUsage = null
        contextRaw = null
    }

    var sessionStats by mutableStateOf<SessionStats?>(null)
        private set
    var sessionStatsLoading by mutableStateOf(false)
        private set

    fun loadSessionStats() {
        val c = client ?: return
        if (sessionStatsLoading) return
        sessionStatsLoading = true
        viewModelScope.launch {
            try {
                sessionStats = withContext(Dispatchers.IO) { c.sessionStats() }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            } finally {
                sessionStatsLoading = false
            }
        }
    }

    fun clearSessionStats() {
        sessionStats = null
    }

    var sessionDiff by mutableStateOf<List<VcsDiffFile>?>(null)
        private set
    var sessionDiffLoading by mutableStateOf(false)
        private set

    fun loadSessionDiff(id: String? = current?.id) {
        val sid = id ?: return
        val c = client ?: return
        if (sessionDiffLoading) return
        sessionDiffLoading = true
        viewModelScope.launch {
            try {
                sessionDiff = withContext(Dispatchers.IO) { c.sessionDiff(sid) }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            } finally {
                sessionDiffLoading = false
            }
        }
    }

    fun clearSessionDiff() {
        sessionDiff = null
    }

    /** 当前打开的缓存详情页（会话列表或对话标题里的命中率胶囊共用） */
    var cacheTarget by mutableStateOf<SessionInfo?>(null)
        private set

    fun openCache(session: SessionInfo) {
        cacheTarget = session
        loadCacheDetail(session)
    }

    fun closeCache() {
        cacheTarget = null
        clearCacheDetail()
    }

    // ---- 文件 ---------------------------------------------------------------
    /** 宿主指定的“/”；null = 真机根目录（Androc 现在用真实文件系统）。 */
    var fsRootOverride by mutableStateOf<String?>(null)
        private set
    var fsDir by mutableStateOf("")
        private set
    var fsRoot by mutableStateOf("")
    /** Windows 服务端探测到的盘符根（C:/、D:/…），POSIX 为空。 */
    var fsDrives by mutableStateOf<List<String>>(emptyList())
        private set
    var fsEntries by mutableStateOf<List<FsEntry>>(emptyList())
        private set
    var fsLoading by mutableStateOf(false)
        private set
    var fsError by mutableStateOf<String?>(null)
        private set
    /** Última petición de listado; las respuestas viejas se descartan. */
    private var fsLoadSeq = 0
    var openFile by mutableStateOf<String?>(null)
        private set
    var openFileText by mutableStateOf("")
        private set
    var openFileLoading by mutableStateOf(false)
        private set
    var openFileImage by mutableStateOf<android.graphics.Bitmap?>(null)
        private set
    var openFileMime by mutableStateOf("")
        private set
    var openFileBinary by mutableStateOf(false)
        private set
    var openFileMarkdown by mutableStateOf(false)
        private set
    /** 音视频预览：写到缓存文件后的本地 URI */
    var openFileMediaUri by mutableStateOf<android.net.Uri?>(null)
        private set
    /** "audio" / "video" */
    var openFileMediaKind by mutableStateOf<String?>(null)
        private set
    var openFileBytesSize by mutableStateOf(0L)
        private set
    /** PDF / 压缩包 / APK / 字体 / HTML / 十六进制等扩展预览。 */
    var openFileSpecial by mutableStateOf<SpecialPreview?>(null)
        private set

    // ---- Git / VCS（上下文按钮打开）-----------------------------------------
    var gitDirectory by mutableStateOf<String?>(null)
        private set
    var gitInfo by mutableStateOf(VcsInfo())
        private set
    var gitStatus by mutableStateOf<List<VcsFileStatus>>(emptyList())
        private set
    var gitDiffFiles by mutableStateOf<List<VcsDiffFile>>(emptyList())
        private set
    var gitLoading by mutableStateOf(false)
        private set
    var gitError by mutableStateOf<String?>(null)
    /** 本机 Git 的原始输出/诊断，检测为空时显示在 Git 页里。 */
    var gitDiagnostic by mutableStateOf<String?>(null)
        private set
    var gitSelectedFile by mutableStateOf<String?>(null)
        private set
    var gitMode by mutableStateOf("working") // working | branch
        private set
    var gitBaseLabel by mutableStateOf<String?>(null)
        private set

    fun openGit(directory: String) {
        val dir = directory.ifBlank { current?.directory.orEmpty() }.ifBlank { homeDir }
        if (dir.isBlank()) return
        gitDirectory = dir
        gitSelectedFile = null
        gitError = null
        gitInfo = VcsInfo()
        gitStatus = emptyList()
        gitDiffFiles = emptyList()
        gitBaseLabel = null
        gitMode = "working"
        gitDiagnostic = null
        gitLoading = true
        loadGit("working")
    }

    /**
     * 在服务端初始化 Git 仓库。
     *
     * 服务端会缓存「某个 location 有没有 VCS」；如果用户是在终端里手动
     * `git init` 的，这里会先撞到 409（仓库已存在），随后重建 location 缓存，
     * 再读一次就能看到仓库。两种情况都走同一套收尾。
     */
    fun initGit() {
        val dir = gitDirectory ?: return
        if (LocalGit.available() && (isLocalUrl(serverUrl) || isPhoneLocalDir(dir))) {
            viewModelScope.launch {
                gitLoading = true
                gitError = null
                val failure = runCatching {
                    withContext(Dispatchers.IO) { LocalGit.init(dir) }
                }.exceptionOrNull()
                gitLoading = false
                if (failure != null) gitError = failure.message else loadGit("working")
            }
            return
        }
        val c = client ?: return
        viewModelScope.launch {
            gitLoading = true
            gitError = null
            val failure = runCatching {
                withContext(Dispatchers.IO) { c.initVcs(dir) }
            }.exceptionOrNull()
            val conflict = (failure as? ApiException)?.code == 409 ||
                failure?.message?.contains("already", ignoreCase = true) == true
            runCatching { withContext(Dispatchers.IO) { c.reloadConfig() } }
            if (failure != null && !conflict) {
                gitLoading = false
                gitError = failure.message
                return@launch
            }
            loadGit("working")
        }
    }

    /** 手动 `git init` 之后刷新：重建 location 缓存，再读 VCS。 */
    fun reloadGit() {
        if (LocalGit.available() && (isLocalUrl(serverUrl) || isPhoneLocalDir(gitDirectory.orEmpty()))) {
            loadGit("working")
            return
        }
        val c = client ?: return
        viewModelScope.launch {
            gitLoading = true
            gitError = null
            runCatching { withContext(Dispatchers.IO) { c.reloadConfig() } }
            loadGit("working")
        }
    }

    fun closeGit() {
        gitDiagnostic = null
        gitDirectory = null
        gitSelectedFile = null
        gitError = null
        gitLoading = false
    }

    fun loadGit(mode: String = gitMode) {
        val c = client ?: return
        val dir = gitDirectory ?: return
        // 本机直接用 proot 里的 git；远端仍走 OpenCode 的 /api/vcs。
        val localGit = LocalGit.available() &&
            (isLocalUrl(serverUrl) || isPhoneLocalDir(dir))
        viewModelScope.launch {
            gitLoading = true
            gitError = null
            gitMode = mode
            if (mode == "working") gitStatus = emptyList()
            gitDiffFiles = emptyList()
            try {
                val (info, base, status, diffs) = withContext(Dispatchers.IO) {
                    if (localGit) {
                        val snap = LocalGit.snapshot(dir, mode)
                        gitDiagnostic = if (snap.info.provider.isBlank()) LocalGit.lastOutput else null
                        return@withContext Quad(snap.info, null, snap.status, snap.diff)
                    }
                    val i = runCatching { c.vcsInfo(dir) }.getOrDefault(VcsInfo())
                    val b = runCatching { c.vcsBase(dir) }.getOrNull()
                    val s = if (mode == "working") runCatching { c.vcsStatus(dir) }.getOrDefault(emptyList()) else emptyList()
                    // committed 模式在服务端是「merge-base(base)..HEAD」；传 HEAD~1 才是真正的
                    // 「上一次提交」差异。单提交仓库没有 HEAD~1，退回服务端默认基线。
                    val d = runCatching {
                        if (mode == "committed") {
                            runCatching { c.vcsDiff(dir, mode, "HEAD~1") }
                                .getOrElse { c.vcsDiff(dir, mode) }
                        } else {
                            c.vcsDiff(dir, mode)
                        }
                    }.getOrDefault(emptyList())
                    Quad(i, b, s, d)
                }
                gitInfo = info
                gitBaseLabel = base?.str("name") ?: base?.str("ref") ?: base?.str("base")
                gitStatus = status
                gitDiffFiles = diffs
                if (gitSelectedFile != null && diffs.none { it.file == gitSelectedFile }) {
                    gitSelectedFile = diffs.firstOrNull()?.file
                }
            } catch (e: Exception) {
                gitError = e.message ?: "加载 Git 信息失败"
            } finally {
                gitLoading = false
            }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun selectGitFile(file: String?) {
        gitSelectedFile = file
    }

    // ---- 终端 ---------------------------------------------------------------
    var ptys by mutableStateOf<List<PtyInfo>>(emptyList())
        private set
    var ptyActive by mutableStateOf<PtyInfo?>(null)
        private set
    var ptyOutput by mutableStateOf("")
        private set
    var ptyConnected by mutableStateOf(false)
        private set
    var ptyConnecting by mutableStateOf(false)
        private set
    var ptyError by mutableStateOf<String?>(null)
        private set
    var ptyEmulator by mutableStateOf<TerminalEmulator?>(null)
        private set
    // 终端字号（记住缩放）
    var ptyFontSize by mutableStateOf(prefs.getFloat("pty_font_size", 11f))
        private set
    private var ptySocket: WebSocket? = null
    private var ptyDecoding = false

    // 本机 Termux 终端：进程和 emulator 放在 ViewModel，旋转屏幕/切页不丢。
    var localTerminalOpen by mutableStateOf(false)
        private set
    var localTerminalEmulator by mutableStateOf<TerminalEmulator?>(null)
        private set
    var localTerminalStarting by mutableStateOf(false)
        private set
    var localTerminalError by mutableStateOf<String?>(null)
        private set
    private var localTerminalProcess: Process? = null
    private var localTerminalReader: Job? = null

    private var eventJob: Job? = null
    private var reloadJob: Job? = null
    /** 下一次消息刷新最早应该发生的时刻（0 = 没有排队的刷新）。 */
    private var reloadAt = 0L
    /** 最近一次收到 SSE 字节（含心跳）的时间；用于判断连接是否半开。 */
    private var lastEventAt = 0L
    /** App 是否在前台；后台且没有运行中的回合时暂停 SSE 省电。 */
    private var appVisible = false

    /** App 是否在前台（界面用来决定要不要做周期对账）。 */
    val inForeground: Boolean get() = appVisible
    private var sessionsJob: Job? = null
    private var connectJob: Job? = null
    private var pairingJob: Job? = null
    private var hadConnected = false
    private val mainHandler = android.os.Handler(Looper.getMainLooper())

    /** 界面内的临时状态条：重试、压缩结果等。 */
    var statusNotice by mutableStateOf<String?>(null)
        private set
    private var statusNoticeJob: Job? = null

    /**
     * 临时的网络状态（重试、重连、离线）：不画卡片、不占消息列表，
     * 只显示在运行状态行的右侧，一个回合结束后自然消失。
     */
    var networkState by mutableStateOf<String?>(null)
        private set

    fun updateNetworkState(text: String?) {
        networkState = text
    }

    fun showNotice(message: String, autoClearMs: Long = 5000) {
        statusNotice = message
        statusNoticeJob?.cancel()
        if (autoClearMs > 0) {
            statusNoticeJob = viewModelScope.launch {
                kotlinx.coroutines.delay(autoClearMs)
                if (statusNotice == message) statusNotice = null
            }
        }
    }

    fun clearNotice() {
        statusNotice = null
        statusNoticeJob?.cancel()
        statusNoticeJob = null
    }

    // =========================================================================
    // 连接
    // =========================================================================

    fun connect(
        url: String,
        pwd: String,
        remember: Boolean = true,
        fromLauncher: Boolean = false,
        kind: ConnectionKind? = null,
    ) {
        // 本机地址统一走 launcher：先启动/准备，再连；不要直接 connect 到还没起来
        // 的 127.0.0.1，避免登录页出现 “Failed to connect”。
        if (!fromLauncher && isLocalUrl(url)) {
            startLocalNow()
            return
        }
        val normalized = OcClient.normalize(url)
        connecting = true
        connectionError = null
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            try {
                val retryNotice: (Int, Int?, String) -> Unit = { attempt, code, reason ->
                    val what = when {
                        code == 429 -> "服务器限流"
                        code != null -> "服务器错误 $code"
                        else -> "网络错误"
                    }
                    // 尝试性的重试不进消息列表，只在状态行右侧显示
                    updateNetworkState("$what · 重试 $attempt/3")
                    Log.w("AppModel", "request retry $attempt/3: $reason")
                }
                val retryEnd: () -> Unit = { updateNetworkState(null) }
                var target = normalized
                var c = OcClient(target, pwd, retryNotice, retryEnd)
                val info = try {
                    withContext(Dispatchers.IO) { c.ping() } as? JsonObject
                } catch (e: Exception) {
                    // opencode serve 默认是 http://；https:// 打到纯 HTTP 端口时会报
                    // "Unable to parse TLS packet header"。只对私有地址做一次安全降级。
                    val fallback = OcClient.plainHttpFallback(target, e)
                    if (fallback == null) throw e
                    target = fallback
                    c = OcClient(target, pwd, retryNotice, retryEnd)
                    val retried = withContext(Dispatchers.IO) { c.ping() } as? JsonObject
                    Toast.makeText(
                        getApplication(),
                        "服务端是 http，已自动改用 $target",
                        Toast.LENGTH_LONG,
                    ).show()
                    retried
                }
                // 文件路径跟着服务器走：切走前保存，切回来后恢复。
                if (serverUrl != target) {
                    if (serverUrl.isNotBlank()) {
                        fsStateByServer[serverUrl] = FsState(fsRootOverride, fsDir, homeDir)
                    }
                    val saved = fsStateByServer[target]
                    fsRootOverride = saved?.root
                    fsDir = saved?.dir ?: ""
                    homeDir = saved?.home ?: ""
                    fsEntries = emptyList()
                    fsError = null
                    fsDirBySession.clear()
                    fsDrives = emptyList()
                }
                serverUrl = target
                password = pwd
                recentModel = loadRecentFor(target)
                client = c
                goLimits = null
                goActivity = null
                goUsageFetchedAt = 0L
                goUsageError = null
                serverVersion = info?.str("version") ?: ""
                runCatching { withContext(Dispatchers.IO) { c.locationRoot() } }
                    .onSuccess { homeDir = it }
                ensureDrives()
                connected = true
                connecting = false
                autoConnecting = false
                hadConnected = true
                updateNetworkState(null)
                if (remember) {
                    prefs.edit().putString("url", target).putString("password", pwd).apply()
                    // 只有真正连上才进「已保存」，避免把打错的地址留在列表里
                    rememberConnection(target, pwd, kind)
                }
                retryJob?.cancel()
                retryDelay = 5_000L
                ConnectionService.start(getApplication())
                refreshSessions()
                loadPermissions()
                loadMeta()
                startEvents()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                connecting = false
                autoConnecting = false
                connected = false
                connectionError = friendlyError(e.message ?: e.javaClass.simpleName)
                // 登录页第一次连不上就停在这里，不要一直「连接中」；
                // 只有用过一段时间后掉线才自动退避重连。
                if (hadConnected) {
                    // 远程/局域网掉线：状态行右侧显示正在重连，不弹卡片
                    updateNetworkState("连接断开 · 正在重连…")
                    scheduleReconnect()
                } else {
                    stopRetry()
                }
            }
        }
    }

    /**
     * 用户改配置 / 点取消时打断正在进行的连接。
     * 打断后停在登录页，不自动重试。
     */
    fun cancelConnect() {
        connectJob?.cancel()
        connectJob = null
        pairingJob?.cancel()
        pairingJob = null
        pairing = false
        stopRetry()
        hadConnected = false
        connecting = false
        autoConnecting = false
        connectionError = null
    }

    private fun stopRetry() {
        retryJob?.cancel()
        retryJob = null
        retryDelay = 5_000L
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        pairingJob?.cancel()
        pairingJob = null
        pairing = false
        pairingError = null
        stopRetry()
        hadConnected = false
        connecting = false
        autoConnecting = false
        ConnectionService.stop(getApplication())
        eventJob?.cancel()
        eventJob = null
        reloadJob?.cancel()
        reloadJob = null
        reloadAt = 0L
        lastEventAt = 0L
        sessionsJob?.cancel()
        detachPty()
        client = null
        connected = false
        connectionError = null
        lastError = null
        statusNotice = null
        current = null
        messages = emptyList()
        sessions = emptyList()
        allSessions = emptyList()
        openSessions = emptyList()
        caches = emptyList()
        permissions = emptyList()
        forms = emptyList()
        serverVersion = ""
    }

    fun autoConnect() {
        if (serverUrl.isBlank() || connected || connecting) return
        // 先跳过登录页：连上了就直接进主界面，连不上再退回登录页
        autoConnecting = true
        // 本机：先走 launcher（准备/启动），好了再 connect；远程：立即重连。
        if (isLocalUrl(serverUrl)) startLocalNow() else connectSmart(serverUrl, password)
    }

    /**
     * 冷启动恢复上次连接：远程服务器直接后台连，先不显示登录页；
     * 本机首次启动仍显示登录页上的启动进度。
     */
    fun resumeLastConnection(hostUrl: String?, hostPassword: String?) {
        val last = serverUrl
        when {
            last.isNotBlank() && !isLocalUrl(last) -> {
                autoConnecting = true
                connect(last, password, remember = false)
            }
            !hostUrl.isNullOrBlank() -> connect(hostUrl, hostPassword.orEmpty(), remember = false)
            else -> autoConnect()
        }
    }

    /**
     * Local URLs are not just HTTP: the component owns the process. If it is
     * installed, start it first and connect when healthy; otherwise fall back
     * to a plain HTTP connect (and show the normal error).
     */
    /** 本机模式：直接启动并连接，不弹安装/校验对话框。 */
    fun startLocalNow() {
        if (connecting) return
        val launcher = LocalRuntimeHost.launcher ?: run {
            connectionError = "当前版本没有本机模式"
            autoConnecting = false
            return
        }
        connecting = true
        connectionError = null
        launcher.start(
            { localUrl, localPwd ->
                connect(localUrl, localPwd, remember = true, fromLauncher = true)
            },
            { message ->
                connecting = false
                autoConnecting = false
                connectionError = "本机 OpenCode 启动失败：$message"
            },
        )
    }

    fun connectSmart(url: String, pwd: String, remember: Boolean = true) {
        if (isLocalUrl(url)) {
            startLocalNow()
            return
        }
        connect(url, pwd, remember)
    }

    // ---- 远程配对 -----------------------------------------------------------
    // 官方 opencode 的远程接入是「一次性配对链接 / 二维码」：链接里只有 code，
    // 兑换后服务端发一个 30 天会话令牌，令牌直接当 Basic auth 密码保存。
    // 与手动填地址+密码共用同一套 savedConnections，只是 kind = Remote。

    var pairing by mutableStateOf(false)
        private set
    var pairingError by mutableStateOf<String?>(null)
        private set

    /** 粘贴或扫码得到的配对内容：链接或 `{code,urls}` JSON。 */
    fun connectPairingLink(raw: String) {
        val link = Pairing.parse(raw)
        if (link == null) {
            pairing = false
            pairingError = "不是有效的配对链接：应为 http(s)://…/auth/connect/<code>，或二维码里的 JSON"
            return
        }
        pairingJob?.cancel()
        pairing = true
        pairingError = null
        connectionError = null
        pairingJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { Pairing.redeem(link) }
            if (!isActive) return@launch
            pairing = false
            result.onSuccess { session ->
                connect(session.url, session.token, remember = true, kind = ConnectionKind.Remote)
            }.onFailure { e ->
                pairingError = e.message ?: friendlyError(e.javaClass.simpleName)
            }
        }
    }

    fun cancelPairing() {
        pairingJob?.cancel()
        pairingJob = null
        pairing = false
    }

    fun clearPairingError() {
        pairingError = null
    }

    fun clearError() {
        lastError = null
    }

    fun updateSendMode(mode: String) {
        sendMode = mode
        prefs.edit().putString("send_mode", mode).apply()
    }

    /** 从聊天里请求切到某个主 tab（0 会话 / 1 文件 / 2 终端 / 3 设置）。 */
    var requestedTab by mutableStateOf<Int?>(null)
        private set

    fun requestTab(tab: Int) {
        requestedTab = tab
    }

    fun clearTabRequest() {
        requestedTab = null
    }

    fun updateDetailLevel(level: String) {
        detailLevel = level
        prefs.edit().putString("detail_level", level).apply()
    }

    fun updateSessionsGroupByFolder(grouped: Boolean) {
        sessionsGroupByFolder = grouped
        prefs.edit().putBoolean("sessions_group_by_folder", grouped).apply()
    }

    fun updateTabletMode(enabled: Boolean) {
        tabletMode = enabled
        prefs.edit().putBoolean("tablet_mode", enabled).apply()
    }

    fun updateSidebarCollapsed(collapsed: Boolean) {
        sidebarCollapsed = collapsed
        prefs.edit().putBoolean("sidebar_collapsed", collapsed).apply()
    }

    fun updateBubblePosition(position: String) {
        bubblePosition = if (position == "top") "top" else "bottom"
        prefs.edit().putString("bubble_position", bubblePosition).apply()
    }

    fun updateThemeMode(mode: String) {
        themeMode = mode
        prefs.edit().putString("theme_mode", mode).apply()
    }

    /** 选色盘应用：保存自定义颜色并切到 custom。 */
    fun updateThemeCustomColor(argb: Long) {
        themeCustomColor = argb
        themeMode = "custom"
        prefs.edit()
            .putLong("theme_custom_color", argb)
            .putString("theme_mode", "custom")
            .apply()
    }

    fun updateAppearance(mode: String) {
        appearance = mode
        prefs.edit().putString("appearance", mode).apply()
    }

    fun useRecentModel(ref: ModelRef) = rememberRecentModel(ref)

    /** 输入框草稿：按会话持久化，退出聊天/杀进程后仍在。 */
    fun draft(sessionID: String): String =
        if (sessionID.isBlank()) "" else prefs.getString("draft_$sessionID", "").orEmpty()

    fun saveDraft(sessionID: String, text: String) {
        if (sessionID.isBlank()) return
        if (text.isEmpty()) prefs.edit().remove("draft_$sessionID").apply()
        else prefs.edit().putString("draft_$sessionID", text).apply()
    }

    fun rememberRecentModel(ref: ModelRef) {
        recentModel = ref
        val key = serverUrl.ifBlank { "global" }
        prefs.edit()
            .putString("recent_model_id", ref.id)
            .putString("recent_model_provider", ref.providerID)
            .putString("recent_model_variant", ref.variant ?: "")
            .putString("recent_model_id@$key", ref.id)
            .putString("recent_model_provider@$key", ref.providerID)
            .putString("recent_model_variant@$key", ref.variant ?: "")
            .apply()
    }

    /** 最近模型按服务器隔离，切到本机不会沿用远程的模型。 */
    private fun loadRecentFor(url: String): ModelRef? {
        val key = url.ifBlank { "global" }
        val id = prefs.getString("recent_model_id@$key", "") ?: ""
        val provider = prefs.getString("recent_model_provider@$key", "") ?: ""
        val variant = prefs.getString("recent_model_variant@$key", "")?.takeIf { it.isNotBlank() }
        return if (id.isBlank() || provider.isBlank()) null else ModelRef(id, provider, variant)
    }

    /**
     * 新会话的兜底：最近使用 > 免费的第一个 > 服务器默认。
     * 只有“最近使用”是前端记忆，其余都来自服务器当前状态。
     */
    fun fallbackModel(): ModelRef? {
        val recent = recentModel?.takeIf { ref ->
            models.any {
                it.str("id") == ref.id && it.str("providerID") == ref.providerID
            }
        }
        return recent ?: firstFreeModel() ?: serverDefaultModel
    }

    fun firstFreeModel(): ModelRef? {
        val free = models.firstOrNull { o ->
            val id = o.str("id") ?: return@firstOrNull false
            val provider = o.str("providerID") ?: return@firstOrNull false
            modelGroupById["$provider/$id"] == 0
        } ?: models.firstOrNull() ?: return null
        val id = free.str("id") ?: return null
        val provider = free.str("providerID") ?: return null
        return ModelRef(id, provider)
    }

    fun updateServerDefaultModel(model: ModelRef?) {
        if (model == null) return
        val c = client
        if (c == null) {
            Toast.makeText(getApplication(), "还没有连接服务器", Toast.LENGTH_LONG).show()
            return
        }
        viewModelScope.launch {
            val ok = try {
                withContext(Dispatchers.IO) { c.setDefaultModel(model) }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
                false
            }
            if (ok) {
                serverDefaultModel = model
                Toast.makeText(getApplication(), "已更新服务器默认模型", Toast.LENGTH_SHORT).show()
                loadMeta()
                return@launch
            }
            // 服务端没开放 experimental fs.write 时，本机可以直接写配置文件。
            val writer = ServerModelHost.writer
            if (isLocalServer() && writer != null) {
                writer.setDefaultModel(model.providerID, model.id, model.variant,
                    object : ServerModelWriter.Callback {
                        override fun onResult(ok: Boolean, message: String) {
                            Toast.makeText(
                                getApplication(),
                                message,
                                if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                            ).show()
                            if (ok) {
                                serverDefaultModel = model
                                viewModelScope.launch {
                                    delay(2500)
                                    if (!connected && serverUrl.isNotBlank()) {
                                        connect(serverUrl, password)
                                    }
                                }
                            }
                        }
                    })
            } else {
                Toast.makeText(
                    getApplication(),
                    "服务器没有开放配置写入 API；远程端请在服务器修改",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    fun loadIntegrations() {
        val c = client ?: return
        viewModelScope.launch {
            val prev = integrations
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    c.integrations().mapNotNull { o ->
                        val id = o.str("id") ?: return@mapNotNull null
                        val methods = (o["methods"] as? JsonArray)?.mapNotNull { raw ->
                            val m = raw as? JsonObject ?: return@mapNotNull null
                            val type = m.str("type") ?: return@mapNotNull null
                            val envs = (m["names"] as? JsonArray)?.mapNotNull {
                                (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() }
                            } ?: emptyList()
                            IntegrationMethod(
                                id = m.str("id") ?: "",
                                type = type,
                                label = m.str("label") ?: type,
                                envNames = envs,
                            )
                        } ?: emptyList()
                        val conns = (o["connections"] as? JsonArray) ?: JsonArray(emptyList())
                        val credentialIDs = conns.mapNotNull { raw ->
                            val c = raw as? JsonObject ?: return@mapNotNull null
                            if (c.str("type") == "credential") c.str("id") else null
                        }
                        IntegrationInfo(
                            id = id,
                            name = o.str("name") ?: id,
                            connections = conns.size,
                            methods = methods,
                            credentialIDs = credentialIDs,
                        )
                    }
                }
            }
            loaded.onSuccess { integrations = it }
                .onFailure { e ->
                    if (prev.isEmpty()) {
                        Toast.makeText(
                            getApplication(),
                            "读取 Provider 失败：${e.message ?: e.javaClass.simpleName}",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
        }
    }

    fun connectIntegrationKey(info: IntegrationInfo, key: String, label: String? = null) {
        val c = client ?: return
        integrationBusy = info.id
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { c.connectIntegrationKey(info.id, key, label) }
            }
            integrationBusy = null
            val ok = result.isSuccess
            val err = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            Toast.makeText(
                getApplication(),
                if (ok) "${info.name} 已连接" else "连接失败：${err ?: "请检查 API key"}",
                if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
            if (ok) {
                loadIntegrations()
                loadMeta()
            }
        }
    }

    fun disconnectIntegration(info: IntegrationInfo) {
        val c = client ?: return
        integrationBusy = info.id
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    if (info.credentialIDs.isEmpty()) return@withContext false
                    info.credentialIDs.forEach { cred -> c.deleteCredential(cred) }
                    true
                }
            }
            integrationBusy = null
            val ok = result.getOrDefault(false)
            val err = result.exceptionOrNull()?.message
            Toast.makeText(
                getApplication(),
                if (ok) "${info.name} 已断开" else "断开失败：${err ?: "未知错误"}",
                if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
            if (ok) {
                loadIntegrations()
                loadMeta()
            }
        }
    }

    fun startOAuthConnect(
        info: IntegrationInfo,
        method: IntegrationMethod,
        onAttempt: (JsonObject?) -> Unit,
    ) {
        val c = client ?: return
        integrationBusy = info.id
        viewModelScope.launch {
            val attempt = runCatching {
                withContext(Dispatchers.IO) { c.startOAuth(info.id, method.id) }
            }.getOrNull()
            integrationBusy = null
            onAttempt(attempt)
        }
    }

    fun pollOAuth(
        info: IntegrationInfo,
        attemptID: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        val c = client ?: return
        viewModelScope.launch {
            repeat(120) {
                delay(1000)
                val status = runCatching {
                    withContext(Dispatchers.IO) { c.oauthStatus(info.id, attemptID) }
                }.getOrNull()
                when (status?.str("status")) {
                    "complete" -> {
                        loadIntegrations()
                        loadMeta()
                        onResult(true, "已连接")
                        return@launch
                    }
                    "failed" -> {
                        onResult(false, status.str("message") ?: "授权失败")
                        return@launch
                    }
                    "expired" -> {
                        onResult(false, "授权已过期")
                        return@launch
                    }
                }
            }
            onResult(false, "授权超时")
        }
    }

    fun completeOAuth(info: IntegrationInfo, attemptID: String, code: String) {
        val c = client ?: return
        viewModelScope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) { c.completeOAuth(info.id, attemptID, code) }
            }.isSuccess
            Toast.makeText(
                getApplication(),
                if (ok) "授权已提交" else "授权提交失败",
                if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
            if (ok) {
                loadIntegrations()
                loadMeta()
            }
        }
    }

    fun cancelOAuth(info: IntegrationInfo, attemptID: String) {
        val c = client ?: return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { c.cancelOAuth(info.id, attemptID) } }
        }
    }

    fun applyShare(text: String?, image: Attachment?) {
        if (!text.isNullOrBlank()) pendingDraft = text
        if (image != null) pendingAttachment = image
    }
    fun consumeDraft(): Pair<String?, Attachment?> {
        val result = pendingDraft to pendingAttachment
        pendingDraft = null
        pendingAttachment = null
        return result
    }

    fun checkUpdate() {
        if (checkingUpdate) return
        checkingUpdate = true
        updateMessage = "检查中…"
        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) { UpdateClient.latest() }
                if (info == null) {
                    updateMessage = "没有找到 Release"
                } else {
                    updateInfo = info
                    updateMessage = if (UpdateClient.isNewer(appVersion, info.tag)) {
                        "发现新版本 ${info.tag}"
                    } else {
                        "已是最新版本 v$appVersion"
                    }
                }
            } catch (e: Exception) {
                updateMessage = "检查失败：" + friendlyError(e.message)
            } finally {
                checkingUpdate = false
            }
        }
    }

    fun downloadUpdate() {
        val info = updateInfo ?: return
        val url = info.apkUrl
        if (url == null) {
            updateMessage = "这个版本没有 APK 附件"
            return
        }
        if (downloadingUpdate) return
        downloadingUpdate = true
        updateProgress = 0
        viewModelScope.launch {
            try {
                val dir = java.io.File(getApplication<Application>().cacheDir, "update").apply { mkdirs() }
                val dest = java.io.File(dir, "androc-${info.tag.removePrefix("v")}.apk")
                withContext(Dispatchers.IO) {
                    UpdateClient.download(url, dest) { p -> updateProgress = p }
                }
                installApk(dest)
                updateMessage = "已下载，交给系统安装"
            } catch (e: Exception) {
                updateMessage = "下载失败：" + (e.message ?: "")
            } finally {
                downloadingUpdate = false
            }
        }
    }

    private fun installApk(file: java.io.File) {
        val ctx = getApplication<Application>()
        val uri = androidx.core.content.FileProvider.getUriForFile(
            ctx,
            ctx.packageName + ".fileprovider",
            file,
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    // ---- 自动重连（退避，避免频繁打服务端） --------------------------------
    private var retryJob: Job? = null
    private var retryDelay = 5_000L

    private fun scheduleReconnect() {
        if (!hadConnected) return
        if (retryJob?.isActive == true) return
        if (serverUrl.isBlank()) return
        val delayMs = retryDelay
        retryDelay = (retryDelay * 2).coerceAtMost(60_000L)
        retryJob = viewModelScope.launch {
            delay(delayMs)
            if (hadConnected && !connected && !connecting && serverUrl.isNotBlank()) {
                if (isLocalUrl(serverUrl)) startLocalNow() else connect(serverUrl, password)
            }
        }
    }

    /** 手动重连：立即尝试，不等待退避。 */
    fun retryNow() {
        retryJob?.cancel()
        retryDelay = 5_000L
        if (serverUrl.isBlank()) return
        if (isLocalUrl(serverUrl)) startLocalNow() else connect(serverUrl, password)
    }

    /** 回到前台时调用：只在已经连过、掉线的情况下补一次；登录页上连不上就不重试。 */
    fun retryIfNeeded() {
        if (hadConnected && !connected && !connecting && serverUrl.isNotBlank()) retryNow()
    }

    /**
     * 确保前台保活服务在跑。Androc 在 Activity.onCreate 里就会自动连接，
     * 此时应用还不算可见，`startForegroundService` 可能被系统拒绝（异常被吞掉），
     * 退到后台后 SSE 就断了。回到前台再补一次，失败也无副作用。
     */
    fun ensureKeepAlive() {
        if (connected) ConnectionService.start(getApplication())
    }

    /**
     * 和服务端对账：当前会话如果已经不在运行中，就清掉「运行中」状态并补拉一次。
     * SSE 漏事件（半开、重连、NAT 超时）时靠它自愈，不用退出会话再进。
     */
    fun reconcileActiveState() {
        if (!connected) return
        val c = client ?: return
        val cur = current ?: return
        viewModelScope.launch {
            val active = withContext(Dispatchers.IO) {
                runCatching { c.activeSessionIds() }.getOrNull()
            } ?: return@launch
            applyActiveIds(active)
            if (cur.id == current?.id && cur.id !in active && sending) {
                sending = false
                liveReasoningActive = false
                statusLine = ""
                scheduleReload(immediate = true)
            }
            // 即使不是 sending，也补一次：可能刚好错过了最后一条消息
            if (cur.id == current?.id && cur.id !in active) scheduleReload()
        }
    }

    /**
     * 从后台 / 锁屏回到前台：SSE 可能已经断了一段时间，界面上的「正在思考 / 第 N 步」
     * 是旧事件攒出来的，会和服务端实际状态对不上。这里强制同步一次运行状态和最新消息。
     */
    fun refreshOnResume() {
        if (!connected) {
            retryIfNeeded()
            return
        }
        val c = client ?: return
        refreshSessions()
        viewModelScope.launch {
            val active = withContext(Dispatchers.IO) {
                runCatching { c.activeSessionIds() }.getOrNull()
            }
            if (active != null) {
                applyActiveIds(active)
                val cur = current
                if (cur != null && cur.id !in active) {
                    sending = false
                    liveText = ""
                    liveReasoning = ""
                    statusLine = ""
                }
            }
            loadMessages(silent = true)
            loadInbox()
            refreshShells(current?.directory)
            loadGoal()
            loadMeta(current?.directory)
        }
    }

    // =========================================================================
    // 会话
    // =========================================================================

    /** 按 id 找会话（含子代理会话）。 */
    fun sessionById(id: String): SessionInfo? = allSessions.firstOrNull { it.id == id }

    /**
     * task/subagent 卡片对应的子会话：优先用工具输出里的会话 id，其次用父会话 + 标题（= description）匹配。
     */
    fun subagentSession(part: com.a2heng.androc.ui.data.Part.Tool, parentID: String): SessionInfo? {
        if (parentID.isBlank()) return null
        val idPattern = Regex("ses_[A-Za-z0-9]{8,}")
        val byId = (idPattern.find(part.output)?.value ?: idPattern.find(part.input)?.value)
        if (byId != null) allSessions.firstOrNull { it.id == byId }?.let { return it }
        val desc = part.input.trim()
        val kids = allSessions.filter { it.parentID == parentID }
        if (kids.isEmpty()) return null
        if (desc.isBlank()) return kids.maxByOrNull { it.updated }
        return kids.firstOrNull { it.title.trim() == desc }
            ?: kids.firstOrNull { it.title.trim().startsWith(desc.take(12)) && desc.take(12).isNotBlank() }
            ?: kids.maxByOrNull { it.updated }
    }

    /** 只读拉取某个会话的消息（子代理查看页用），按时间正序。 */
    suspend fun sessionMessages(sessionID: String): List<Msg> {
        val c = client ?: return emptyList()
        return try {
            val list = withContext(Dispatchers.IO) { c.allMessages(sessionID, pageSize = 200) }
            collapseMessages(list).asReversed()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun refreshSessions() {
        val c = client ?: return
        if (sessionsJob?.isActive == true) return
        sessionsJob = viewModelScope.launch {
            sessionsLoading = true
            try {
                val (list, active) = withContext(Dispatchers.IO) {
                    c.sessionList() to c.activeSessionIds()
                }
                val all = list.sortedByDescending { it.updated }.map { fresh ->
                    val old = allSessions.firstOrNull { it.id == fresh.id }
                    if (fresh.model == null && old?.model != null) fresh.copy(model = old.model) else fresh
                }
                allSessions = all
                // 子代理会话不出现在会话列表里（它们从 task 卡里点开看）
                val nextSessions = all.filter { it.parentID.isBlank() }
                sessionsByServer[serverUrl] = nextSessions
                if (nextSessions != sessions) sessions = nextSessions
                applyActiveIds(active)
                current?.let { cur ->
                    sessions.firstOrNull { it.id == cur.id }?.let { fresh ->
                        current = if (fresh.model == null && cur.model != null) fresh.copy(model = cur.model) else fresh
                    }
                }
                openSessions = openSessions.map { old ->
                    sessions.firstOrNull { it.id == old.id } ?: old
                }
                restoreOpenSessions()
                // 请求成功说明连接是好的：清掉之前瞬时失败留下的陈旧连接错误
                if (connectionError != null) connectionError = null
            } catch (e: Exception) {
                // 只在真的连不上时记连接错误；还连着的时候只是单次请求失败，不要提示「断开」
                if (!connected) connectionError = friendlyError(e.message)
                else lastError = friendlyError(e.message)
            } finally {
                sessionsLoading = false
            }
        }
    }

    private val fsDirBySession = mutableMapOf<String, String>()
    private data class FsState(val root: String?, val dir: String, val home: String)
    private val fsStateByServer = mutableMapOf<String, FsState>()

    /** 最新 ChatActivity 的令牌；旧 Activity 晚销毁时不能清掉新页面。 */
    var activeChatToken: String? = null

    fun openSession(session: SessionInfo, force: Boolean = false) {
        // 已经在当前会话里再点一次列表：不要重新打开、重新拉消息（右侧会闪）。
        // ChatActivity 重开同一个会话时 force=true，必须重新装载，否则旧页被清空后是空白。
        if (!force && current?.id == session.id) return
        current?.let { prev ->
            if (prev.id != session.id) {
                saveMessageCache(prev.id)
                if (fsDir.isNotBlank()) fsDirBySession[prev.id] = fsDir
            }
        }
        current = session
        // 每个会话保留自己的文件浏览路径，新会话从空路径开始。
        fsDir = fsDirBySession[session.id] ?: ""
        openSessions = (listOf(session) + openSessions.filterNot { it.id == session.id }).take(20)
        persistOpenSessions()
        val cached = sessionMessageCache[session.id]
        messages = applyRevertBoundary(cached?.messages ?: emptyList(), session.revertMessageID)
        olderCursor = cached?.cursor
        hasOlderMessages = olderCursor != null
        loadingOlderMessages = false
        liveText = ""
        liveReasoning = ""
        sending = isActive(session.id)
        queue = emptyList()
        goal = null
        lastError = null
        // 有缓存就先显示，再静默刷新最新一页（只拉最新 40 条）
        loadMessages(silent = cached != null)
        // 让首帧先渲染（消息壳），再拉表单和队列，避免一次挤在同一帧。
        viewModelScope.launch {
            delay(120)
            if (current?.id == session.id) {
                loadForms(session.id)
                loadInbox()
                loadGoal(session.id, session.directory)
                // 已结束且不是运行中：把这次 idle 标记为已查看
                if (!session.busy && session.idleAt > 0) {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            client?.markViewed(session.id, session.idleAt)
                        }
                    }
                }
            }
        }
    }

    fun closeSession() {
        saveMessageCache(current?.id)
        current = null
        messages = emptyList()
        olderCursor = null
        hasOlderMessages = false
        loadingOlderMessages = false
        liveText = ""
        liveReasoning = ""
        forms = emptyList()
        goal = null
    }

    private fun saveMessageCache(id: String?) {
        if (id.isNullOrBlank()) return
        sessionMessageCache[id] = CachedMessages(messages, olderCursor)
        if (sessionMessageCache.size > 8) {
            val victim = sessionMessageCache.keys.firstOrNull { it != current?.id } ?: return
            sessionMessageCache.remove(victim)
        }
    }

    /** 关闭「打开的会话」里的一个：如果是当前会话，就切到下一个，没有就回到列表。 */
    fun closeOpenSession(id: String) {
        openSessions = openSessions.filterNot { it.id == id }
        persistOpenSessions()
        if (current?.id == id) {
            val next = openSessions.firstOrNull()
            if (next != null) openSession(next) else closeSession()
        }
    }

    /** 退出多会话切换状态：全部关掉，回到会话列表。 */
    fun closeAllOpenSessions() {
        openSessions = emptyList()
        persistOpenSessions()
        closeSession()
    }

    /** 消息拉取代际：并发请求时只接受最新一次的结果，旧响应不能覆盖新内容。 */
    private var messagesLoadGen = 0
    /** 哪一代请求负责关掉「加载中」的转圈（silent 请求不管这个状态）。 */
    private var messagesLoadingGen = 0

    fun loadMessages(silent: Boolean = false) {
        val c = client ?: return
        val s = current ?: return
        val gen = ++messagesLoadGen
        viewModelScope.launch {
            if (!silent) {
                messagesLoading = true
                messagesLoadingGen = gen
            }
            try {
                // 只拉最新一页（官方前端也是 20~40 条一页），再按 id 合并，
                // 不会因为一次工具事件就重拉整个会话。
                val page = withContext(Dispatchers.IO) {
                    c.messagesPage(s.id, limit = 40, order = "desc")
                }
                // 会话切走了，或者已经有更新的一次请求：这次的结果作废
                if (current?.id != s.id || gen != messagesLoadGen) return@launch
                val fresh = collapseMessages(page.messages).asReversed()
                // 原地替换同 id 的消息，新消息追加到末尾；错误卡片保持在原来的位置。
                val byId = fresh.associateBy { it.id }
                val existing = messages.map { byId[it.id] ?: it }
                val known = messages.map { it.id }.toHashSet()
                val added = fresh.filterNot { it.id in known }
                val merged = existing + added
                val rendered = applyRevertBoundary(merged, current?.revertMessageID)
                // 只有「当前这一步」的 assistant 消息已经带上了思考/正文，才清掉流式内容；
                // 用消息时间 >= 流式开始时间判断，避免拿上一步的消息误清，造成卡片消失/闪动。
                // 只认「当前流式步骤」的那条 assistant 消息，避免拿上一步的消息误清/误留
                val liveMsg = if (liveAssistantID.isNotBlank())
                    rendered.lastOrNull { it.isAssistant && it.id == liveAssistantID }
                else
                    rendered.lastOrNull { it.isAssistant }
                val hasReasoningPart = liveMsg?.parts?.any { it is Part.Reasoning && it.text.isNotBlank() } == true
                val hasTextPart = liveMsg?.parts?.any { it is Part.Text && it.text.isNotBlank() } == true ||
                    (liveMsg?.text?.isNotBlank() == true)
                val reasoningSettled = liveReasoning.isBlank() || hasReasoningPart
                val textSettled = liveText.isBlank() || hasTextPart
                // 消息与流式内容放在**同一个快照**里提交：否则中间会有一帧同时存在两张卡片，
                // 下一帧流式卡片消失，看起来就是「卡片活了又死、上下间隙忽大忽小」。
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    messages = rendered
                    if (reasoningSettled) liveReasoning = ""
                    if (textSettled) liveText = ""
                }
                autoBackgroundIfPending()
                if (olderCursor == null || merged.size == fresh.size) {
                    olderCursor = page.next
                }
                hasOlderMessages = olderCursor != null
                // 服务端没给会话存 model 时，从最后一条 assistant 消息里回填，
                // 这样标题胶囊和会话列表的模型前缀都能显示出来。
                if (current?.model == null) {
                    merged.lastOrNull { it.isAssistant && it.model != null }?.model?.let { m ->
                        current?.let { cur ->
                            current = cur.copy(model = m)
                            sessions = sessions.map { if (it.id == cur.id) it.copy(model = m) else it }
                            openSessions = openSessions.map { if (it.id == cur.id) it.copy(model = m) else it }
                        }
                    }
                }
            } catch (e: Exception) {
                if (!silent) lastError = friendlyError(e.message)
            } finally {
                // 只有真正负责转圈的那次请求才能关掉它（避免旧请求把新请求的转圈关掉、
                // 也避免非 silent 请求被更新的 silent 请求顶掉后转圈永远不消失）
                if (gen == messagesLoadingGen) messagesLoading = false
            }
        }
    }

    /** 服务端不会替客户端隐藏已回退的消息：从回退边界（含）开始全部不显示。 */
    private fun applyRevertBoundary(list: List<Msg>, boundary: String?): List<Msg> {
        if (boundary.isNullOrBlank()) return list
        val index = list.indexOfFirst { it.id == boundary }
        return if (index < 0) list else list.subList(0, index).toList()
    }

    /** 往更早翻一页（滚动到消息列表顶部时调用）。 */
    fun loadOlderMessages() {
        if (loadingOlderMessages || !hasOlderMessages) return
        val c = client ?: return
        val s = current ?: return
        val cursor = olderCursor ?: return
        loadingOlderMessages = true
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    c.messagesPage(s.id, limit = 40, cursor = cursor)
                }
                if (current?.id != s.id) return@launch
                val incoming = collapseMessages(page.messages).asReversed()
                if (incoming.isEmpty()) {
                    olderCursor = null
                    hasOlderMessages = false
                    return@launch
                }
                val ids = messages.map { it.id }.toHashSet()
                messages = incoming.filterNot { it.id in ids } + messages
                olderCursor = page.next
                hasOlderMessages = page.next != null
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            } finally {
                loadingOlderMessages = false
            }
        }
    }

    private fun collapseMessages(list: List<Msg>): List<Msg> {
        // 服务端返回的列表本身是权威顺序（desc），这里只做过滤，不再按 created 重排：
        // 队列消息的 created 可能是入队时间，按时间排会把上一轮的工具挤到它后面，造成闪烁。
        return list.filter {
            when {
                it.isUser -> true
                it.isAssistant -> it.parts.isNotEmpty() || it.text.isNotBlank() || it.error != null
                it.isCompaction -> it.text.isNotBlank() || it.error != null
                it.isError -> true
                else -> false
            }
        }
    }

    private fun appendErrorMessage(sessionID: String, message: String) {
        if (current?.id != sessionID) return
        val text = localizeError(message)
        val lastUser = messages.indexOfLast { it.isUser }
        val lastAssistant = messages.indexOfLast { it.isAssistant }
        // 错误属于“这句话”：如果已经有回复，插在回复之前；否则接在这句话后面。
        val insertAt = when {
            lastUser < 0 -> messages.size
            lastAssistant > lastUser -> lastUser + 1
            else -> messages.size
        }
        val neighbour = messages.getOrNull(insertAt)
        if (neighbour?.isError == true && neighbour.error == text) return
        val err = Msg(
            id = "err_${System.currentTimeMillis()}_${messages.size}",
            role = "error",
            created = System.currentTimeMillis(),
            error = text,
        )
        val copy = messages.toMutableList()
        copy.add(insertAt.coerceIn(0, copy.size), err)
        messages = copy
    }

    /** 本轮最终成功时，清掉过程中记录的临时错误（重试后成功就不该再显示）。 */
    private fun clearTurnErrors() {
        val lastUser = messages.indexOfLast { it.isUser }
        if (lastUser < 0) return
        messages = messages.filterIndexed { idx, m -> !(idx > lastUser && m.isError) }
    }

    fun sendPrompt(text: String, attachments: List<Attachment> = emptyList()) {
        val c = client ?: return
        val s = current ?: return
        if (text.isBlank() && attachments.isEmpty()) return
        val busy = isActive(s.id)
        val mode = if (!busy) "direct" else sendMode
        lastError = null
        if (mode != "queue" && mode != "steer") {
            sending = true
            liveText = ""
            liveReasoning = ""
            liveAssistantID = ""
            liveReasoningActive = false
        }
        val bodyText = text.ifBlank { if (attachments.isNotEmpty()) "请看这张图片" else "" }
        viewModelScope.launch {
            try {
                // 有暂存回退时，发送新消息 = 确认回退（和官方 UI 一致）
                if (s.revertMessageID.isNotBlank()) {
                    withContext(Dispatchers.IO) { runCatching { c.commitRevert(s.id) } }
                    current = current?.copy(revertMessageID = "")
                }
                when (mode) {
                    "queue" -> {
                        // 排队 / 引导都不改动 statusLine：用户已经知道消息进了队列，
                        // 覆盖掉正在思考 / 正在使用工具的真实状态只会更乱。
                        withContext(Dispatchers.IO) { c.prompt(s.id, bodyText, "queue", attachments) }
                        delay(300)
                        loadInbox()
                    }
                    "steer" -> {
                        withContext(Dispatchers.IO) { c.prompt(s.id, bodyText, "steer", attachments) }
                    }
                    "interrupt" -> {
                        withContext(Dispatchers.IO) {
                            c.interrupt(s.id)
                            delay(300)
                            c.prompt(s.id, bodyText, null, attachments)
                        }
                    }
                    else -> {
                        withContext(Dispatchers.IO) { c.prompt(s.id, bodyText, null, attachments) }
                        delay(350)
                        loadMessages(silent = true)
                    }
                }
                refreshSessions()
            } catch (e: Exception) {
                appendErrorMessage(s.id, e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
                if (mode != "queue" && mode != "steer") sending = false
            }
        }
    }

    fun runCommand(name: String, text: String, attachments: List<Attachment> = emptyList()) {
        val c = client ?: return
        val s = current ?: return
        val busy = isActive(s.id)
        val mode = if (!busy) "direct" else sendMode
        lastError = null
        if (mode != "queue" && mode != "steer") {
            sending = true
            liveText = ""
            liveReasoning = ""
            liveAssistantID = ""
            liveReasoningActive = false
        }
        viewModelScope.launch {
            try {
                if (s.revertMessageID.isNotBlank()) {
                    withContext(Dispatchers.IO) { runCatching { c.commitRevert(s.id) } }
                    current = current?.copy(revertMessageID = "")
                }
                when (mode) {
                    "queue" -> {
                        withContext(Dispatchers.IO) { c.runCommand(s.id, name, text, "queue", attachments) }
                        delay(300)
                        loadInbox()
                    }
                    "steer" -> {
                        withContext(Dispatchers.IO) { c.runCommand(s.id, name, text, "steer", attachments) }
                    }
                    "interrupt" -> {
                        withContext(Dispatchers.IO) {
                            c.interrupt(s.id)
                            delay(300)
                            c.runCommand(s.id, name, text, null, attachments)
                        }
                    }
                    else -> {
                        withContext(Dispatchers.IO) { c.runCommand(s.id, name, text, null, attachments) }
                        delay(350)
                        loadMessages(silent = true)
                    }
                }
                refreshSessions()
            } catch (e: Exception) {
                appendErrorMessage(s.id, e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
                if (mode != "queue" && mode != "steer") sending = false
            }
        }
    }

    fun loadInbox() {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { c.inbox(s.id) }
                queue = list.filter { it.str("type") == "user" }.map {
                    Queued(
                        id = it.str("id") ?: "",
                        text = it.obj("payload")?.str("text") ?: "",
                        delivery = it.str("delivery") ?: "queue",
                    )
                }
                autoBackgroundIfPending()
            } catch (_: Exception) {
            }
        }
    }

    fun cancelQueued(id: String) {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.cancelInbox(s.id, id) }
                queue = queue.filterNot { it.id == id }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /** 撤回排队消息：取消服务端队列项，成功后再把原文还给输入框。 */
    fun withdrawQueued(id: String, onDone: (String) -> Unit) {
        val c = client ?: return
        val s = current ?: return
        val item = queue.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.cancelInbox(s.id, id) }
                queue = queue.filterNot { it.id == id }
                onDone(item.text)
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /**
     * opencode 的 revert：长按已发出的用户消息时使用。
     * files=true 连文件改动一起还原；false 只回退对话。
     */
    /**
     * 回退（暂存，不提交）：和官方 UI 一样，先把边界 stage 到服务端，消息在界面上隐藏，
     * 输入框回填这条消息；发送新消息时才 commit（永久删除），在那之前可以“撤销回退”。
     */
    fun revertTo(messageID: String, files: Boolean, text: String = "") {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    // 正在跑的时候 stage 会失败；先停一下（官方也是 interrupt + wait）
                    runCatching { c.interrupt(s.id) }
                    c.stageRevert(s.id, messageID, files)
                }
                queue = emptyList()
                liveText = ""
                liveReasoning = ""
                // 立即本地截断，列表里不再看到回退点之后的内容
                messages = messages.takeWhile { it.id != messageID }
                current = current?.copy(revertMessageID = messageID)
                sessions = sessions.map { if (it.id == s.id) it.copy(revertMessageID = messageID) else it }
                if (text.isNotBlank()) pendingDraft = text
                loadMessages(silent = true)
                refreshSessions()
            } catch (e: Exception) {
                lastError = "回退失败：" + (e.message ?: "")
            }
        }
    }

    /** 撤销回退：清掉暂存边界，消息重新出现（文件如果 stage 时还原过，也会一起恢复）。 */
    fun clearRevert() {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.clearRevert(s.id) }
                current = current?.copy(revertMessageID = "")
                sessions = sessions.map { if (it.id == s.id) it.copy(revertMessageID = "") else it }
                loadMessages(silent = true)
                refreshSessions()
            } catch (e: Exception) {
                lastError = "撤销回退失败：" + (e.message ?: "")
            }
        }
    }

    /** 提交暂存回退：永久删除边界之后的消息。官方在发送新消息时自动做这一步。 */
    fun commitRevert() {
        val c = client ?: return
        val s = current ?: return
        if (s.revertMessageID.isBlank()) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.commitRevert(s.id) }
                current = current?.copy(revertMessageID = "")
                sessions = sessions.map { if (it.id == s.id) it.copy(revertMessageID = "") else it }
                loadMessages(silent = true)
                refreshSessions()
            } catch (e: Exception) {
                lastError = "提交回退失败：" + (e.message ?: "")
            }
        }
    }

    fun interrupt() {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.interrupt(s.id) }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun createSession(directory: String? = null, onCreated: ((SessionInfo) -> Unit)? = null) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                val dir = expandSessionDir(directory)
                    ?: expandSessionDir(current?.directory)
                    ?: expandSessionDir(sessions.firstOrNull()?.directory)
                var s = withContext(Dispatchers.IO) { c.createSession(dir) }
                // 新会话优先用前端“最近使用”，再退到免费的第一个，最后才是服务器默认。
                if (s != null && s.model == null) {
                    val chosen = fallbackModel()
                    if (chosen != null) {
                        runCatching {
                            withContext(Dispatchers.IO) { c.setModel(s.id, chosen) }
                        }
                        val fresh = withContext(Dispatchers.IO) {
                            runCatching { c.session(s.id) }.getOrNull()
                        }
                        s = fresh ?: s.copy(model = chosen)
                    }
                }
                // 设置里选过的新会话模式，建会话时一次性带上。
                if (s != null && defaultAgent.isNotBlank() && s.agent.isBlank()) {
                    runCatching {
                        withContext(Dispatchers.IO) { c.setAgent(s.id, defaultAgent) }
                    }
                    s = s.copy(agent = defaultAgent)
                }
                refreshSessions()
                if (s != null) {
                    openSession(s)
                    onCreated?.invoke(s)
                }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /** 新建会话对话框里浏览目录用，不影响「文件」页签的状态。 */
    suspend fun browseDirs(path: String?): Pair<String, List<FsEntry>> {
        val c = client ?: return "" to emptyList()
        return withContext(Dispatchers.IO) { c.listDir(absoluteFsPath(path) ?: "") }
    }

    /** 在指定目录下新建文件夹（走服务端的 shell，随后让对话框自己刷新）。 */
    fun createFolder(parent: String, name: String, onDone: () -> Unit) {
        val c = client ?: return
        val base = expandUserPath(parent) ?: parent
        val target = base.trimEnd('/') + "/" + name.trim().trim('/')
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    c.runShell("mkdir -p -- " + shellQuote(target), base)
                }
                delay(400)
                onDone()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    private fun shellQuote(s: String) = "'" + s.replace("'", "'\\''") + "'"

    /** 重命名文件或文件夹（和新建文件夹一样走服务端 shell）。 */
    fun renamePath(path: String, newName: String, onDone: () -> Unit) {
        val c = client ?: return
        val clean = newName.trim().trim('/')
        if (clean.isEmpty()) return
        val oldAbs = expandUserPath(path) ?: path
        val parent = oldAbs.trimEnd('/').substringBeforeLast('/').ifBlank { "/" }
        val newAbs = parent.trimEnd('/') + "/" + clean
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    c.runShell(
                        "mv -- " + shellQuote(oldAbs) + " " + shellQuote(newAbs),
                        parent,
                    )
                }
                delay(400)
                onDone()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /** 导出会话转录；失败返回 null 并记到 lastError。 */
    suspend fun exportSession(id: String): String? {
        val c = client ?: return null
        return try {
            withContext(Dispatchers.IO) { c.exportSession(id) }
        } catch (e: Exception) {
            lastError = friendlyError(e.message)
            null
        }
    }

    /** 导入会话转录；成功后刷新列表并打开新会话。 */
    suspend fun importSession(jsonText: String): SessionInfo? {
        val c = client ?: return null
        return try {
            val transfer = kotlinx.serialization.json.Json.parseToJsonElement(jsonText) as? JsonObject
                ?: return null
            val imported = withContext(Dispatchers.IO) { c.importSession(transfer) }
            if (imported != null) {
                refreshSessions()
                openSession(imported)
            }
            imported
        } catch (e: Exception) {
            lastError = friendlyError(e.message)
            null
        }
    }

    /** 分叉会话：完整复制历史到新会话并打开它。 */
    fun forkSession(id: String) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                val forked = withContext(Dispatchers.IO) { c.forkSession(id) }
                if (forked != null) {
                    refreshSessions()
                    openSession(forked)
                }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun renameSession(id: String, title: String) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.renameSession(id, title) }
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun moveSession(id: String, directory: String) {
        val c = client ?: return
        val dir = directory.trim()
        if (dir.isBlank()) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.moveSession(id, dir) }
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun archiveSession(id: String, archived: Boolean) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.archiveSession(id, archived) }
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun deleteSession(id: String) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.deleteSession(id) }
                openSessions = openSessions.filterNot { it.id == id }
                persistOpenSessions()
                if (current?.id == id) closeSession()
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun setModel(model: ModelRef) {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                // 官方行为：切模型前先提交暂存回退，避免旧消息留下来
                var base = s
                if (s.revertMessageID.isNotBlank()) {
                    withContext(Dispatchers.IO) { runCatching { c.commitRevert(s.id) } }
                    base = s.copy(revertMessageID = "")
                }
                withContext(Dispatchers.IO) { c.setModel(s.id, model) }
                current = base.copy(model = model)
                rememberRecentModel(model)
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun setAgent(agent: String) {
        val c = client ?: return
        val s = current ?: return
        viewModelScope.launch {
            try {
                var base = s
                if (s.revertMessageID.isNotBlank()) {
                    withContext(Dispatchers.IO) { runCatching { c.commitRevert(s.id) } }
                    base = s.copy(revertMessageID = "")
                }
                withContext(Dispatchers.IO) { c.setAgent(s.id, agent) }
                current = base.copy(agent = agent)
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /**
     * 模型/模式的唯一入口：聊天和设置都走这里，避免两个页面各改各的。
     * 有会话就改会话（服务端 + 本地状态），没有会话就记成新会话默认。
     */
    fun chooseModel(ref: ModelRef) {
        if (current != null) setModel(ref) else rememberRecentModel(ref)
    }

    fun chooseAgent(agent: String) {
        if (current != null) {
            setAgent(agent)
        } else {
            defaultAgent = agent
            prefs.edit().putString("default_agent", agent).apply()
        }
    }

    // =========================================================================
    // 事件流
    // =========================================================================

    private fun startEvents() {
        eventJob?.cancel()
        lastEventAt = System.currentTimeMillis()
        eventJob = viewModelScope.launch {
            var backoff = 1000L
            while (connected) {
                val c = client ?: break
                val before = System.currentTimeMillis()
                try {
                    c.events { lastEventAt = System.currentTimeMillis() }
                        .collect { event ->
                            lastEventAt = System.currentTimeMillis()
                            // 还能收到事件 = 连接是活的，之前失败的提示已经过时
                            if (connectionError != null) connectionError = null
                            handleEvent(event)
                        }
                } catch (_: Exception) {
                }
                if (!connected) break
                // 正常断流（服务端 30s 一次连接上限之类）从 1s 重试；
                // 如果连接刚建立就断，才退避，避免空转。
                if (System.currentTimeMillis() - before > 20_000) backoff = 1000L
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(10_000)
                refreshSessions()
            }
        }
    }

    /** 回到前台：补保活、补一次同步；SSE 如果半开就立刻重连。 */
    fun onForeground() {
        appVisible = true
        ensureKeepAlive()
        refreshOnResume()
        if (connected && (eventJob?.isActive != true ||
                System.currentTimeMillis() - lastEventAt > 45_000)) {
            startEvents()
        }
    }

    /** 退到后台：有回合在跑就保持 SSE；空闲时暂停，回来再重连。 */
    fun onBackground() {
        appVisible = false
        maybePauseEvents()
    }

    private fun maybePauseEvents() {
        if (appVisible) return
        if (sending || activeIds.isNotEmpty()) return
        if (eventJob?.isActive == true) {
            eventJob?.cancel()
            eventJob = null
        }
    }

    /**
     * 把还在流式的思考放进「当前步骤」的消息 part 里（空 reasoning 就替换，没有就放最前），
     * 让卡片从第一帧起就在正确位置（shell 前面、同一行），而不是掉到最底部的流式区。
     */
    fun displayMessage(msg: Msg): Msg {
        // 没有当前步骤的 ID 时不要往上一步消息里塞，避免污染历史
        if (!msg.isAssistant || liveReasoning.isBlank() || liveAssistantID.isBlank()) return msg
        if (msg.id != liveAssistantID) return msg
        val index = msg.parts.indexOfFirst { it is Part.Reasoning }
        if (index < 0) return msg.copy(parts = listOf(Part.Reasoning(liveReasoning)) + msg.parts)
        val existing = msg.parts[index] as Part.Reasoning
        if (existing.text.isNotBlank()) return msg
        val parts = msg.parts.toMutableList()
        parts[index] = Part.Reasoning(liveReasoning)
        return msg.copy(parts = parts)
    }

    /**
     * 当前步骤的 assistant 消息里已经有思考时，底部流式卡就不再显示（只保留消息里那一张）。
     * 两者都由同一个 messages 状态推导，所以切换不会出现“两张卡同时在”的中间帧。
     */
    val liveReasoningSettled: Boolean
        get() {
            if (liveAssistantID.isBlank()) return false
            val msg = messages.lastOrNull { it.isAssistant && it.id == liveAssistantID } ?: return false
            // 有文本：displayMessage 会把它放进消息网格 → 底部不再画
            // 还没文本：消息里已有空 reasoning 占位卡 → 底部也不再画
            if (liveReasoning.isNotBlank()) return true
            return msg.parts.any { it is Part.Reasoning }
        }

    val liveTextSettled: Boolean
        get() {
            if (liveText.isBlank()) return false
            val msg = if (liveAssistantID.isNotBlank())
                messages.lastOrNull { it.isAssistant && it.id == liveAssistantID }
            else
                messages.lastOrNull { it.isAssistant }
            if (msg == null) return false
            val direct = msg.text.isNotBlank() && msg.text.take(40) == liveText.take(40)
            val part = msg.parts.filterIsInstance<Part.Text>().any { it.text.isNotBlank() && it.text.take(40) == liveText.take(40) }
            return direct || part
        }

    /** 新的 assistant 消息开始：清掉上一步残留的流式内容，卡片不会重复上一行 */
    private fun resetLiveIfNewStep(assistantMessageID: String?) {
        val id = assistantMessageID ?: return
        if (id.isBlank() || id == liveAssistantID) return
        liveAssistantID = id
        liveReasoning = ""
        liveText = ""
    }

    private fun handleEvent(event: JsonObject) {
        val rawType = event.str("type") ?: return
        if (rawType == "__error") {
            updateNetworkState("正在重连…")
            return
        }
        // 新版服务端会给 durable 事件带聚合版本后缀，如 session.text.ended.1；
        // 统一去掉末尾的 .<数字>，避免只认旧名字导致整段事件被忽略。
        val type = rawType.replace(Regex("\\.\\d+$"), "")
        // 桌面 TUI、工作树、实验空间与移动端无关：显式忽略，而不是漏进 session.* 兜底刷新。
        if (type.startsWith("tui.") || type.startsWith("experimental.") ||
            type.startsWith("worktree.") || type.startsWith("workspace.") ||
            type == "lsp.updated" || type == "global.disposed" || type == "location.shutdown"
        ) {
            return
        }
        val data = event.obj("data") ?: event.obj("properties") ?: JsonObject(emptyMap())
        var sessionID = data.str("sessionID")
        if (sessionID == null) {
            sessionID = data.obj("info")?.str("sessionID") ?: data.str("id")
        }

        if (type == "server.connected") {
            clearNotice()
            updateNetworkState(null)
            refreshSessions()
            loadPermissions()
            loadGoal()
            // 重连后补一次消息：断流期间可能漏掉了 delta/工具事件。
            if (current != null) loadMessages(silent = true)
            // 断流期间可能漏掉了「本轮结束」：按服务端的真实运行状态对账，
            // 否则界面会一直停在「运行中 / 同步中」。
            reconcileActiveState()
            return
        }

        // /goal 插件在每次写入时广播：状态、轮次、完成/暂停原因都在 data.goal 里。
        if (type == "rpc.opencode.goal.changed") {
            val sid = data.str("sessionID") ?: return
            if (current?.id == sid) {
                goal = data.obj("goal")?.let { parseGoal(it) }
            }
            return
        }

        // 回退的暂存/撤销/提交：刷新会话里的 revert 边界，消息列表由 loadMessages 过滤。
        if (type == "session.revert.staged" || type == "session.revert.cleared" ||
            type == "session.revert.committed"
        ) {
            val sid = data.str("sessionID") ?: return
            if (current?.id == sid) {
                refreshSessions()
                if (type != "session.revert.staged") loadMessages(silent = true)
            }
            return
        }

        if (type.startsWith("permission.") || type == "session.permissions") {
            loadPermissions()
            return
        }

        if (type.startsWith("session.inbox.")) {
            loadInbox()
            return
        }

        if (type.startsWith("form.")) {
            sessionID?.let { loadForms(it) }
            if (current != null) loadForms(current!!.id)
            return
        }

        if (type == "model.updated" || type == "provider.updated" || type == "config.updated" ||
            type == "agent.updated" || type == "command.updated"
        ) {
            // 模型/供应商/配置变了：和 Web 版一样立刻刷新模型、Agent、命令列表
            scheduleMetaReload()
            return
        }

        if (type == "session.updated" || type == "session.created" || type == "session.deleted" ||
            type == "session.renamed" || type == "session.moved" ||
            type == "session.archived" || type == "session.unarchived" ||
            type == "session.forked" || type == "session.metadata.updated" ||
            type == "session.model.selected" || type == "session.agent.selected"
        ) {
            refreshSessions()
            return
        }

        // 2.5 的消息事件：part 完成后刷新一次，和 Web 端保持一致
        if (type == "message.updated" || type == "message.part.updated" ||
            type == "message.part.removed" || type == "message.removed"
        ) {
            scheduleReload()
            return
        }

        // 后台 shell 的增删退出直接反映到悬浮胶囊
        if (type.startsWith("shell.") ||
            type == "session.shell.started" || type == "session.shell.ended"
        ) {
            refreshShells()
            return
        }

        // 终端会话增删
        if (type.startsWith("pty.")) {
            loadPtys()
            return
        }

        // Provider / 凭据变化
        if (type == "integration.updated" || type == "credential.updated" ||
            type == "credential.switched"
        ) {
            loadIntegrations()
            return
        }

        // 插件、技能、MCP、安装状态变化：刷新元数据
        if (type == "installation.updated" || type == "plugin.updated" ||
            type == "skill.updated" || type.startsWith("mcp.")
        ) {
            scheduleMetaReload()
            return
        }

        if (type == "project.updated" || type == "session.instructions.updated") {
            refreshSessions()
            scheduleMetaReload()
            return
        }

        // 文件系统变化：只在文件页确实打开时，防抖刷新当前目录
        if (type == "filesystem.changed") {
            scheduleFsReload()
            return
        }

        // 本地 runtime 的部分事件没有 sessionID；只有一个当前会话时按当前会话处理。
        val sid = sessionID ?: current?.id ?: return

        if (current?.id != sid) return

        when (type) {
            "session.text.started" -> {
                resetLiveIfNewStep(data.str("assistantMessageID"))
                if (liveText.isNotEmpty() && !liveText.endsWith("\n")) liveText += "\n"
            }
            "session.text.delta" -> {
                liveText += data.str("delta") ?: ""
            }
            "session.text.ended" -> {
                data.str("text")?.let { full ->
                    if (liveText.length < full.length) liveText = full
                }
            }
            "session.reasoning.started" -> {
                resetLiveIfNewStep(data.str("assistantMessageID"))
                liveReasoningActive = true
                if (liveReasoning.isNotEmpty()) liveReasoning += "\n\n"
                // 卡片出现的时机跟着事件走，不攒到下一次节流刷新
                scheduleReload(immediate = true)
            }
            "session.reasoning.delta" -> {
                liveReasoning += data.str("delta") ?: ""
            }
            "session.reasoning.ended" -> {
                data.str("text")?.let { full ->
                    if (liveReasoning.length < full.length) liveReasoning = full
                }
                // 思考已经结束：不再需要空白占位卡（等 shell 时不会再多出一张空思考）
                liveReasoningActive = false
            }
            "session.execution.started" -> {
                sending = true
                applyActiveIds(activeIds + sid)
                statusLine = "正在思考…"
            }
            "session.step.started" -> {
                val n = data.str("ordinal") ?: data.str("step") ?: data.str("index")
                statusLine = if (n.isNullOrBlank()) "思考中…" else "第 $n 步"
                scheduleReload(immediate = true)
            }
            "session.step.ended", "session.step.streamed" -> {
                sending = true
                scheduleReload()
            }
            // 2.5 起 session.idle 已废弃，运行状态走 session.status（idle/busy/retry）。
            "session.status" -> {
                when (data.obj("status")?.str("type")) {
                    "idle" -> {
                        sending = false
                        liveReasoningActive = false
                        applyActiveIds(activeIds - sid)
                        statusLine = ""
                        updateNetworkState(null)
                        clearTurnErrors()
                        scheduleReload(immediate = true)
                        refreshSessions()
                    }
                    "busy" -> {
                        sending = true
                        applyActiveIds(activeIds + sid)
                    }
                    "retry" -> scheduleReload(immediate = true)
                }
            }
            "session.tool.input.started" -> {
                statusLine = "准备工具 ${data.str("name") ?: ""}"
                scheduleReload(immediate = true)
            }
            "session.tool.input.ended", "session.tool.called", "session.tool.progress" -> {
                statusLine = "执行工具 ${data.str("name") ?: ""}"
                scheduleReload(immediate = true)
            }
            "session.tool.success", "session.tool.failed" -> {
                scheduleReload()
            }
            "session.execution.failed" -> {
                sending = false
                applyActiveIds(activeIds - sid)
                statusLine = ""
                val msg = errorDetail(data.obj("error"))
                    .ifBlank { data.str("message") ?: "" }
                    .ifBlank { "服务器错误（无详情）" }
                appendErrorMessage(sid, msg)
                scheduleReload(immediate = true)
                refreshSessions()
                maybePauseEvents()
                if (type == "session.execution.succeeded") OverlayBubble.flash(OverlayBubble.State.Done)
                else if (type == "session.execution.failed") OverlayBubble.flash(OverlayBubble.State.Error)
                else OverlayBubble.setState(OverlayBubble.State.Idle)
            }
            "session.retry.scheduled" -> scheduleReload(immediate = true)
            "session.step.failed" -> {
                appendErrorMessage(
                    sid,
                    errorDetail(data.obj("error")).ifBlank { "步骤失败" },
                )
                scheduleReload(immediate = true)
            }
            "session.compaction.failed" -> {
                statusLine = ""
                if (!isActive(sid)) sending = false
                scheduleReload(immediate = true)
            }
            "session.execution.succeeded",
            "session.execution.interrupted", "session.idle" -> {
                sending = false
                liveReasoningActive = false
                applyActiveIds(activeIds - sid)
                statusLine = ""
                // 本轮结束：临时的重试/网络状态一起收起
                updateNetworkState(null)
                if (type == "session.execution.succeeded" ||
                    (type == "session.idle" && data.str("outcome") != "failed")) {
                    clearTurnErrors()
                }
                scheduleReload(immediate = true)
                refreshSessions()
                // 服务端有时先发 idle、后落盘：稍后再补拉一次，最后一条消息不会丢
                val idleSid = sid
                viewModelScope.launch {
                    delay(800)
                    if (current?.id == idleSid) scheduleReload(immediate = true)
                }
            }
            "session.error" -> {
                sending = false
                val msg = listOf(
                    data.str("message"),
                    data.obj("error")?.str("message"),
                    data.obj("error")?.str("type"),
                    data.obj("info")?.obj("error")?.str("message"),
                    data.obj("info")?.obj("error")?.str("type"),
                ).firstOrNull { !it.isNullOrBlank() } ?: "服务器错误（无详情）"
                appendErrorMessage(sid, msg)
                scheduleReload(immediate = true)
            }
            "session.message.content.updated", "session.message" -> scheduleReload()
            "session.compaction.started" -> {
                statusLine = "正在压缩上下文…"
                sending = true
            }
            "session.compaction.ended" -> {
                statusLine = ""
                if (!isActive(sid)) sending = false
                scheduleReload(immediate = true)
            }
            "session.usage.recorded", "session.usage.updated" -> scheduleReload()
            else -> {
                // 兼容本地 runtime 的其它 session.* 事件名：宁可多拉一次最新一页，
                // 也不要因为不认识事件名而一直停在第一条消息。
                if (type.startsWith("session.")) scheduleReload()
            }
        }
    }

    /** 元数据（模型/Agent/命令）刷新节流：一连串 config 事件只拉一次。 */
    private var metaReloadJob: Job? = null

    private fun scheduleMetaReload() {
        if (metaReloadJob?.isActive == true) return
        metaReloadJob = viewModelScope.launch {
            delay(300)
            loadMeta(current?.directory)
        }
    }

    /** 文件页的目录刷新：防抖，且只在用户还停在同一个目录时执行。 */
    private var fsReloadJob: Job? = null

    private fun scheduleFsReload() {
        val dir = fsDir
        if (dir.isBlank()) return
        fsReloadJob?.cancel()
        fsReloadJob = viewModelScope.launch {
            delay(300)
            if (fsDir == dir) loadDir(dir)
        }
    }

    private fun scheduleReload(immediate: Boolean = false) {
        // 流式事件可能每几十毫秒一条：不能“取消上一个再等 450ms”，否则永远等不到。
        // 用「最早截止时间」合并：普通 350ms、立即 80ms，新事件只把截止时间往前挪，绝不往后推。
        val now = System.currentTimeMillis()
        val due = now + if (immediate) 80 else 350
        reloadAt = if (reloadAt == 0L) due else minOf(reloadAt, due)
        if (reloadJob?.isActive == true) {
            // 已在等待里：只有在截止时间被提前时才打断重来（剩余时间从 reloadAt 重新算）
            if (immediate) reloadJob?.cancel() else return
        }
        reloadJob = viewModelScope.launch {
            while (reloadAt != 0L) {
                val wait = reloadAt - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                reloadAt = 0L
                loadMessages(silent = true)
            }
        }
    }

    // =========================================================================
    // 权限 / 表单
    // =========================================================================

    fun loadPermissions() {
        val c = client ?: return
        viewModelScope.launch {
            try {
                permissions = withContext(Dispatchers.IO) { c.permissions() }
            } catch (_: Exception) {
            }
        }
    }

    fun replyPermission(req: PermissionReq, decision: String) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.replyPermission(req.sessionID, req.id, decision) }
                permissions = permissions.filterNot { it.id == req.id }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun loadForms(sessionID: String) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { c.forms(sessionID) }
                forms = forms.filterNot { it.sessionID == sessionID } + list
            } catch (_: Exception) {
            }
        }
    }

    fun replyForm(form: FormInfo, answer: kotlinx.serialization.json.JsonElement) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.replyForm(form.sessionID, form.id, answer) }
                forms = forms.filterNot { it.id == form.id }
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    fun dismissForm(formID: String) {
        forms = forms.filterNot { it.id == formID }
    }

    // =========================================================================
    // 模型 / Agent
    // =========================================================================

    fun loadMeta(directory: String? = null) {
        val c = client ?: return
        // 和 Web 版同一口径：模型/Agent/命令都按当前工作目录解析（项目级配置会多出模型）
        val dir = directory ?: current?.directory
        viewModelScope.launch {
            try {
                val a = withContext(Dispatchers.IO) { c.agents(dir) }
                agents = a.filter { it.str("mode") != "subagent" && !it.bool("hidden") }
            } catch (e: Exception) {
                Log.w("AppModel", "loadMeta agents failed", e)
            }
            try {
                val m = withContext(Dispatchers.IO) { c.models(dir) }
                contextLimits = m.mapNotNull { item ->
                    val id = item.str("id") ?: return@mapNotNull null
                    val limit = item.obj("limit")?.long("context") ?: 0L
                    if (limit > 0) id to limit else null
                }.toMap()
                modelGroupById = m.mapNotNull { item ->
                    val id = item.str("id") ?: return@mapNotNull null
                    val provider = item.str("providerID") ?: ""
                    val cost = (item["cost"] as? kotlinx.serialization.json.JsonArray)
                        ?.firstOrNull() as? kotlinx.serialization.json.JsonObject
                    val free = (cost?.dbl("input") ?: 0.0) == 0.0 &&
                        (cost?.dbl("output") ?: 0.0) == 0.0
                    val group = when {
                        provider == "opencode-go" -> 1
                        provider == "opencode" && free -> 0
                        provider == "opencode" -> 2
                        else -> 3
                    }
                    "$provider/$id" to group
                }.toMap()
                models = m.filter {
                    val enabled = (it["enabled"] as? JsonPrimitive)?.booleanOrNull
                    val status = it.str("status")
                    // 和 Web 版一致：beta/alpha 也显示（只是标记），只排除被禁用或已下架的
                    (enabled != false) && status != "deprecated"
                }
            } catch (e: Exception) {
                Log.w("AppModel", "loadMeta models failed", e)
                if (models.isEmpty()) Toast.makeText(getApplication(), "读取模型失败：${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_SHORT).show()
            }
            try {
                serverDefaultModel = withContext(Dispatchers.IO) { c.defaultModel(dir) }
            } catch (e: Exception) {
                Log.w("AppModel", "loadMeta defaultModel failed", e)
            }
            try {
                val cmds = withContext(Dispatchers.IO) {
                    val local = if (dir.isNullOrBlank()) emptyList() else {
                        runCatching { c.commands(dir) }.getOrDefault(emptyList())
                    }
                    val global = runCatching { c.commands() }.getOrDefault(emptyList())
                    (local + global).distinctBy { it.name }
                }
                commands = cmds
            } catch (e: Exception) {
                Log.w("AppModel", "loadMeta commands failed", e)
            }
        }
    }

    fun compactSession() {
        val c = client ?: return
        val s = current ?: return
        showNotice("正在压缩上下文…", autoClearMs = 0)
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { c.compact(s.id) }
                val msg = when (result.status) {
                    "completed" -> "上下文已压缩"
                    "skipped" -> "无需压缩（上下文未到阈值）"
                    "failed" -> "压缩失败：${result.error ?: "未知错误"}"
                    else -> "压缩状态：${result.status}"
                }
                showNotice(msg, autoClearMs = 6000)
                loadMessages(silent = true)
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
                showNotice("压缩失败：${e.message ?: "未知错误"}", autoClearMs = 0)
            }
        }
    }

    private var lastBackgroundAt = 0L

    /** 当前助手消息里是否还有正在运行的 shell（等价原版 Ctrl+B 的阻塞工作）。 */
    fun hasRunningShell(): Boolean =
        messages.lastOrNull { it.isAssistant }?.parts?.any {
            it is Part.Tool && it.name.lowercase() in setOf("shell", "bash", "sh") && it.status == "running"
        } == true

    /** 原版 Ctrl+B：把当前阻塞的 shell 移到后台观察。 */
    fun backgroundCurrent() {
        val c = client ?: return
        val s = current ?: return
        lastBackgroundAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.background(s.id) }
                refreshShells()
                scheduleReload(immediate = true)
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    /** 有 Pending 等待时，自动把正在跑的 shell 移到后台，让队列能继续。 */
    fun autoBackgroundIfPending() {
        if (queue.isEmpty() || !hasRunningShell()) return
        if (System.currentTimeMillis() - lastBackgroundAt < 2500) return
        backgroundCurrent()
    }

    fun reloadConfig() {
        val c = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.reloadConfig() }
                loadMeta(current?.directory)
                refreshSessions()
            } catch (e: Exception) {
                lastError = friendlyError(e.message)
            }
        }
    }

    // =========================================================================
    // 缓存看板
    // =========================================================================

    fun refreshCache() {
        val c = client ?: return
        if (cacheLoading) return
        cacheLoading = true
        cacheError = null
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { c.sessionList() }
                    .sortedByDescending { it.updated }
                    .take(20)
                val out = mutableListOf<SessionCache>()
                // 并发 4 个，避免把服务端和手机网络打死
                for (chunk in list.chunked(4)) {
                    val rows = chunk.map { s ->
                        async(Dispatchers.IO) {
                            try {
                                SessionCache(s, stepsOf(c.messages(s.id)), s.tokens)
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }.awaitAll().filterNotNull()
                    out += rows
                }
                caches = out.sortedByDescending { it.session.updated }
                cacheFetchedAt = System.currentTimeMillis()
            } catch (e: Exception) {
                cacheError = e.message
            } finally {
                cacheLoading = false
            }
        }
    }

    fun cacheFor(sessionID: String): SessionCache? = caches.firstOrNull { it.session.id == sessionID }

    fun isActive(sessionID: String): Boolean = sessionID in activeIds

    // =========================================================================
    // 文件
    // =========================================================================

    fun overrideFsRoot(path: String?) {
        // 胶囊里是相对名字（home、androc…）时补到服务端 HOME，不能当成绝对根。
        val raw = normPath(path.orEmpty()).trimEnd('/')
        val base = homeDir.trimEnd('/').takeIf { it.isNotBlank() }
        val resolved = if (raw.isBlank() || isAbsolutePath(raw) || base.isNullOrBlank()) raw
        else joinPath(base, raw)
        val next = resolved.trimEnd('/').takeIf { it.isNotBlank() }
        if (next != fsRootOverride) {
            fsRootOverride = next
            fsRoot = fsBase()
            // La raiz cambio (p. ej. una version anterior usaba rootfs):
            // invalida el listado para que FilesScreen vuelva a cargar.
            fsDir = ""
            fsEntries = emptyList()
            fsError = null
        }
    }

    /**
     * HOME del servidor opencode (el "~" real), sin barra final.
     * Sale de GET /api/location al conectar.
     */
    fun homePath(): String = homeDir.trimEnd('/')

    /** Raiz canonica de proyectos dentro del HOME: "<home>/workspace". */
    fun sessionRoot(): String {
        val h = homePath()
        return if (h.isNotBlank()) "$h/workspace" else ""
    }

    /**
     * Expande las dos rutas especiales del selector de sesiones:
     * - "~" / "~/..." -> HOME del servidor;
     * - "/" -> HOME/workspace (un proyecto en la raiz Android es lo que hacia
     *   que el selector quedara inservible).
     */
    fun expandSessionDir(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return null
        val home = homePath()
        if (home.isBlank()) return normPath(s)
        return normPath(
            when {
                s == "~" || s == "~/" -> home
                s.startsWith("~/") -> home + s.drop(1)
                s == "/" -> sessionRoot().ifBlank { home }
                else -> s
            },
        )
    }

    /** Solo expande "~"; deja "/" y las rutas absolutas tal cual. */
    fun expandUserPath(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return null
        val home = homePath()
        if (home.isBlank()) return normPath(s)
        return normPath(
            when {
                s == "~" || s == "~/" -> home
                s.startsWith("~/") -> home + s.drop(1)
                else -> s
            },
        )
    }

    /**
     * 把任意路径变成服务端能直接用的绝对路径。
     *
     * 工具/正文里经常是 `src/main.kt` 这种**不以斜杠开头**的相对路径；
     * 直接交给 `/api/fs/read` 会被服务端按它自己的工作目录解析，轻则 404，
     * 重则打开错文件。这里统一补：当前会话目录 → HOME → 文件页根。
     */
    fun resolvePath(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return null
        val expanded = expandUserPath(s) ?: return null
        if (isAbsolutePath(expanded)) return expanded
        val base = current?.directory?.takeIf { it.isNotBlank() }
            ?: homeDir.takeIf { it.isNotBlank() }
            ?: fsRootOverride
        return if (base.isNullOrBlank()) expanded else joinPath(base, expanded)
    }

    /** "/" del explorador de archivos: override del host o la raiz real. */
    fun fsBase(): String =
        fsRootOverride?.trimEnd('/')?.takeIf { it.isNotBlank() }
            ?: homeDir.trimEnd('/').takeIf { it.isNotBlank() }
            ?: "/"

    /** "~" del explorador: HOME real del servidor. */
    fun fsHome(): String = homePath()

    private fun absoluteFsPath(raw: String?): String? {
        val p = expandUserPath(raw)?.let(::normPath) ?: return null
        return if (isAbsolutePath(p)) p else joinPath(fsBase(), p)
    }

    /**
     * 解析 Home 胶囊使用的目录：
     * - 本机 Android：就是 App 的 home；
     * - 远程 Linux：$HOME；
     * - 远程 Windows：%USERPROFILE%，并转成 C:/Users/...。
     * 用一次临时 shell 探测写到项目里的探针文件，再经 /api/fs/read 读回。
     */
    fun ensureFilesHome() {
        if (filesHome.isNotBlank() || filesHomeTried) return
        filesHomeTried = true
        if (homeDir.startsWith("/data/data/")) {
            filesHome = homeDir
            return
        }
        val c = client ?: return
        val cwd = homeDir.ifBlank { null }
        val probe = ".androc-home-probe"
        val probePath = if (cwd.isNullOrBlank()) probe else cwd.trimEnd('/') + "/" + probe
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    c.runShell(
                        "echo %USERPROFILE% > $probe\n" +
                            "printf '%s' \"\${HOME:-\$USERPROFILE}\" > $probe",
                        cwd,
                    )
                }
                delay(900)
                val raw = withContext(Dispatchers.IO) { c.readFileRaw(probePath) }
                val text = raw.bytes.toString(Charsets.UTF_8)
                    .lineSequence().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
                withContext(Dispatchers.IO) { c.runShell("rm -f $probe", cwd) }
                val home = normalizeServerHome(
                    if (text.isBlank() || text.startsWith("%")) homeDir else text,
                )
                filesHome = home
            } catch (e: Exception) {
                filesHome = normalizeServerHome(homeDir)
            }
        }
    }

    private fun normalizeServerHome(raw: String): String {
        var p = raw.trim().trim('"')
        if (p.isBlank()) return ""
        Regex("^/mnt/([A-Za-z])/").find(p)?.let { m ->
            p = m.groupValues[1].uppercase() + ":/" + p.removePrefix(m.value)
        }
        Regex("^/([A-Za-z])/").find(p)?.let { m ->
            p = m.groupValues[1].uppercase() + ":/" + p.removePrefix(m.value)
        }
        return p.replace('\\', '/').trimEnd('/')
    }

    fun ensureDrives() {
        if (fsDrives.isNotEmpty()) return
        val c = client ?: return
        val home = homeDir
        if (!Regex("^[A-Za-z]:").containsMatchIn(home)) return
        viewModelScope.launch {
            // 并发探测，单个盘 1.2s 超时；慢盘不会拖住整个列表。
            val found = withContext(Dispatchers.IO) {
                kotlinx.coroutines.coroutineScope {
                    ('C'..'Z').map { letter ->
                        async {
                            val root = "$letter:/"
                            withTimeoutOrNull(1200) {
                                runCatching { c.listDir(root); root }.getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull().sorted()
                }
            }
            if (found.isNotEmpty()) fsDrives = found
        }
    }

    fun loadDir(path: String?) {
        // 虚拟「此电脑」：不请求服务端，直接把探测到的盘符当目录列表。
        if (path == DRIVES_PATH) {
            fsDir = DRIVES_PATH
            fsError = null
            fsLoading = false
            val drives = fsDrives.ifEmpty {
                buildSet {
                    Regex("^[A-Za-z]:").find(homeDir)?.value?.let { add("$it/") }
                    sessions.forEach { s ->
                        Regex("^[A-Za-z]:").find(s.directory)?.value?.let { add("$it/") }
                    }
                }.sorted()
            }
            fsEntries = drives.map { FsEntry(it, "directory") }
            return
        }
        val c = client ?: return
        // 远程服务器上，本机 App 的私有路径/根一律无效。
        if (!isLocalServer()) {
            if (fsRootOverride?.startsWith("/data/data/") == true) fsRootOverride = null
            if (homeDir.startsWith("/data/data/")) homeDir = ""
        }
        var requested = absoluteFsPath(path)
        // 用服务端 HOME 判断路径风格，HOME 未知时不拦截。
        val home = homeDir
        if (requested != null && home.isNotBlank()) {
            val homeWin = Regex("^[A-Za-z]:").containsMatchIn(home)
            val pathWin = Regex("^[A-Za-z]:").containsMatchIn(requested)
            if (homeWin != pathWin) requested = null
        }
        // 本地 App 的私有路径不能发给远程服务端。
        if (!isLocalServer() && requested != null && requested.startsWith("/data/data/")) {
            requested = null
        }
        var target = requested ?: fsRootOverride?.let(::normPath)
        val seq = ++fsLoadSeq
        fsLoading = true
        fsError = null
        viewModelScope.launch {
            try {
                val (dir, entries) = withContext(Dispatchers.IO) { c.listDir(target) }
                if (seq != fsLoadSeq) return@launch
                fsRoot = fsBase()
                fsDir = normPath(dir.ifBlank { target.orEmpty() }).trimEnd('/').ifBlank { "/" }
                current?.let { fsDirBySession[it.id] = fsDir }
                fsEntries = entries.sortedWith(compareByDescending<FsEntry> { it.isDir }.thenBy { it.name.lowercase() })
            } catch (e: Exception) {
                if (seq == fsLoadSeq) {
                    // 跨系统/失效路径：404 时回到服务端根目录，用户不用先点胶囊。
                    if (e.message?.contains("404") == true) {
                        // 失效的 root/HOME：清掉再按服务端根目录重试一次。
                        if (target != null) {
                            fsRootOverride = null
                            homeDir = ""
                            loadDir(null)
                            return@launch
                        }
                    }
                    fsError = e.message
                    fsEntries = emptyList()
                }
            } finally {
                if (seq == fsLoadSeq) fsLoading = false
            }
        }
    }

    fun openFile(path: String) {
        val c = client ?: return
        val filePath = resolvePath(path) ?: return
        openFile = filePath
        openFileText = ""
        openFileImage = null
        openFileBinary = false
        openFileMarkdown = false
        openFileMime = ""
        openFileMediaUri = null
        openFileMediaKind = null
        openFileBytesSize = 0L
        openFileSpecial = null
        openFileLoading = true
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { c.readFileRaw(filePath) }
                openFileMime = file.mime
                openFileBytesSize = file.bytes.size.toLong()
                val lower = filePath.substringAfterLast('.', "").lowercase()
                val mediaKind = when {
                    file.mime.startsWith("video/") || lower in VIDEO_EXTS -> "video"
                    file.mime.startsWith("audio/") || lower in AUDIO_EXTS -> "audio"
                    else -> null
                }
                when {
                    mediaKind != null -> {
                        val uri = withContext(Dispatchers.IO) { writeMediaCache(filePath, file.bytes, lower) }
                        if (uri != null) {
                            openFileMediaKind = mediaKind
                            openFileMediaUri = uri
                        } else {
                            openFileBinary = true
                            openFileText = "无法准备${if (mediaKind == "video") "视频" else "音频"}预览（${file.bytes.size / 1024} KB）"
                        }
                    }
                    lower == "svg" || file.mime == "image/svg+xml" -> {
                        openFileSpecial = SpecialPreview.Html(
                            withContext(Dispatchers.Default) { decodeText(file.bytes) },
                            svg = true,
                        )
                    }
                    lower == "pdf" || file.mime == "application/pdf" -> {
                        val f = withContext(Dispatchers.IO) { writeMediaCache(filePath, file.bytes, "pdf") }
                        if (f != null) {
                            openFileSpecial = SpecialPreview.Pdf(java.io.File(f.path))
                        } else {
                            openFileBinary = true
                            openFileText = "PDF 预览准备失败（${file.bytes.size / 1024} KB）"
                        }
                    }
                    lower in APK_EXTS -> {
                        openFileSpecial = withContext(Dispatchers.IO) {
                            buildApkPreview(filePath, file.bytes)
                        }
                    }
                    lower in ARCHIVE_EXTS -> {
                        openFileSpecial = withContext(Dispatchers.Default) {
                            buildArchivePreview(lower, file.bytes)
                        }
                    }
                    lower in FONT_EXTS -> {
                        val f = withContext(Dispatchers.IO) { writeMediaCache(filePath, file.bytes, lower) }
                        if (f != null) openFileSpecial = SpecialPreview.Font(java.io.File(f.path))
                    }
                    lower in HTML_EXTS || file.mime == "text/html" -> {
                        openFileSpecial = SpecialPreview.Html(
                            withContext(Dispatchers.Default) { decodeText(file.bytes).take(300_000) },
                            svg = false,
                        )
                    }
                    lower == "json" -> {
                        val raw = withContext(Dispatchers.Default) { decodeText(file.bytes) }
                        val pretty = withContext(Dispatchers.Default) {
                            runCatching {
                                val el = kotlinx.serialization.json.Json
                                    .parseToJsonElement(raw)
                                kotlinx.serialization.json.Json { prettyPrint = true }
                                    .encodeToString(kotlinx.serialization.json.JsonElement.serializer(), el)
                            }.getOrNull()
                        }
                        if (pretty != null) {
                            openFileText = pretty.take(400_000)
                        } else {
                            openFileText = raw.take(400_000)
                        }
                    }
                    file.mime.startsWith("image/") || lower in IMAGE_EXTS -> {
                        val bmp = withContext(Dispatchers.Default) { decodeBitmapCapped(file.bytes, 4096) }
                        if (bmp != null) {
                            openFileImage = bmp
                        } else {
                            openFileBinary = true
                            openFileText = "图片无法解码（${file.bytes.size / 1024} KB）"
                        }
                    }
                    looksBinary(file.bytes) -> {
                        openFileSpecial = SpecialPreview.Hex(hexDump(file.bytes))
                    }
                    else -> {
                        val text = withContext(Dispatchers.Default) { decodeText(file.bytes) }
                        openFileMarkdown = lower in setOf("md", "markdown", "mdx")
                        openFileText = if (text.length > 400_000) {
                            text.take(400_000) + "\n\n…（文件过大，已截断）"
                        } else {
                            text
                        }
                    }
                }
            } catch (e: Exception) {
                openFileText = "读取失败：" + (e.message ?: "")
            } finally {
                openFileLoading = false
            }
        }
    }

    fun closeFile() {
        openFile = null
        openFileText = ""
        openFileImage = null
        openFileBinary = false
        openFileMarkdown = false
        openFileMime = ""
        openFileMediaUri = null
        openFileMediaKind = null
        openFileBytesSize = 0L
        openFileSpecial = null
    }

    /** 按 max 边长采样解码，避免 4K 图片直接把内存打爆。 */
    private fun decodeBitmapCapped(bytes: ByteArray, max: Int): android.graphics.Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > max || bounds.outHeight / sample > max) sample *= 2
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun buildApkPreview(path: String, bytes: ByteArray): SpecialPreview {
        val f = writeMediaCache(path, bytes, "apk")?.let { java.io.File(it.path) }
        val entries = f?.let(::readZipEntries).orEmpty()
        val sb = StringBuilder()
        if (f != null) {
            runCatching {
                val pm = getApplication<Application>().packageManager
                val info = pm.getPackageArchiveInfo(
                    f.absolutePath,
                    android.content.pm.PackageManager.GET_PERMISSIONS,
                )
                if (info != null) {
                    info.applicationInfo?.let { ai ->
                        ai.sourceDir = f.absolutePath
                        ai.publicSourceDir = f.absolutePath
                    }
                    sb.append("包名: ").append(info.packageName).append('\n')
                    // getLongVersionCode 是 API 28+；26/27 用旧的 versionCode
                    val code = if (android.os.Build.VERSION.SDK_INT >= 28) {
                        info.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        info.versionCode.toLong()
                    }
                    sb.append("版本: ").append(info.versionName)
                        .append(" (").append(code).append(")\n")
                    info.applicationInfo?.let { ai ->
                        sb.append("SDK: ").append(ai.minSdkVersion).append(" → ")
                            .append(ai.targetSdkVersion).append('\n')
                        runCatching { sb.append("应用名: ").append(pm.getApplicationLabel(ai)).append('\n') }
                    }
                    val perms = info.requestedPermissions
                    sb.append("权限: ").append(perms?.size ?: 0).append(" 项\n")
                    perms?.take(80)?.forEach { sb.append("  ").append(it).append('\n') }
                } else {
                    sb.append("无法解析 APK 元信息\n")
                }
            }.onFailure { sb.append("APK 解析失败: ").append(it.message).append('\n') }
        }
        return SpecialPreview.Apk(sb.toString(), entries)
    }

    private fun readZipEntries(file: java.io.File): List<ZipItem> = runCatching {
        java.util.zip.ZipFile(file).use { zip ->
            zip.entries().asSequence().take(600)
                .map { ZipItem(it.name, it.size, it.isDirectory) }
                .toList()
        }
    }.getOrDefault(emptyList())

    private fun buildArchivePreview(ext: String, bytes: ByteArray): SpecialPreview {
        val entries = mutableListOf<ZipItem>()
        val text = StringBuilder()
        runCatching {
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zin ->
                var e = zin.nextEntry
                while (e != null && entries.size < 600) {
                    entries += ZipItem(e.name, e.size, e.isDirectory)
                    if (!e.isDirectory && shouldExtractText(ext, e.name) && text.length < 180_000) {
                        val buf = ByteArray(256 * 1024)
                        var n = 0
                        while (n < buf.size) {
                            val r = zin.read(buf, n, buf.size - n)
                            if (r <= 0) break
                            n += r
                        }
                        text.append(stripXml(String(buf, 0, n, Charsets.UTF_8))).append('\n')
                    }
                    e = zin.nextEntry
                }
            }
        }
        return SpecialPreview.Archive(entries, text.toString().trim())
    }

    private fun shouldExtractText(ext: String, name: String): Boolean = when (ext) {
        "docx" -> name == "word/document.xml"
        "xlsx" -> name == "xl/sharedStrings.xml"
        "pptx" -> name.startsWith("ppt/slides/slide") && name.endsWith(".xml")
        "odt", "ods", "odp" -> name == "content.xml"
        "epub" -> name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm")
        else -> false
    }

    private fun stripXml(raw: String): String = raw
        .replace(Regex("(?is)<script.*?</script>"), " ")
        .replace(Regex("(?is)<style.*?</style>"), " ")
        .replace(Regex("(?s)<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
        .replace(Regex("[ \t]+"), " ")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private fun hexDump(bytes: ByteArray): String {
        val n = minOf(bytes.size, 64 * 1024)
        val sb = StringBuilder(n / 16 * 80 + 64)
        var i = 0
        while (i < n) {
            sb.append(String.format("%08x  ", i))
            val end = minOf(i + 16, n)
            for (j in i until i + 16) {
                if (j < end) sb.append(String.format("%02x ", bytes[j])) else sb.append("   ")
                if (j == i + 7) sb.append(' ')
            }
            sb.append(" |")
            for (j in i until end) {
                val c = bytes[j].toInt() and 0xff
                sb.append(if (c in 32..126) c.toChar() else '.')
            }
            sb.append("|\n")
            i += 16
        }
        if (bytes.size > n) sb.append("\n…（只显示前 64 KB，共 ${bytes.size / 1024} KB）")
        return sb.toString()
    }

    private fun writeMediaCache(path: String, bytes: ByteArray, ext: String): android.net.Uri? {
        return runCatching {
            val dir = java.io.File(getApplication<Application>().cacheDir, "media-preview")
            if (!dir.exists()) dir.mkdirs()
            // 清理旧预览，避免缓存膨胀
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { it.delete() }
            val safeExt = ext.ifBlank { "bin" }.take(10).filter { it.isLetterOrDigit() }
            val name = "preview_${path.hashCode()}_${System.currentTimeMillis()}.$safeExt"
            val f = java.io.File(dir, name)
            f.writeBytes(bytes)
            android.net.Uri.fromFile(f)
        }.getOrNull()
    }

    companion object {
        /** 会话结束后仍算「活跃」的宽限期（列表分组/排序用）：一天。 */
        private const val ACTIVE_GRACE_MS = 24 * 60 * 60 * 1000L
        const val DRIVES_PATH = "drives:/"
        val APK_EXTS = setOf("apk")
        val ARCHIVE_EXTS = setOf("zip", "jar", "docx", "xlsx", "pptx", "odt", "ods", "odp", "epub", "cbz", "aab")
        val FONT_EXTS = setOf("ttf", "otf", "ttc")
        val HTML_EXTS = setOf("html", "htm")
        val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts")
        val AUDIO_EXTS = setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus", "oga", "wma")
        val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif", "svg")
    }

    // =========================================================================
    // 终端 PTY
    // =========================================================================

    fun loadPtys() {
        val c = client ?: return
        viewModelScope.launch {
            try {
                ptys = withContext(Dispatchers.IO) { c.ptyList() }
            } catch (e: Exception) {
                ptyError = e.message
            }
        }
    }

    // ---- 本机 Termux 终端 -----------------------------------------------
    /**
     * Abre la vista del terminal local. El proceso y el emulator viven en el
     * ViewModel: rotar la pantalla o cambiar de pestaña no los destruye.
     */
    fun openLocalTerminal() {
        localTerminalOpen = true
        ensureLocalTerminal()
    }

    fun closeLocalTerminalView() {
        localTerminalOpen = false
    }

    fun ensureLocalTerminal() {
        localTerminalError = null
        if (localTerminalEmulator != null && localTerminalProcess?.isAlive == true) return
        if (localTerminalStarting) return
        val spawner = com.a2heng.androc.ui.LocalShellHost.spawner
        if (spawner == null) {
            localTerminalError = "本机终端不可用"
            return
        }
        localTerminalStarting = true
        viewModelScope.launch {
            val p = withContext(Dispatchers.IO) {
                runCatching { spawner.spawn() }.getOrNull()
            }
            if (p == null) {
                localTerminalStarting = false
                localTerminalError = "无法启动本机 shell（toolbox 可能还在安装）"
                return@launch
            }
            runCatching { localTerminalProcess?.destroy() }
            localTerminalProcess = p
            val emu = TerminalEmulatorFactory.create(
                looper = Looper.getMainLooper(),
                initialRows = 40,
                initialCols = 100,
                defaultForeground = Color(0xFFE6EDF3),
                defaultBackground = Color(0xFF0E1116),
                onKeyboardInput = { bytes -> writeLocalTerminal(bytes) },
                onResize = { },
            )
            localTerminalEmulator = emu
            localTerminalStarting = false
            localTerminalReader?.cancel()
            localTerminalReader = viewModelScope.launch(Dispatchers.IO) {
                val buf = ByteArray(8192)
                try {
                    while (true) {
                        val n = p.inputStream.read(buf)
                        if (n <= 0) break
                        val chunk = buf.copyOf(n)
                        withContext(Dispatchers.Main) { emu.writeInput(chunk) }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun writeLocalTerminal(bytes: ByteArray) {
        runCatching {
            localTerminalProcess?.outputStream?.write(bytes)
            localTerminalProcess?.outputStream?.flush()
        }
    }

    fun sendLocalTerminal(text: String) = writeLocalTerminal(text.toByteArray())

    fun endLocalTerminal() {
        localTerminalReader?.cancel()
        localTerminalReader = null
        runCatching { localTerminalProcess?.destroy() }
        localTerminalProcess = null
        localTerminalEmulator = null
        localTerminalStarting = false
        localTerminalOpen = false
    }

    fun createPty() {
        val c = client ?: return
        viewModelScope.launch {
            ptyError = null
            val cwd = expandSessionDir(current?.directory)
            // 先让服务端用自己的默认 shell（Windows 上是 Git Bash / cmd.exe）；
            // 旧服务端不认「无 command」时再退回 bash。
            // Androc 本机终端不走这里：宿主注入 Termux/proot shell，和远端 PTY 是两条路。
            val created = withContext(Dispatchers.IO) {
                runCatching { c.ptyCreate(null, cwd) }
                    .recoverCatching { c.ptyCreate("bash", cwd) }
            }
            val p = created.getOrNull()
            if (p != null) {
                loadPtys()
                attachPty(p)
            } else {
                val detail = created.exceptionOrNull()?.message
                    ?: "服务端没有返回终端"
                ptyError = "创建终端失败：$detail"
            }
        }
    }

    fun attachPty(pty: PtyInfo) {
        val c = client ?: return
        detachPty()
        ptyActive = pty
        ptyOutput = ""
        ptyError = null
        ptyConnecting = true
        // termlib（libvterm）负责真正的 VT100/xterm 解析：watch / vim / htop 才能正常显示
        val emu = TerminalEmulatorFactory.create(
            looper = Looper.getMainLooper(),
            initialRows = 40,
            initialCols = 100,
            defaultForeground = Color(0xFFE6EDF3),
            defaultBackground = Color(0xFF0E1116),
            onKeyboardInput = { bytes: ByteArray -> ptySocket?.send(ByteString.of(*bytes)) },
            onResize = { dims: TerminalDimensions ->
                android.util.Log.d("PtySize", "view rows=${dims.rows} cols=${dims.columns} w=${dims.widthPixels} h=${dims.heightPixels}")
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        c.ptyResize(pty.id, dims.rows, dims.columns)
                        android.util.Log.d("PtySize", "sent resize rows=${dims.rows} cols=${dims.columns}")
                    }
                }
            },
        )
        ptyEmulator = emu
        viewModelScope.launch {
            try {
                val ticket = withContext(Dispatchers.IO) { c.ptyTicket(pty.id) }
                if (ticket == null) {
                    ptyError = "服务端没有返回终端票据"
                    ptyConnecting = false
                    return@launch
                }
                val socket = c.ptySocket(pty.id, ticket, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        ptyConnected = true
                        ptyConnecting = false
                        // 尺寸交给 termlib：视图布局后通过 onResize 回调同步给服务端
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        writePtyOutput(text.toByteArray())
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        // 控制帧：0x00 + JSON {cursor}
                        if (bytes.size > 1 && bytes[0] == 0.toByte()) return
                        writePtyOutput(bytes.toByteArray())
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        ptyConnected = false
                        ptyConnecting = false
                        ptyError = t.message ?: "终端连接失败"
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        ptyConnected = false
                        ptyConnecting = false
                    }
                })
                ptySocket = socket
            } catch (e: Exception) {
                ptyConnecting = false
                ptyError = e.message
            }
        }
    }

    fun sendPty(text: String) {
        ptySocket?.send(text)
    }

    /**
     * 服务端输出在 OkHttp 线程到达；libvterm 的 emulator 是主线程 looper，
     * 统一 post 到主线程再写入，避免偶发花屏 / 崩溃。
     */
    private fun writePtyOutput(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        mainHandler.post { ptyEmulator?.writeInput(bytes) }
    }

    fun updatePtyFontSize(size: Float) {
        val next = size.coerceIn(5f, 26f)
        ptyFontSize = next
        prefs.edit().putFloat("pty_font_size", next).apply()
    }

    fun detachPty() {
        try {
            ptySocket?.close(1000, "leave")
        } catch (_: Exception) {
        }
        ptySocket = null
        ptyEmulator?.close()
        ptyEmulator = null
        ptyActive = null
        ptyConnected = false
        ptyConnecting = false
        ptyOutput = ""
    }

    fun removePty(id: String) {
        val c = client ?: return
        if (ptyActive?.id == id) detachPty()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { c.ptyRemove(id) }
                loadPtys()
            } catch (e: Exception) {
                ptyError = e.message
            }
        }
    }

    override fun onCleared() {
        localTerminalReader?.cancel()
        localTerminalReader = null
        runCatching { localTerminalProcess?.destroy() }
        localTerminalProcess = null
    }
}
