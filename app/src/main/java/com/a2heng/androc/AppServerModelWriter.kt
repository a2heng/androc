package com.a2heng.androc

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.a2heng.androc.ui.ServerModelWriter
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files

/**
 * Fallback for servers that do not expose the experimental fs.write API:
 * write `model` into the local opencode.json and restart the server.
 *
 * Only valid for the on-device kernel. Remote servers use the HTTP path in
 * `OcClient.setDefaultModel`.
 */
class AppServerModelWriter(ctx: Context) : ServerModelWriter {
    private val ctx: Context = ctx.applicationContext
    private val main = Handler(Looper.getMainLooper())

    override fun setDefaultModel(
        providerID: String,
        modelID: String,
        variant: String?,
        callback: ServerModelWriter.Callback,
    ) {
        Thread({
            var ok = false
            val message: String = try {
                val home = LocalRuntime.homeDir(ctx)
                val value = providerID + "/" + modelID +
                    if (variant.isNullOrEmpty()) "" else "#$variant"
                writeConfig(File(home, ".config/opencode-android/opencode.json"), value)
                writeConfig(File(home, ".config/opencode/opencode.json"), value)
                LocalRuntime.stop()
                LocalServerService.start(ctx)
                ok = true
                "已写入服务器配置，正在重启"
            } catch (t: Throwable) {
                Log.w(TAG, "no se pudo escribir el modelo por defecto", t)
                "写入配置失败：" + t.message
            }
            val result = ok
            main.post { callback.onResult(result, message) }
        }, "server-default-model").start()
    }

    companion object {
        private const val TAG = "OpenCodeLocal"

        @Throws(Exception::class)
        private fun writeConfig(file: File, value: String) {
            val parent = file.parentFile
            if (parent != null && !parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
                throw java.io.IOException("no se pudo crear $parent")
            }
            var json = JSONObject()
            if (file.isFile) {
                try {
                    val raw = String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                    if (raw.trim().isNotEmpty()) json = JSONObject(raw)
                } catch (_: Exception) {
                }
            }
            json.put("model", value)
            FileOutputStream(file).use { out ->
                out.write(json.toString(2).toByteArray(StandardCharsets.UTF_8))
            }
        }
    }
}
