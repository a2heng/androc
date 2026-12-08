package com.a2heng.androc

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Androc 和 opencode runtime 的持久日志。
 *
 * 以前「日志」只是一个关掉 App 就清空的 TextView（Next 那一行甚至看不到）。
 * 现在全部写进 `files/logs/androc.log`，到 512 KB 轮转一次，日志对话框可以复制或分享。
 */
object AppLog {
    private const val TAG = "Androc"
    private const val MAX_BYTES = 512L * 1024
    private const val READ_TAIL_BYTES = 200L * 1024
    private val LOCK = Any()

    private var logFile: File? = null
    private var writer: BufferedWriter? = null

    /** 幂等：Activity 和 runtime 都会调用。 */
    @JvmStatic
    fun init(ctx: Context?) {
        if (ctx == null) return
        synchronized(LOCK) {
            if (logFile != null && writer != null) return
            val dir = File(ctx.applicationContext.filesDir, "logs")
            if (!dir.exists() && !dir.mkdirs()) {
                Log.w(TAG, "no se pudo crear $dir")
                return
            }
            logFile = File(dir, "androc.log")
            openWriter()
        }
    }

    private fun openWriter() {
        writer = try {
            BufferedWriter(
                OutputStreamWriter(FileOutputStream(logFile, true), StandardCharsets.UTF_8),
            )
        } catch (e: IOException) {
            Log.w(TAG, "no se pudo abrir el registro: $e")
            null
        }
    }

    private fun rotateIfNeeded() {
        val file = logFile
        if (file == null || !file.exists()) return
        if (file.length() < MAX_BYTES) return
        try {
            writer?.close()
        } catch (_: IOException) {
        }
        writer = null
        val old = File(file.parentFile, "androc.log.1")
        if (old.exists()) old.delete()
        file.renameTo(old)
        openWriter()
    }

    /** 写一行带时间戳的日志，永不抛异常。 */
    @JvmStatic
    fun line(source: String?, message: String?) {
        if (message == null) return
        val clean = message.replace("\r", "")
        synchronized(LOCK) {
            if (logFile == null) return
            rotateIfNeeded()
            if (writer == null) openWriter()
            val w = writer ?: return
            val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            try {
                w.write(stamp)
                w.write(' '.code)
                w.write(source ?: "app")
                w.write(' '.code)
                w.write(clean)
                w.write('\n'.code)
                w.flush()
            } catch (e: IOException) {
                Log.w(TAG, "fallo al escribir el registro: $e")
            }
        }
    }

    @JvmStatic
    fun file(ctx: Context): File? {
        init(ctx)
        return logFile
    }

    /** 日志最后约 200 KB；还没有内容时返回 ""。 */
    @JvmStatic
    fun read(ctx: Context): String {
        init(ctx)
        val f = synchronized(LOCK) { logFile }
        if (f == null || !f.exists()) return ""
        val size = f.length()
        val from = (size - READ_TAIL_BYTES).coerceAtLeast(0)
        val sb = StringBuilder()
        try {
            FileInputStream(f).use { input ->
                var skipped = 0L
                while (skipped < from) {
                    val n = input.skip(from - skipped)
                    if (n <= 0) break
                    skipped += n
                }
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { r ->
                    var line = r.readLine()
                    var first = true
                    while (line != null) {
                        // 按字节截断时开头可能只剩半行
                        if (first && from > 0) {
                            first = false
                            line = r.readLine()
                            continue
                        }
                        first = false
                        sb.append(line).append('\n')
                        line = r.readLine()
                    }
                }
            }
        } catch (e: IOException) {
            return "No se pudo leer el registro: " + e.message
        }
        if (from > 0) sb.insert(0, "…(solo las últimas líneas)…\n")
        return sb.toString()
    }

    @JvmStatic
    fun clear(ctx: Context) {
        init(ctx)
        synchronized(LOCK) {
            try {
                writer?.close()
            } catch (_: IOException) {
            }
            writer = null
            logFile?.takeIf { it.exists() }?.delete()
            openWriter()
        }
    }
}
