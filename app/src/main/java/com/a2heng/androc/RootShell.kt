package com.a2heng.androc

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * 「普通」root：用系统自带的 su（Magisk/KernelSU 弹它们自己的授权框），
 * 扩大 agent 能干的事。不需要 manifest 权限，也不需要自带二进制。
 */
object RootShell {
    private const val TAG = "OpenCodeRoot"
    private val PATHS = arrayOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/product/bin/su", "/system_ext/bin/su", "/vendor/bin/su",
        "/debug_ramdisk/su", "/apex/com.android.sbin/su",
    )

    /** root 管理器包名，按优先级排序。 */
    private val MANAGERS = arrayOf(
        "com.topjohnwu.magisk", "me.weishu.kernelsu", "me.bmax.apatch",
    )

    @Volatile
    private var granted: Boolean? = null

    @Volatile
    private var resolved: String? = null

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("app", Context.MODE_PRIVATE)

    @JvmStatic
    fun enabled(c: Context): Boolean = try {
        prefs(c).getBoolean("root_use", true)
    } catch (_: Exception) {
        true
    }

    @JvmStatic
    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("root_use", on).apply()
        if (!on) granted = false
    }

    @JvmStatic
    fun suPath(): String? = PATHS.firstOrNull { File(it).isFile }

    /** 用 App 进程的 PATH 解析 "su"（Magisk 会放进去）。 */
    @Synchronized
    private fun resolveSu(): String? {
        resolved?.let { return it.ifEmpty { null } }
        resolved = ""
        try {
            val p = ProcessBuilder("/system/bin/sh", "-c", "command -v su")
                .redirectErrorStream(true).start()
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(p.inputStream, StandardCharsets.UTF_8)).use { r ->
                var l = r.readLine()
                while (l != null) {
                    sb.append(l)
                    l = r.readLine()
                }
            }
            p.waitFor(3, TimeUnit.SECONDS)
            val out = sb.toString().trim()
            if (out.startsWith("/")) resolved = out
            if (resolved!!.isEmpty()) Log.i(TAG, "sin su en PATH")
        } catch (e: Exception) {
            Log.w(TAG, "resolveSu: $e")
        }
        return resolved?.ifEmpty { null }
    }

    @JvmStatic
    fun available(): Boolean = suPath() != null || resolveSu() != null

    private fun suCmd(): String = suPath() ?: resolved?.takeIf { it.isNotEmpty() } ?: "su"

    private fun installed(c: Context, pkg: String): Boolean = try {
        c.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    /** 有没有装 root 管理器（Magisk、KernelSU 或 APatch）。 */
    @JvmStatic
    fun managerAvailable(c: Context): Boolean = MANAGERS.any { installed(c, it) }

    /** Magisk 的 versionCode，没装返回 0。 */
    @JvmStatic
    fun magiskVersion(c: Context): Int = try {
        c.packageManager.getPackageInfo("com.topjohnwu.magisk", 0).versionCode
    } catch (_: Exception) {
        0
    }

    /** Magisk 31.1 之前：保留响应式提示，没有 + 按钮。 */
    @JvmStatic
    fun magiskLegacy(c: Context): Boolean {
        val v = magiskVersion(c)
        return v in 1 until 31100
    }

    /**
     * 打开 root 管理器去授权。Magisk 31.1+ 打开 App 时不再询问，
     * 要在 Superuser 里手动给（+）。没有可打开的管理器时返回 false。
     */
    @JvmStatic
    fun openManager(c: Context): Boolean {
        if (installed(c, "com.topjohnwu.magisk")) {
            try {
                val i = Intent()
                i.setClassName("com.topjohnwu.magisk", "com.topjohnwu.magisk.ui.MainActivity")
                i.putExtra("section", "superuser")
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(i)
                return true
            } catch (e: Exception) {
                Log.w(TAG, "openManager Magisk: $e")
            }
        }
        // KernelSU / APatch：su 主界面本来就列出 App。
        for (pkg in MANAGERS) {
            try {
                val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: continue
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(i)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /** 不请求任何东西时的状态：no | off | idle | on | denied。 */
    @JvmStatic
    fun state(c: Context): String {
        if (!available()) return "no"
        if (!enabled(c)) return "off"
        return when (granted) {
            null -> "idle"
            true -> "on"
            false -> "denied"
        }
    }

    /** 请求 su 权限（每个会话一次）并缓存结果。 */
    @Synchronized
    @JvmStatic
    fun request(c: Context): Boolean {
        if (!enabled(c) || !available()) {
            granted = false
            return false
        }
        val out = runSu("id", 20000)
        val ok = out != null && out.contains("uid=0")
        granted = ok
        Log.i(TAG, "su " + if (ok) "concedido" else "denegado/sin respuesta")
        return ok
    }

    @JvmStatic
    fun isGranted(c: Context): Boolean {
        if (granted == true) return true
        return request(c)
    }

    /** 以 root 执行命令；没权限时返回 null。 */
    @JvmStatic
    fun run(c: Context, cmd: String, timeoutMs: Int): String? {
        if (!enabled(c) || !available()) return null
        if (!isGranted(c)) return null
        return runSu(cmd, timeoutMs)
    }

    private fun runSu(cmd: String, timeoutMs: Int): String? {
        val su = suCmd()
        var p: Process? = null
        try {
            p = ProcessBuilder(su, "-c", cmd).redirectErrorStream(true).start()
            val proc = p
            val sb = StringBuilder()
            val reader = Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream, StandardCharsets.UTF_8)).use { r ->
                        var l = r.readLine()
                        while (l != null) {
                            synchronized(sb) { sb.append(l).append('\n') }
                            l = r.readLine()
                        }
                    }
                } catch (_: Exception) {
                }
            }, "su-reader")
            reader.isDaemon = true
            reader.start()
            val done = p.waitFor(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            if (!done) {
                p.destroy()
                Log.w(TAG, "su sin respuesta en $timeoutMs ms")
                return null
            }
            reader.join(1500)
            synchronized(sb) { return sb.toString().trim() }
        } catch (e: Exception) {
            Log.w(TAG, "su fallo: $e")
            return null
        } finally {
            p?.destroy()
        }
    }
}
