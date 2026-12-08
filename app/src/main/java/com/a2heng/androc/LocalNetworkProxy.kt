package com.a2heng.androc

import android.util.Log
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URISyntaxException
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 最小的 HTTP CONNECT 代理，只监听 loopback：让原生 runtime 的 musl 二进制
 * 通过 Android（netd）解析 DNS，而不是直接去读 /etc/resolv.conf（proot 外不存在）。
 *
 * 不解析 TLS：只开 TCP 隧道并转发字节。
 */
object LocalNetworkProxy {
    private const val TAG = "OpenCodeLocal"
    private const val CONNECT_TIMEOUT_MS = 15000
    private const val HEADER_TIMEOUT_MS = 20000
    private const val MAX_HEADER_BYTES = 64 * 1024

    private val LOCK = Any()
    private val SOCKETS: MutableSet<Socket> =
        Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())

    private var server: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var port = 0

    @Volatile
    private var running = false

    /** 在 127.0.0.1 的随机空闲端口启动，返回端口。 */
    @JvmStatic
    @Throws(IOException::class)
    fun start(): Int {
        synchronized(LOCK) {
            val current = server
            if (running && current != null && !current.isClosed) return port
            closeQuietly(current)
            server = null
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 64)
            server = ss
            port = ss.localPort
            running = true
            val t = Thread({ acceptLoop(ss) }, "oc-proxy-accept")
            t.isDaemon = true
            acceptThread = t
            t.start()
            Log.i(TAG, "proxy CONNECT en 127.0.0.1:$port")
            return port
        }
    }

    @JvmStatic
    fun running(): Boolean = synchronized(LOCK) { running }

    @JvmStatic
    fun port(): Int = synchronized(LOCK) { port }

    @JvmStatic
    fun stop() {
        val ss: ServerSocket?
        val t: Thread?
        synchronized(LOCK) {
            running = false
            ss = server
            server = null
            t = acceptThread
            acceptThread = null
            port = 0
        }
        closeQuietly(ss)
        for (s in SOCKETS.toTypedArray()) {
            closeQuietly(s)
            untrack(s)
        }
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(1000)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        Log.i(TAG, "proxy CONNECT detenido")
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running) {
            try {
                val client = ss.accept()
                track(client)
                Thread({
                    try {
                        handle(client)
                    } catch (e: Throwable) {
                        // 一条坏连接不能把整个 App 弄崩。
                        Log.w(TAG, "proxy conexion: $e")
                        closeQuietly(client)
                    }
                }, "oc-proxy-conn").apply {
                    isDaemon = true
                    start()
                }
            } catch (e: IOException) {
                if (running) Log.w(TAG, "proxy accept: ${e.message}")
            }
        }
    }

    private fun handle(client: Socket) {
        var upstream: Socket? = null
        try {
            client.soTimeout = HEADER_TIMEOUT_MS
            client.tcpNoDelay = true
            val input = client.getInputStream()
            val requestLine = readLine(input, 8192)
            if (requestLine.isNullOrEmpty()) return
            val parts = requestLine.trim().split(Regex("\\s+"))
            if (parts.size < 2) {
                error(client, 400, "Bad Request")
                return
            }
            val method = parts[0]
            var target = parts[1]
            var headerBytes = 0
            val headers = ArrayList<String>()
            while (true) {
                val line = readLine(input, 8192) ?: return
                if (line.isEmpty()) break
                headerBytes += line.length
                if (headerBytes > MAX_HEADER_BYTES) {
                    error(client, 431, "Request Header Fields Too Large")
                    return
                }
                headers.add(line)
            }

            if ("CONNECT".equals(method, ignoreCase = true)) {
                val colon = target.lastIndexOf(':')
                if (colon <= 0 || colon == target.length - 1) {
                    error(client, 400, "Bad Request")
                    return
                }
                var host = target.substring(0, colon).trim()
                val targetPort = target.substring(colon + 1).trim().toIntOrNull()
                if (targetPort == null) {
                    error(client, 400, "Bad Request")
                    return
                }
                if (host.isEmpty() || targetPort < 1 || targetPort > 65535) {
                    error(client, 400, "Bad Request")
                    return
                }
                if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length - 1)

                try {
                    upstream = connect(host, targetPort)
                } catch (e: IOException) {
                    Log.d(TAG, "proxy destino $host:$targetPort: ${e.message}")
                    error(client, 502, "Bad Gateway")
                    return
                }
                track(upstream)
                upstream.tcpNoDelay = true

                val out = client.getOutputStream()
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                client.soTimeout = 0
                upstream.soTimeout = 0
                val up = upstream
                startPipe(client, up, "oc-proxy-c2s")
                pipe(up.getInputStream(), out)
                return
            }

            // 普通 HTTP（非 CONNECT）：curl/wget 走 http_proxy 时发绝对 URL。
            // 只改请求行转发到目标；以前直接回 405，网络诊断就失败了。
            val uri: URI = try {
                URI(target)
            } catch (_: URISyntaxException) {
                error(client, 400, "Bad Request")
                return
            }
            if (!"http".equals(uri.scheme, ignoreCase = true)) {
                error(client, 400, "Bad Request")
                return
            }
            var host = uri.host
            if (host.isNullOrEmpty()) {
                error(client, 400, "Bad Request")
                return
            }
            if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length - 1)
            val targetPort = if (uri.port > 0) uri.port else 80
            var path = uri.rawPath
            if (path.isNullOrEmpty()) path = "/"
            if (uri.rawQuery != null) path += "?" + uri.rawQuery

            try {
                upstream = connect(host, targetPort)
            } catch (e: IOException) {
                Log.d(TAG, "proxy destino $host:$targetPort: ${e.message}")
                error(client, 502, "Bad Gateway")
                return
            }
            track(upstream)
            upstream.tcpNoDelay = true

            val req = StringBuilder(256)
            req.append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
            var hasHost = false
            for (h in headers) {
                val lower = h.lowercase(Locale.ROOT)
                if (lower.startsWith("proxy-connection:")) continue
                if (lower.startsWith("connection:")) continue
                if (lower.startsWith("host:")) hasHost = true
                req.append(h).append("\r\n")
            }
            if (!hasHost) req.append("Host: ").append(host).append("\r\n")
            req.append("Connection: close\r\n\r\n")
            val upOut = upstream.getOutputStream()
            upOut.write(req.toString().toByteArray(StandardCharsets.ISO_8859_1))
            upOut.flush()

            client.soTimeout = 0
            upstream.soTimeout = 0
            val up = upstream
            startPipe(client, up, "oc-proxy-c2s")
            pipe(up.getInputStream(), client.getOutputStream())
        } catch (e: Exception) {
            Log.d(TAG, "proxy conexion: ${e.message}")
        } finally {
            closeQuietly(client)
            closeQuietly(upstream)
            untrack(client)
            untrack(upstream)
        }
    }

    /** 复制 客户端 → 目标，结束时关闭目标。 */
    private fun startPipe(client: Socket, up: Socket, name: String) {
        Thread({
            try {
                pipe(client.getInputStream(), up.getOutputStream())
            } catch (_: IOException) {
            } finally {
                // 一个方向关了就把另一个方向也关掉，解开反方向阻塞的线程。
                closeQuietly(up)
            }
        }, name).apply {
            isDaemon = true
            start()
        }
    }

    @Throws(IOException::class)
    private fun connect(host: String, targetPort: Int): Socket {
        var last: IOException? = null
        for (address in InetAddress.getAllByName(host)) {
            val s = Socket()
            try {
                s.connect(InetSocketAddress(address, targetPort), CONNECT_TIMEOUT_MS)
                return s
            } catch (e: IOException) {
                last = e
                closeQuietly(s)
            }
        }
        throw last ?: IOException("sin direccion para $host")
    }

    private fun pipe(input: InputStream, out: OutputStream) {
        val buf = ByteArray(16 * 1024)
        try {
            var n = input.read(buf)
            while (n != -1) {
                out.write(buf, 0, n)
                out.flush()
                n = input.read(buf)
            }
        } catch (_: IOException) {
        }
    }

    @Throws(IOException::class)
    private fun readLine(input: InputStream, max: Int): String? {
        val sb = StringBuilder()
        var b = input.read()
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append((b and 0xff).toChar())
            if (sb.length > max) throw IOException("cabecera demasiado larga")
            b = input.read()
        }
        if (b == -1 && sb.isEmpty()) return null
        return sb.toString()
    }

    private fun error(socket: Socket, code: Int, reason: String) {
        try {
            val out = socket.getOutputStream()
            val body = "$code $reason"
            val text = "HTTP/1.1 $code $reason\r\n" +
                "Content-Type: text/plain; charset=us-ascii\r\n" +
                "Content-Length: ${body.length}\r\n" +
                "Connection: close\r\n\r\n" +
                body
            out.write(text.toByteArray(StandardCharsets.US_ASCII))
            out.flush()
        } catch (_: IOException) {
        }
    }

    private fun track(socket: Socket?) {
        if (socket == null) return
        SOCKETS.add(socket)
        if (!running) {
            untrack(socket)
            closeQuietly(socket)
        }
    }

    private fun untrack(socket: Socket?) {
        if (socket != null) SOCKETS.remove(socket)
    }

    private fun closeQuietly(socket: ServerSocket?) {
        try {
            socket?.close()
        } catch (_: IOException) {
        }
    }

    private fun closeQuietly(socket: Socket?) {
        try {
            socket?.close()
        } catch (_: IOException) {
        }
    }
}
