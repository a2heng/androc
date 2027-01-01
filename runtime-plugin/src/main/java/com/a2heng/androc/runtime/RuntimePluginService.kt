package com.a2heng.androc.runtime

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.a2heng.androc.plugin.IRuntimePlugin
import com.a2heng.androc.plugin.IRuntimePluginListener
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Headless runtime plugin service.
 *
 * Current state: binding/metadata skeleton. The syscall-shim/opencode/rootfs code
 * will move here from the old single-app module; until then start() reports
 * that the runtime is not migrated.
 */
class RuntimePluginService : Service() {
    @Volatile
    private var listener: IRuntimePluginListener? = null

    private val binder = object : IRuntimePlugin.Stub() {
        override fun pluginInfo(): String = readAsset("plugin.json")

        override fun start(): String {
            // TODO: migrate LocalRuntime/LocalToolbox here and return the real
            // {"url":"http://127.0.0.1:4096","username":"opencode","password":"…","running":true}
            return "{\"running\":false,\"message\":\"runtime not migrated yet\"}"
        }

        override fun stop() {
            // TODO: stop the runtime process and foreground service.
        }

        override fun connection(): String = "{\"running\":false}"

        override fun pairingLink(): String = ""

        override fun setListener(value: IRuntimePluginListener?) {
            listener = value
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private fun readAsset(name: String): String {
        return try {
            assets.open(name).use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var n = input.read(buf)
                while (n > 0) {
                    out.write(buf, 0, n)
                    n = input.read(buf)
                }
                out.toString(StandardCharsets.UTF_8.name())
            }
        } catch (_: Exception) {
            "{\"id\":\"opencode\",\"name\":\"OpenCode 运行时\",\"version\":\"0.1.0\"}"
        }
    }
}
