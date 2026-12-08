package com.a2heng.androc

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * 原生 runtime：用 musl loader 启动已安装的 OpenCode pack。
 *
 * 不走 proot、不用 Termux 前缀。loader 在 nativeLibraryDir（唯一可执行的位置），
 * 二进制在 files/runtime/<version>/opencode，UI 拿到的是和远程服务一样的 URL+密码。
 */
object NativeRuntime {
    private const val TAG = "NativeRuntime"

    private var process: Process? = null
    private var runningVersion: String? = null

    @JvmStatic
    fun installedBinary(ctx: Context): File? {
        val dirs = File(ctx.filesDir, "runtime").listFiles() ?: return null
        var best: File? = null
        var bestVersion = ""
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            val bin = File(dir, "opencode")
            if (!bin.isFile || bin.length() < 10L * 1024 * 1024) continue
            val v = dir.name
            if (best == null || compareVersion(v, bestVersion) > 0) {
                best = bin
                bestVersion = v
            }
        }
        return best
    }

    @JvmStatic
    fun installed(ctx: Context): Boolean = installedBinary(ctx) != null

    @JvmStatic
    fun installedVersion(ctx: Context): String? {
        val bin = installedBinary(ctx) ?: return null
        return bin.parentFile?.name
    }

    @Synchronized
    @JvmStatic
    fun running(): Boolean = process?.isAlive == true

    @Synchronized
    @JvmStatic
    @Throws(IOException::class)
    fun start(ctx: Context): Boolean {
        val app = ctx.applicationContext
        val bin = installedBinary(app) ?: throw IOException("OpenCode 组件未安装")
        val want = installedVersion(app)
        if (running() && want != null && want == runningVersion) return true
        if (running()) stop()
        killStale(app)

        val nd = File(app.applicationInfo.nativeLibraryDir)
        val musl = File(nd, "libld_musl.so")
        if (!musl.isFile) throw IOException("缺少 musl loader")

        val home = app.filesDir
        val lib = File(home, "lib")
        val config = File(home, ".config/opencode")
        val tmp = File(app.cacheDir, "tmp")
        val logs = File(home, "logs")
        for (d in arrayOf(lib, config, tmp, logs)) {
            if (!d.isDirectory && !d.mkdirs()) throw IOException("无法创建 $d")
        }
        copy(File(nd, "libstdcxx.so"), File(lib, "libstdc++.so.6"))
        copy(File(nd, "libgcc_s.so"), File(lib, "libgcc_s.so.1"))

        val password = LocalRuntime.serverPassword(app)
        val port = port(app)
        val proxyPort = LocalNetworkProxy.start()
        val libPath = lib.absolutePath + ":" + nd.absolutePath
        val log = File(logs, "native-runtime.log")
        // 不要把上一次失败的文字带进对话框。
        FileOutputStream(log).use { }

        val cmd = listOf(
            musl.absolutePath,
            "--library-path", libPath,
            bin.absolutePath,
            "serve",
            "--hostname", "127.0.0.1",
            "--port", port.toString(),
            "--print-logs",
            "--log-level", "info",
        )

        val pb = ProcessBuilder(cmd)
        pb.directory(home)
        pb.redirectErrorStream(true)
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(log))
        val env = pb.environment()
        env.clear()
        env["HOME"] = home.absolutePath
        env["PWD"] = home.absolutePath
        env["TMPDIR"] = tmp.absolutePath
        env["PATH"] = "/system/bin"
        env["LANG"] = "C.UTF-8"
        env["OPENCODE_CONFIG_DIR"] = config.absolutePath
        env["OPENCODE_DISABLE_AUTOUPDATE"] = "1"
        env["OPENCODE_SERVER_USERNAME"] = "opencode"
        env["OPENCODE_SERVER_PASSWORD"] = password
        env["OPENCODE_PASSWORD"] = password
        val proxy = "http://127.0.0.1:$proxyPort"
        env["HTTP_PROXY"] = proxy
        env["HTTPS_PROXY"] = proxy
        env["http_proxy"] = proxy
        env["https_proxy"] = proxy
        env["ALL_PROXY"] = proxy
        env["NO_PROXY"] = "127.0.0.1,localhost"
        env["no_proxy"] = "127.0.0.1,localhost"
        Log.i(TAG, "starting $bin v${installedVersion(app)} proxy=$proxy")

        process = pb.start()
        runningVersion = want
        return true
    }

    @Synchronized
    @JvmStatic
    fun stop() {
        process?.let { p ->
            p.destroy()
            try {
                p.waitFor()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            if (p.isAlive) p.destroyForcibly()
        }
        process = null
        runningVersion = null
        LocalNetworkProxy.stop()
    }

    /** 阻塞式健康等待；在工作线程里调用。 */
    @JvmStatic
    fun awaitReady(ctx: Context, timeoutMs: Long): Boolean {
        val app = ctx.applicationContext
        val password = LocalRuntime.serverPassword(app)
        val port = port(app)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (!running()) return false
            if (healthy(port, password)) return true
            try {
                Thread.sleep(600)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
        return false
    }

    @JvmStatic
    fun logTail(ctx: Context?): String {
        if (ctx == null) return ""
        val log = File(ctx.filesDir, "logs/native-runtime.log")
        if (!log.isFile) return ""
        return try {
            FileInputStream(log).use { input ->
                val all = ByteArray(minOf(log.length(), 8192L).toInt())
                var off = 0
                while (off < all.size) {
                    val n = input.read(all, off, all.size - off)
                    if (n < 0) break
                    off += n
                }
                val text = String(all, 0, off, StandardCharsets.UTF_8)
                if (text.length > 1200) text.substring(text.length - 1200) else text
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun healthy(port: Int, password: String): Boolean {
        var c: HttpURLConnection? = null
        return try {
            c = URL("http://127.0.0.1:$port/api/info").openConnection() as HttpURLConnection
            c.connectTimeout = 1200
            c.readTimeout = 2000
            c.useCaches = false
            val auth = Base64.encodeToString(
                "opencode:$password".toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP,
            )
            c.setRequestProperty("Authorization", "Basic $auth")
            c.responseCode == 200
        } catch (_: Exception) {
            false
        } finally {
            c?.disconnect()
        }
    }

    @JvmStatic
    fun port(ctx: Context): Int {
        val sp: SharedPreferences = ctx.getSharedPreferences("native_runtime", Context.MODE_PRIVATE)
        val saved = sp.getInt("port", 0)
        if (saved > 0) return saved
        val picked = pickFreePort()
        sp.edit().putInt("port", picked).apply()
        return picked
    }

    private fun pickFreePort(): Int {
        for (p in 4098 until 4200) {
            try {
                ServerSocket(p).use { return p }
            } catch (_: Exception) {
            }
        }
        return try {
            ServerSocket(0).use { it.localPort }
        } catch (_: Exception) {
            4098
        }
    }

    /** 杀掉旧 APK/安装留下的 opencode 进程。 */
    private fun killStale(ctx: Context) {
        val needle = File(ctx.filesDir, "runtime").absolutePath
        val procs = File("/proc").listFiles() ?: return
        for (dir in procs) {
            if (!dir.isDirectory || !dir.name.matches(Regex("\\d+"))) continue
            val pid = dir.name.toIntOrNull() ?: continue
            if (pid == android.os.Process.myPid()) continue
            val cmdline = File(dir, "cmdline")
            try {
                FileInputStream(cmdline).use { input ->
                    val buf = ByteArray(512)
                    val n = input.read(buf)
                    if (n <= 0) return@use
                    val cmd = String(buf, 0, n, StandardCharsets.UTF_8)
                    if (cmd.contains(needle) && cmd.contains("opencode")) {
                        android.os.Process.killProcess(pid)
                        Log.i(TAG, "killed stale $pid")
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    @Throws(IOException::class)
    private fun copy(src: File, dst: File) {
        if (!src.isFile) throw IOException("缺少 ${src.name}")
        if (dst.isFile && dst.length() == src.length()) return
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { out ->
                val buf = ByteArray(1 shl 16)
                var n = input.read(buf)
                while (n > 0) {
                    out.write(buf, 0, n)
                    n = input.read(buf)
                }
            }
        }
    }

    private fun compareVersion(a: String, b: String): Int {
        val x = a.split(Regex("[.-]"))
        val y = b.split(Regex("[.-]"))
        for (i in 0 until maxOf(x.size, y.size)) {
            val xi = if (i < x.size) parseInt(x[i]) else 0
            val yi = if (i < y.size) parseInt(y[i]) else 0
            if (xi != yi) return xi.compareTo(yi)
        }
        return 0
    }

    private fun parseInt(s: String): Int =
        s.replace(Regex("[^0-9].*$"), "").toIntOrNull() ?: 0
}
