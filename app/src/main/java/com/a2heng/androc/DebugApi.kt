package com.a2heng.androc

import android.content.Context
import com.a2heng.androc.ui.data.DebugState
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * 本机调试 HTTP 服务：只监听 127.0.0.1:42010，供 adb forward 后查询。
 *
 * ```
 * adb forward tcp:42010 tcp:42010
 * curl http://127.0.0.1:42010/state
 * curl -G http://127.0.0.1:42010/git --data-urlencode dir=/path \
 *      --data-urlencode 'args=log --oneline -5'
 * curl -G http://127.0.0.1:42010/shell --data-urlencode 'cmd=git status --short'
 * ```
 *
 * 不暴露密码；只读状态 + 在 proot 里执行命令，方便开发期排查 UI 看不到的内容。
 */
object DebugApi {
    private const val PORT = 42010
    private var server: ServerSocket? = null
    private var thread: Thread? = null

    @Synchronized
    @JvmStatic
    fun start(ctx: Context) {
        if (thread?.isAlive == true) return
        val app = ctx.applicationContext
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
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2 || "GET" != parts[0]) {
                respond(s, 405, error("GET only"))
                return
            }
            val target = parts[1]
            val q = target.indexOf('?')
            val path = if (q >= 0) target.substring(0, q) else target
            val query = if (q >= 0) target.substring(q + 1) else ""
            val params = parseQuery(query)

            when (path) {
                "/health" -> respond(s, 200, "{\"ok\":true}")
                "/state" -> respond(s, 200, DebugState.snapshot(true))
                "/git" -> {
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
                "/shell" -> {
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
                else -> respond(s, 404, error("not found"))
            }
        }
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
        try {
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            val raw: OutputStream = socket.getOutputStream()
            val writer: Writer = OutputStreamWriter(raw, StandardCharsets.UTF_8)
            writer.write("HTTP/1.1 $code ${if (code == 200) "OK" else "Error"}\r\n")
            writer.write("Content-Type: application/json; charset=utf-8\r\n")
            writer.write("Content-Length: ${bytes.size}\r\n")
            writer.write("Connection: close\r\n\r\n")
            writer.flush()
            raw.write(bytes)
            raw.flush()
        } catch (_: Exception) {
        }
    }
}
