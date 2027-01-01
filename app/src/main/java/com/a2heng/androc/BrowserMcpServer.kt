package com.a2heng.androc

import android.content.Context
import android.util.Log
import com.a2heng.androc.ui.data.BrowserBridge
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * 内置浏览器的 MCP 服务（OpenCode 通过 remote MCP 配置调用）。
 *
 * 页面级工具来自 W3C WebMCP：页面通过官方 @w3c/webmcp-polyfill 注册的
 * document.modelContext 工具会被动态映射为 webmcp__<name>，执行时调用
 * document.modelContext.executeTool；同时提供 browser_* 通用浏览器操作工具。
 *
 * 只监听 127.0.0.1:42110，Authorization: Bearer <随机 token>。
 */
object BrowserMcpServer {
    private const val TAG = "BrowserMcp"
    const val PORT = 42110
    const val SERVER_NAME = "androc-web"
    private const val PREFS = "browser_mcp"
    private const val KEY_TOKEN = "token"

    @Volatile
    private var started = false
    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var token: String = ""

    @Synchronized
    fun start(ctx: Context) {
        appContext = ctx.applicationContext
        token = ensureToken(ctx.applicationContext)
        if (started) return
        started = true
        Thread({ loop() }, "browser-mcp").apply {
            isDaemon = true
            start()
        }
    }

    private fun ensureToken(ctx: Context): String {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var t = sp.getString(KEY_TOKEN, null)
        if (t.isNullOrBlank()) {
            val raw = ByteArray(32)
            SecureRandom().nextBytes(raw)
            t = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
            sp.edit().putString(KEY_TOKEN, t).apply()
        }
        return t
    }

    /** 在 OpenCode 的 OPENCODE_CONFIG_DIR 配置里注册本机 MCP 服务器。 */
    @JvmStatic
    fun ensureOpenCodeConfig(dir: File, ctx: Context) {
        try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return
            val tokenValue = ensureToken(ctx.applicationContext)
            val config = File(dir, "opencode.json")
            val root = if (config.isFile) {
                val raw = config.readText(StandardCharsets.UTF_8).trim()
                if (raw.isEmpty()) JSONObject() else JSONObject(raw)
            } else {
                JSONObject()
            }
            val mcp = root.optJSONObject("mcp") ?: JSONObject().also { root.put("mcp", it) }
            val servers = mcp.optJSONObject("servers") ?: JSONObject().also { mcp.put("servers", it) }
            servers.put(
                SERVER_NAME,
                JSONObject()
                    .put("type", "remote")
                    .put("url", "http://127.0.0.1:$PORT/mcp")
                    .put("oauth", false)
                    .put("protocol", "legacy")
                    .put(
                        "headers",
                        JSONObject().put("Authorization", "Bearer $tokenValue"),
                    ),
            )
            val tmp = File(dir, "opencode.json.tmp")
            tmp.writeText(root.toString(2) + "\n", StandardCharsets.UTF_8)
            if (!tmp.renameTo(config)) {
                config.writeText(root.toString(2) + "\n", StandardCharsets.UTF_8)
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "failed to write opencode config", e)
        }
    }

    private fun loop() {
        try {
            ServerSocket(PORT, 16, InetAddress.getByName("127.0.0.1")).use { server ->
                Log.i(TAG, "browser MCP on 127.0.0.1:$PORT/mcp")
                while (true) {
                    val socket = server.accept()
                    Thread({ handle(socket) }, "browser-mcp-conn").start()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "server failed", e)
            started = false
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val out = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.isEmpty()) null else out.toString()
            if (b == '\n'.code) return out.toString().trimEnd('\r')
            out.append(b.toChar())
            if (out.length > 65536) return null
        }
    }

    private fun handle(socket: Socket) {
        try {
            socket.use { s ->
                BufferedInputStream(s.getInputStream()).use { input ->
                    BufferedOutputStream(s.getOutputStream()).use { out ->
                        val requestLine = readLine(input) ?: return
                        val parts = requestLine.split(" ")
                        val method = parts.getOrNull(0)?.uppercase(Locale.US).orEmpty()
                        val target = parts.getOrNull(1).orEmpty()
                        val headers = HashMap<String, String>()
                        var line = readLine(input)
                        while (line != null && line.isNotEmpty()) {
                            val i = line.indexOf(':')
                            if (i > 0) {
                                headers[line.substring(0, i).trim().lowercase(Locale.US)] =
                                    line.substring(i + 1).trim()
                            }
                            line = readLine(input)
                        }
                        val path = target.substringBefore('?')
                        if (path != "/mcp") {
                            respond(out, 404, "application/json", "{\"error\":\"not found\"}")
                            return
                        }
                        val auth = headers["authorization"].orEmpty()
                        if (!constantTimeEquals(auth, "Bearer $token")) {
                            respond(out, 401, "application/json", "{\"error\":\"unauthorized\"}")
                            return
                        }
                        if (method == "GET") {
                            // 不提供服务器主动推送 SSE；MCP Streamable HTTP 可返回 405。
                            respond(out, 405, "application/json", "{\"error\":\"method not allowed\"}", extra = "Allow: POST\r\n")
                            return
                        }
                        if (method != "POST") {
                            respond(out, 405, "application/json", "{\"error\":\"method not allowed\"}")
                            return
                        }
                        val length = headers["content-length"]?.toIntOrNull() ?: 0
                        val bytes = ByteArray(length.coerceIn(0, 4 shl 20))
                        var read = 0
                        while (read < bytes.size) {
                            val n = input.read(bytes, read, bytes.size - read)
                            if (n <= 0) break
                            read += n
                        }
                        val body = String(bytes, 0, read, StandardCharsets.UTF_8)
                        val req = runCatching { JSONObject(body) }.getOrNull()
                        if (req == null) {
                            respond(out, 400, "application/json", "{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}")
                            return
                        }
                        val id = if (req.has("id")) req.opt("id") else null
                        val rpcMethod = req.optString("method")
                        if (rpcMethod.startsWith("notifications/")) {
                            respond(out, 202, "application/json", "")
                            return
                        }
                        val response = dispatch(rpcMethod, req.optJSONObject("params"), id)
                        respond(out, 200, "application/json", response.toString())
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "request failed", e)
        }
    }

    private fun dispatch(method: String, params: JSONObject?, id: Any?): JSONObject {
        val result: Any? = when (method) {
            "initialize" -> {
                val requested = params?.optString("protocolVersion").orEmpty()
                val version = if (requested in setOf("2024-11-05", "2025-03-26", "2025-06-18", "2025-11-25")) {
                    requested
                } else "2025-11-25"
                JSONObject()
                    .put("protocolVersion", version)
                    .put("capabilities", JSONObject().put("tools", JSONObject().put("listChanged", false)))
                    .put("serverInfo", JSONObject().put("name", SERVER_NAME).put("version", "0.1.0"))
            }
            "ping" -> JSONObject()
            "tools/list" -> JSONObject().put("tools", buildTools())
            "tools/call" -> callTool(params ?: JSONObject())
            else -> return jsonRpcError(id, -32601, "Method not found: $method")
        }
        return JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL).put("result", result)
    }

    private fun jsonRpcError(id: Any?, code: Int, message: String): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL)
            .put("error", JSONObject().put("code", code).put("message", message))

    private fun buildTools(): JSONArray {
        val tools = JSONArray()
        fun addTool(name: String, title: String, description: String, schema: JSONObject) {
            tools.put(
                JSONObject()
                    .put("name", name)
                    .put("title", title)
                    .put("description", description)
                    .put("inputSchema", schema),
            )
        }
        addTool(
            "browser_open", "打开网页", "在内置浏览器中打开 URL 并自动加载（http/https）。",
            JSONObject().put("type", "object")
                .put("properties", JSONObject().put("url", JSONObject().put("type", "string")))
                .put("required", JSONArray().put("url")),
        )
        addTool(
            "browser_state", "浏览器状态", "返回内置浏览器当前 URL、标题、前进后退状态。",
            JSONObject().put("type", "object").put("properties", JSONObject()),
        )
        for ((name, title, desc) in listOf(
            Triple("browser_back", "后退", "内置浏览器后退。"),
            Triple("browser_forward", "前进", "内置浏览器前进。"),
            Triple("browser_reload", "刷新", "刷新内置浏览器页面。"),
        )) {
            addTool(
                name, title, desc,
                JSONObject().put("type", "object").put("properties", JSONObject()),
            )
        }
        addTool(
            "browser_eval", "执行页面脚本", "在内置浏览器当前页面执行 JavaScript 表达式（Promise 结果会等待）。",
            JSONObject().put("type", "object")
                .put("properties", JSONObject().put("script", JSONObject().put("type", "string")))
                .put("required", JSONArray().put("script")),
        )
        addTool(
            "browser_click", "点击元素", "点击当前页面中 CSS 选择器匹配的元素。",
            JSONObject().put("type", "object")
                .put("properties", JSONObject().put("selector", JSONObject().put("type", "string")))
                .put("required", JSONArray().put("selector")),
        )
        addTool(
            "browser_fill", "填写输入框", "给当前页面 CSS 选择器匹配的输入元素填值并触发 input/change。",
            JSONObject().put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("selector", JSONObject().put("type", "string"))
                        .put("text", JSONObject().put("type", "string")),
                )
                .put("required", JSONArray().put("selector").put("text")),
        )

        // 官方 WebMCP：读取当前页 document.modelContext.getTools() 并映射成 MCP 工具。
        val wm = callBridgeBlocking(3000) { cb -> BrowserBridge.webMcpList(cb) }
        val envelope = runCatching { JSONObject(wm) }.getOrNull()
        if (envelope?.optBoolean("ok") == true) {
            val value = envelope.optJSONObject("value")
            val list = value?.optJSONArray("tools")
            if (list != null) {
                for (i in 0 until list.length()) {
                    val t = list.optJSONObject(i) ?: continue
                    val name = t.optString("name")
                    if (name.isBlank()) continue
                    val schema = t.optJSONObject("inputSchema")
                        ?: JSONObject().put("type", "object").put("properties", JSONObject())
                    val origin = t.optString("origin")
                    val desc = t.optString("description")
                    tools.put(
                        JSONObject()
                            .put("name", "webmcp__$name")
                            .put("title", t.optString("title").ifBlank { name })
                            .put("description", if (origin.isBlank()) desc else "$desc\n(WebMCP origin: $origin)")
                            .put("inputSchema", schema),
                    )
                }
            }
        }
        return tools
    }

    private fun callTool(params: JSONObject): JSONObject {
        val name = params.optString("name")
        val args = params.optJSONObject("arguments") ?: JSONObject()
        val ctx = appContext
        return try {
            val output: String = when {
                name.startsWith("webmcp__") -> {
                    val toolName = name.removePrefix("webmcp__")
                    val input = args.toString()
                    val raw = callBridgeBlocking(120_000) { cb -> BrowserBridge.webMcpExecute(toolName, input, cb) }
                    val env = JSONObject(raw)
                    if (env.optBoolean("ok")) env.opt("value")?.toString() ?: "null"
                    else throw IllegalStateException(env.optString("error", "WebMCP call failed"))
                }
                name == "browser_open" -> {
                    val url = args.optString("url")
                    if (url.isBlank()) throw IllegalArgumentException("url is required")
                    if (ctx == null) throw IllegalStateException("app context missing")
                    BrowserBridge.open(ctx, url)
                }
                name == "browser_state" -> BrowserBridge.state()
                name == "browser_back" -> BrowserBridge.action("back")
                name == "browser_forward" -> BrowserBridge.action("forward")
                name == "browser_reload" -> BrowserBridge.action("reload")
                name == "browser_eval" -> {
                    val script = args.optString("script")
                    if (script.isBlank()) throw IllegalArgumentException("script is required")
                    val raw = callBridgeBlocking(30_000) { cb -> BrowserBridge.evaluatePromise(script, cb) }
                    val env = JSONObject(raw)
                    if (env.optBoolean("ok")) env.opt("value")?.toString() ?: "null"
                    else throw IllegalStateException(env.optString("error", "eval failed"))
                }
                name == "browser_click" -> {
                    val sel = JSONObject.quote(args.optString("selector"))
                    val script = "(async function(){var el=document.querySelector($sel);if(!el)throw new Error('element not found');el.click();return 'clicked';})()"
                    val raw = callBridgeBlocking(30_000) { cb -> BrowserBridge.evaluatePromise(script, cb) }
                    val env = JSONObject(raw)
                    if (env.optBoolean("ok")) env.opt("value")?.toString() ?: "ok"
                    else throw IllegalStateException(env.optString("error", "click failed"))
                }
                name == "browser_fill" -> {
                    val sel = JSONObject.quote(args.optString("selector"))
                    val text = JSONObject.quote(args.optString("text"))
                    val script = "(async function(){var el=document.querySelector($sel);if(!el)throw new Error('element not found');el.focus();el.value=$text;el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));return 'filled';})()"
                    val raw = callBridgeBlocking(30_000) { cb -> BrowserBridge.evaluatePromise(script, cb) }
                    val env = JSONObject(raw)
                    if (env.optBoolean("ok")) env.opt("value")?.toString() ?: "ok"
                    else throw IllegalStateException(env.optString("error", "fill failed"))
                }
                else -> throw IllegalArgumentException("unknown tool: $name")
            }
            JSONObject()
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", output)))
                .put("isError", false)
        } catch (e: Exception) {
            JSONObject()
                .put(
                    "content",
                    JSONArray().put(JSONObject().put("type", "text").put("text", e.message ?: e.javaClass.simpleName)),
                )
                .put("isError", true)
        }
    }

    private fun callBridgeBlocking(timeoutMs: Long, call: ((String) -> Unit) -> Unit): String {
        val latch = CountDownLatch(1)
        val result = arrayOf("{\"ok\":false,\"error\":\"timeout\"}")
        call { value ->
            result[0] = value
            latch.countDown()
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return result[0]
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))

    private fun respond(
        out: BufferedOutputStream,
        code: Int,
        contentType: String,
        body: String,
        extra: String = "",
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val head = "HTTP/1.1 $code ${reason(code)}\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n" +
            extra +
            "\r\n"
        out.write(head.toByteArray(StandardCharsets.US_ASCII))
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }

    private fun reason(code: Int): String = when (code) {
        200 -> "OK"
        202 -> "Accepted"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        else -> "Error"
    }
}
