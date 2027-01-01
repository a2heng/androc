package com.a2heng.androc

import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/**
 * 生成随 OPENCODE_CONFIG_DIR 加载的额外配置。
 *
 * 只固定 `shell`（前缀里的 bash，已经在 shim 沙箱内）并关闭 autoupdate。
 * 不定义供应商和模型：官方 `opencode` 供应商自带免费模型并会轮换列表，用户自己在 UI 里选。
 *
 * 文件与 opencode.json/opencode.jsonc 分开存，避免覆盖用户其它配置。
 */
object NativeRuntimeConfig {
    private const val TAG = "OpenCodeLocal"

    const val FILE_NAME = "opencode.json"

    private val SHELL_KEY = Pattern.compile("(?m)^\\s*\"shell\"\\s*:")

    /**
     * 把 shell 配置写进 `destDir`（服务端以 OPENCODE_CONFIG_DIR 接收）。
     * 目录与全局配置分开（OPENCODE_CONFIG/OPENCODE_CONFIG_CONTENT 在 serve 1.19.x 不生效），
     * 它最后合并，所以用户已选 shell 时不再注入。
     */
    @JvmStatic
    @Throws(IOException::class)
    fun write(destDir: File, userConfigDir: File, shellPath: String?): File {
        if (!destDir.isDirectory && !destDir.mkdirs() && !destDir.isDirectory) {
            throw IOException("no se pudo crear $destDir")
        }
        // Agent 的 shell 不可配置：用户若保留 /system/bin/sh，opencode 会在 oc-shell 外执行命令，
        // libreadline 的问题就回来了。唯一安全入口是 Androc 生成的跳板。
        val defaultShell = !shellPath.isNullOrEmpty()
        val body = build(if (defaultShell) shellPath else null).toByteArray(StandardCharsets.UTF_8)
        val dest = File(destDir, FILE_NAME)
        val tmp = File(destDir, "$FILE_NAME.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(body)
            out.fd.sync()
        }
        if (!tmp.renameTo(dest)) {
            FileOutputStream(dest).use { out -> out.write(body) }
            tmp.delete()
        }
        dest.setReadable(true, false)
        Log.i(TAG, "config nativa escrita en $dest (shell por defecto=$defaultShell)")
        return dest
    }

    private fun build(shellPath: String?): String = buildString {
        append("{\n")
        append("  \"\$schema\": \"https://opencode.ai/config.json\",\n")
        append("  \"autoupdate\": false")
        if (shellPath != null) {
            append(",\n  \"shell\": ").append(JSONObject.quote(shellPath))
        }
        append("\n}\n")
    }

    /**
     * 用户是否已在某个全局配置里选过 shell。是的话不再注入 `shell`，不强行用我们的。
     */
    private fun hasUserShell(configDir: File): Boolean {
        for (name in arrayOf("config.json", "opencode.json", "opencode.jsonc")) {
            val file = File(configDir, name)
            if (!file.isFile) continue
            val text = read(file)
            if (text == null || text.trim().isEmpty()) continue
            try {
                if (JSONObject(stripJsonc(text)).has("shell")) return true
            } catch (_: Exception) {
                if (SHELL_KEY.matcher(text).find()) return true
            }
        }
        return false
    }

    private fun read(file: File): String? = try {
        FileInputStream(file).use { input: InputStream ->
            val buf = ByteArray(minOf(file.length(), 512L * 1024).toInt())
            var off = 0
            var n = input.read(buf, off, buf.size - off)
            while (off < buf.size && n > 0) {
                off += n
                n = input.read(buf, off, buf.size - off)
            }
            String(buf, 0, off, StandardCharsets.UTF_8)
        }
    } catch (_: Exception) {
        null
    }

    /** 去掉注释和尾逗号，好让 org.json 能解析 JSONC。 */
    private fun stripJsonc(text: String): String {
        val out = StringBuilder(text.length)
        var string = false
        var escape = false
        var line = false
        var block = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'
            if (line) {
                if (c == '\n') {
                    line = false
                    out.append(c)
                }
                i++
                continue
            }
            if (block) {
                if (c == '*' && next == '/') {
                    block = false
                    i++
                }
                i++
                continue
            }
            if (string) {
                out.append(c)
                when {
                    escape -> escape = false
                    c == '\\' -> escape = true
                    c == '"' -> string = false
                }
                i++
                continue
            }
            if (c == '"') {
                string = true
                out.append(c)
                i++
                continue
            }
            if (c == '/' && next == '/') {
                line = true
                i += 2
                continue
            }
            if (c == '/' && next == '*') {
                block = true
                i += 2
                continue
            }
            out.append(c)
            i++
        }
        return out.toString().replace(Regex(",\\s*([}\\]])"), "$1")
    }
}
