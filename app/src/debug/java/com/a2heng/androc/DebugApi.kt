package com.a2heng.androc

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.TextView
import com.a2heng.androc.ui.data.DebugState
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * 本机调试 HTTP 服务：只监听 127.0.0.1:42010，供 adb forward 后查询。
 *
 * 源码放在 app/src/debug/java，只编译进 debug variant；release/localRelease
 * 里没有这个类，也没有 42010 监听。开启后整个应用对调试 API 透明：
 *
 * ```
 * adb forward tcp:42010 tcp:42010
 * curl http://127.0.0.1:42010/state
 * curl http://127.0.0.1:42010/sessions
 * curl http://127.0.0.1:42010/sessions/<id>/messages
 * curl http://127.0.0.1:42010/conversations
 * curl 'http://127.0.0.1:42010/api?path=...'   # 任意 /api/... 原样转发
 * curl -G http://127.0.0.1:42010/git --data-urlencode dir=/path \
 *      --data-urlencode 'args=log --oneline -5'
 * curl -G http://127.0.0.1:42010/shell --data-urlencode 'cmd=git status --short'
 * ```
 *
 * 不暴露密码；只绑定回环地址。
 */
object DebugApi {
    private const val PORT = 42010
    private var server: ServerSocket? = null
    private var thread: Thread? = null
    @Volatile
    private var currentActivity: WeakReference<Activity>? = null
    @Volatile
    private var activityHooked = false

    private data class Response(val code: Int, val bytes: ByteArray, val contentType: String = "application/json; charset=utf-8")

    @Synchronized
    @JvmStatic
    fun start(ctx: Context) {
        if (!BuildConfig.DEBUG) return
        if (thread?.isAlive == true) return
        val app = ctx.applicationContext
        if (!activityHooked) {
            activityHooked = true
            runCatching {
                (app as Application).registerActivityLifecycleCallbacks(
                    object : Application.ActivityLifecycleCallbacks {
                        override fun onActivityCreated(a: Activity, b: android.os.Bundle?) {}
                        override fun onActivityStarted(a: Activity) {}
                        override fun onActivityResumed(a: Activity) { currentActivity = WeakReference(a) }
                        override fun onActivityPaused(a: Activity) {}
                        override fun onActivityStopped(a: Activity) {}
                        override fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle) {}
                        override fun onActivityDestroyed(a: Activity) {
                            if (currentActivity?.get() === a) currentActivity = null
                        }
                    },
                )
            }
        }
        thread = Thread({
            try {
                val s = ServerSocket()
                s.reuseAddress = true
                s.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT))
                server = s
                while (!Thread.currentThread().isInterrupted) {
                    val socket = s.accept()
                    val worker = Thread({ handle(app, socket) }, "debug-api-client")
                    worker.isDaemon = true
                    worker.start()
                }
            } catch (_: Exception) {
                // 端口被占/进程退出都无所谓，调试服务不是必需品
            }
        }, "debug-api")
        thread!!.isDaemon = true
        thread!!.start()
    }

    private fun handle(ctx: Context, socket: Socket) {
        socket.use { s ->
            try {
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) {
                    respond(s, 400, error("bad request"))
                    return
                }
                val method = parts[0].uppercase()
                val target = parts[1]
                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val i = line.indexOf(':')
                    if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
                }
                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 64 * 1024 * 1024) ?: 0
                val body = if (contentLength > 0) readExactly(input, contentLength) else ByteArray(0)
                val q = target.indexOf('?')
                val path = if (q >= 0) target.substring(0, q) else target
                val query = if (q >= 0) target.substring(q + 1) else ""
                val params = parseQuery(query)

                when {
                    path == "/health" -> respond(s, 200, "{\"ok\":true}")
                    path == "/state" && method == "GET" -> {
                        val pretty = params["pretty"] != "0"
                        respond(s, 200, DebugState.snapshot(pretty))
                    }
                    path == "/sessions" && method == "GET" -> {
                        val sessions = fetchAllSessionsRaw()
                        val out = JSONObject()
                            .put("count", sessions.length())
                            .put("data", sessions)
                        respond(s, 200, if (params["pretty"] == "1") out.toString(2) else out.toString())
                    }
                    path == "/conversations" && method == "GET" -> {
                        val sessions = fetchAllSessionsRaw()
                        val data = JSONArray()
                        for (i in 0 until sessions.length()) {
                            val session = sessions.optJSONObject(i) ?: continue
                            val id = session.optString("id")
                            if (id.isBlank()) continue
                            val messages = fetchAllMessagesRaw(id)
                            data.put(
                                JSONObject()
                                    .put("session", session)
                                    .put("messages", messages),
                            )
                        }
                        val out = JSONObject()
                            .put("count", data.length())
                            .put("data", data)
                        respond(s, 200, if (params["pretty"] == "1") out.toString(2) else out.toString())
                    }
                    path.startsWith("/sessions/") && path.endsWith("/messages") && method == "GET" -> {
                        val rawId = path.removePrefix("/sessions/").removeSuffix("/messages")
                        val id = URLDecoder.decode(rawId, "UTF-8")
                        val messages = fetchAllMessagesRaw(id)
                        val out = JSONObject()
                            .put("sessionID", id)
                            .put("count", messages.length())
                            .put("data", messages)
                        respond(s, 200, if (params["pretty"] == "1") out.toString(2) else out.toString())
                    }
                    path == "/view" && method == "GET" -> {
                        val viewJson = dumpCurrentView()
                        respond(s, 200, viewJson.toString(if (params["pretty"] == "1") 2 else 1))
                    }
                    path == "/screenshot" && method == "GET" -> {
                        val png = captureCurrentWindow()
                        if (png == null) respond(s, 503, error("no active app window"))
                        else respondBytes(s, 200, png, "image/png")
                    }
                    path == "/git" && method == "GET" -> {
                        val dir = params["dir"]
                        val args = params["args"] ?: "status --porcelain=v1 -z"
                        if (dir.isNullOrEmpty()) {
                            respond(s, 400, error("dir required"))
                            return
                        }
                        val command = "cd -- " + quote(dir) + " 2>/dev/null || exit 97; " +
                            "git -c safe.directory='*' " + args + " 2>&1; " +
                            "printf '\\n__RC__:%s\\n' \$?"
                        respond(
                            s, 200,
                            output(LocalRuntime.runInSandbox(ctx, command, 30_000, 4_000_000)),
                        )
                    }
                    path == "/shell" && method == "GET" -> {
                        val command = params["cmd"]
                        if (command.isNullOrEmpty()) {
                            respond(s, 400, error("cmd required"))
                            return
                        }
                        var timeout = 30_000
                        val t = params["timeout"]
                        if (t != null) {
                            timeout = (t.toIntOrNull() ?: 30_000).coerceIn(1_000, 900_000)
                        }
                        respond(
                            s, 200,
                            output(LocalRuntime.runInSandbox(ctx, command, timeout, 12_000_000)),
                        )
                    }
                    // 任意 opencode 后端接口原样转发：/api/session、/api/session/:id/message、
                    // /api/config、/api/fs/... 等，整个服务端数据面对调试 API 透明。
                    (path == "/api" || path.startsWith("/api/")) -> {
                        val proxied = proxyBackend(target, method, body, headers["content-type"])
                        respondBytes(s, proxied.code, proxied.bytes, proxied.contentType)
                    }
                    else -> respond(s, 404, error("not found"))
                }
            } catch (e: Exception) {
                runCatching { respond(s, 500, error(e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    private fun runOnMain(timeoutMs: Long = 3_000, block: () -> Unit): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
            return true
        }
        val latch = CountDownLatch(1)
        val ok = Handler(Looper.getMainLooper()).post {
            try { block() } finally { latch.countDown() }
        }
        return ok && latch.await(timeoutMs, TimeUnit.MILLISECONDS)
    }

    private fun dumpCurrentView(): JSONObject {
        val act = currentActivity?.get()
        val root = JSONObject()
        if (act == null) {
            root.put("error", "no activity")
            return root
        }
        val out = JSONObject()
        root.put("activity", act.javaClass.name)
        root.put("package", act.packageName)
        var width = 0
        var height = 0
        val done = runOnMain {
            val decor = act.window.decorView
            width = decor.width
            height = decor.height
            val tree = JSONArray()
            dumpViewNode(decor, tree, 0, 0, 0)
            out.put("tree", tree)
            // Compose 的文字绘制在 AndroidComposeView 内部，Android View 树里看不到 TextView；
            // 额外尝试读取无障碍节点里的语义文本（有则附带，没有不影响截图/状态接口）。
            runCatching {
                val provider = decor.accessibilityNodeProvider
                if (provider != null) {
                    val node = provider.createAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID)
                    if (node != null) out.put("accessibilityRoot", accessibilityNodeJson(node))
                }
            }
        }
        if (!done) {
            root.put("error", "main thread timeout")
            return root
        }
        root.put("width", width)
        root.put("height", height)
        out.keys().forEach { key -> root.put(key, out.get(key)) }
        return root
    }

    private fun dumpViewNode(v: View, out: JSONArray, left: Int, top: Int, depth: Int) {
        if (depth > 80) return
        val node = JSONObject()
        node.put("class", v.javaClass.simpleName)
        val idName = runCatching {
            if (v.id == View.NO_ID) "" else v.resources.getResourceEntryName(v.id)
        }.getOrDefault("")
        if (idName.isNotBlank()) node.put("id", idName)
        node.put("left", left + v.left)
        node.put("top", top + v.top)
        node.put("width", v.width)
        node.put("height", v.height)
        node.put("visible", v.visibility == View.VISIBLE)
        node.put("clickable", v.isClickable)
        node.put("selected", v.isSelected)
        if (v.contentDescription != null) node.put("desc", v.contentDescription.toString())
        when (v) {
            is TextView -> {
                if (v.text != null) node.put("text", v.text.toString())
                node.put("textSize", v.textSize)
            }
            is ImageView -> node.put("image", v.drawable != null)
        }
        val children = JSONArray()
        if (v is ViewGroup) {
            val l = left + v.left - v.scrollX
            val t = top + v.top - v.scrollY
            for (i in 0 until v.childCount) {
                v.getChildAt(i)?.let { dumpViewNode(it, children, l, t, depth + 1) }
            }
        }
        if (children.length() > 0) node.put("children", children)
        out.put(node)
    }

    private fun accessibilityNodeJson(node: AccessibilityNodeInfo): JSONObject {
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        return JSONObject()
            .put("class", node.className?.toString() ?: "")
            .put("text", node.text?.toString() ?: "")
            .put("desc", node.contentDescription?.toString() ?: "")
            .put("bounds", rect.toShortString())
            .put("clickable", node.isClickable)
            .put("selected", node.isSelected)
    }

    private fun captureCurrentWindow(): ByteArray? {
        val act = currentActivity?.get() ?: return null
        var bitmap: Bitmap? = null
        val done = runOnMain {
            val decor = act.window.decorView
            val w = decor.width
            val h = decor.height
            if (w <= 0 || h <= 0) return@runOnMain
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            // 直接绘制应用自己的 View 树（不抓系统屏幕，不依赖用户正在看哪个界面）。
            Canvas(bmp).also { decor.draw(it) }
            bitmap = bmp
        }
        if (!done) return null
        val bmp = bitmap ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            bmp.recycle()
        }
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var c = input.read()
        if (c < 0) return null
        while (c >= 0 && c != '\n'.code) {
            if (c != '\r'.code) out.write(c)
            if (out.size() > 16384) break
            c = input.read()
        }
        return out.toString("UTF-8")
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(out, off, length - off)
            if (n <= 0) break
            off += n
        }
        return if (off == length) out else out.copyOf(off)
    }

    private fun backendRequest(
        apiPath: String,
        method: String = "GET",
        body: ByteArray? = null,
        contentType: String? = null,
    ): Response {
        val base = DebugState.backendBase().trimEnd('/')
        if (base.isBlank()) return Response(400, error("no backend connected").toByteArray(StandardCharsets.UTF_8))
        val conn = URL(base + apiPath).openConnection() as HttpURLConnection
        conn.connectTimeout = 3_000
        conn.readTimeout = 120_000
        conn.useCaches = false
        conn.instanceFollowRedirects = false
        conn.requestMethod = method
        val pwd = DebugState.backendPassword()
        if (pwd.isNotEmpty()) {
            val auth = Base64.getEncoder().encodeToString(
                ("opencode:$pwd").toByteArray(StandardCharsets.UTF_8),
            )
            conn.setRequestProperty("Authorization", "Basic $auth")
        }
        conn.setRequestProperty("Accept", "application/json")
        if (body != null && body.isNotEmpty() && method != "GET" && method != "HEAD") {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", contentType ?: "application/json")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val bytes = runCatching { stream?.use { it.readBytes() } }.getOrNull() ?: ByteArray(0)
        val respType = conn.contentType ?: "application/json; charset=utf-8"
        conn.disconnect()
        return Response(code, bytes, respType)
    }

    private fun proxyBackend(
        target: String,
        method: String,
        body: ByteArray,
        contentType: String?,
    ): Response {
        // HttpURLConnection 对 PATCH 支持不稳定；调试只读时用 GET，写入用 POST/PUT/DELETE。
        val safeMethod = if (method == "PATCH") "POST" else method
        return backendRequest(target, safeMethod, body.takeIf { it.isNotEmpty() }, contentType)
    }

    private fun parseDataAndCursor(bytes: ByteArray): Pair<JSONArray, String?> {
        val text = bytes.toString(StandardCharsets.UTF_8).trim()
        if (text.isEmpty()) return JSONArray() to null
        val rootObj = runCatching { JSONObject(text) }.getOrNull()
        return if (rootObj != null) {
            val arr = rootObj.optJSONArray("data") ?: JSONArray()
            val next = rootObj.optJSONObject("cursor")?.optString("next")?.takeIf { it.isNotBlank() }
            arr to next
        } else {
            val arr = runCatching { JSONArray(text) }.getOrNull() ?: JSONArray()
            arr to null
        }
    }

    /** 拉取全量会话（默认 + 归档查询都走一遍并按 id 去重）。 */
    private fun fetchAllSessionsRaw(): JSONArray {
        val out = JSONArray()
        val seen = HashSet<String>()
        val queries = listOf("?limit=200", "?limit=200&archived=true")
        for (baseQuery in queries) {
            var cursor: String? = null
            var pages = 0
            while (pages < 200) {
                val q = if (cursor == null) baseQuery
                else "$baseQuery&cursor=" + URLEncoder.encode(cursor, "UTF-8")
                val resp = backendRequest("/api/session$q")
                if (resp.code !in 200..299) break
                val (arr, next) = parseDataAndCursor(resp.bytes)
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    if (id.isNotBlank() && seen.add(id)) out.put(item)
                }
                if (next == null || next == cursor) break
                cursor = next
                pages++
            }
        }
        return out
    }

    /** 拉取某个会话的全部消息（所有分页、所有字段、不截断）。 */
    private fun fetchAllMessagesRaw(sessionID: String): JSONArray {
        val items = ArrayList<JSONObject>()
        var cursor: String? = null
        var pages = 0
        while (pages < 500) {
            val q = if (cursor == null) "?limit=200&order=desc"
            else "?limit=200&cursor=" + URLEncoder.encode(cursor, "UTF-8")
            val resp = backendRequest("/api/session/${URLEncoder.encode(sessionID, "UTF-8")}/message$q")
            if (resp.code !in 200..299) break
            val (arr, next) = parseDataAndCursor(resp.bytes)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { items.add(it) }
            }
            if (next == null || next == cursor) break
            cursor = next
            pages++
        }
        items.sortBy { it.optJSONObject("time")?.optLong("created") ?: 0L }
        return JSONArray(items)
    }

    private fun output(text: String?): String = try {
        JSONObject().put("output", text ?: "").toString()
    } catch (_: Exception) {
        "{\"output\":\"\"}"
    }

    private fun error(message: String): String = try {
        JSONObject().put("error", message).toString()
    } catch (_: Exception) {
        "{\"error\":\"\"}"
    }

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun parseQuery(query: String?): Map<String, String> {
        val out = HashMap<String, String>()
        if (query.isNullOrEmpty()) return out
        for (pair in query.split("&")) {
            val eq = pair.indexOf('=')
            if (eq < 0) continue
            try {
                val key = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val value = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                out[key] = value
            } catch (_: Exception) {
            }
        }
        return out
    }

    private fun respond(socket: Socket, code: Int, body: String) {
        respondBytes(socket, code, body.toByteArray(StandardCharsets.UTF_8), "application/json; charset=utf-8")
    }

    private fun respondBytes(
        socket: Socket,
        code: Int,
        bytes: ByteArray,
        contentType: String = "application/json; charset=utf-8",
    ) {
        try {
            val raw: OutputStream = socket.getOutputStream()
            val head = "HTTP/1.1 $code ${if (code == 200) "OK" else "Error"}\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n"
            raw.write(head.toByteArray(StandardCharsets.UTF_8))
            raw.write(bytes)
            raw.flush()
        } catch (_: Exception) {
        }
    }
}
