package com.a2heng.androc.plugin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.a2heng.androc.contracts.RuntimeConnection

/**
 * Bind a headless runtime plugin APK and obtain its loopback connection.
 *
 * Usage from the thin UI host:
 * ```
 * val host = PluginHost.bind(context, "com.a2heng.androc.runtime", callback)
 * host.start()
 * // callback.onConnected(connection) -> show Compose UI
 * ```
 */
class PluginHost private constructor(
    context: Context,
    private val callback: Callback,
) : ServiceConnection {

    interface Callback {
        fun onConnected(connection: RuntimeConnection)

        fun onError(message: String)
    }

    private val ctx: Context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var plugin: IRuntimePlugin? = null

    @Volatile
    private var closed = false
    private var pendingStart: Runnable? = null

    fun start() {
        val task = Runnable {
            val p = plugin
            if (p == null) {
                main.post { callback.onError("运行时插件还没有绑定") }
                return@Runnable
            }
            try {
                val connection = PluginConnection.parse(p.start())
                if (connection.running && connection.url.isNotEmpty()) {
                    val rc = connection.toRuntimeConnection()
                    main.post { callback.onConnected(rc) }
                } else {
                    val message =
                        if (connection.message.isEmpty()) "运行时没有启动" else connection.message
                    main.post { callback.onError(message) }
                }
            } catch (t: Throwable) {
                main.post { callback.onError(t.message ?: t.javaClass.simpleName) }
            }
        }
        if (plugin == null) pendingStart = task
        else Thread(task, "plugin-start").start()
    }

    fun stop() {
        val p = plugin ?: return
        try {
            p.stop()
        } catch (_: Throwable) {
        }
    }

    fun close() {
        closed = true
        try {
            ctx.unbindService(this)
        } catch (_: Exception) {
        }
        plugin = null
    }

    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
        if (closed || service == null) return
        plugin = IRuntimePlugin.Stub.asInterface(service)
        val task = pendingStart
        pendingStart = null
        if (task != null) Thread(task, "plugin-start").start()
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        plugin = null
        if (!closed) main.post { callback.onError("运行时插件连接断开") }
    }

    override fun onBindingDied(name: ComponentName?) {
        onServiceDisconnected(name)
    }

    companion object {
        @JvmStatic
        fun bind(ctx: Context, packageName: String, callback: Callback): PluginHost {
            val host = PluginHost(ctx, callback)
            val intent = Intent(PluginContract.ACTION_BIND).setPackage(packageName)
            val ok = try {
                host.ctx.bindService(intent, host, Context.BIND_AUTO_CREATE)
            } catch (_: Exception) {
                false
            }
            if (!ok) callback.onError("无法绑定运行时插件 $packageName")
            return host
        }
    }
}
