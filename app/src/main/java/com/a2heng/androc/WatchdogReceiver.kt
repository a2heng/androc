package com.a2heng.androc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 看门狗：端口无响应且没有手动暂停时，提醒或重启服务端。 */
class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
        if (ctx == null) return
        val pr = goAsync()
        Thread {
            try {
                val mode = ServerWatch.wdMode(ctx)
                if ("off" == mode) return@Thread
                if (ServerWatch.portOpen()) return@Thread
                val hold = try {
                    ServerWatch.p(ctx).getBoolean(ServerWatch.PREF_WD_HOLD, false)
                } catch (_: Exception) {
                    false
                }
                if (hold) return@Thread // 手动停止：下次启动前不动
                when (mode) {
                    "notify" -> ServerWatch.notify(
                        ctx,
                        ServerWatch.t(ctx, "Servidor caído", "Server down"),
                        ServerWatch.t(
                            ctx,
                            "Toca para abrir la app y arrancarlo",
                            "Tap to open the app and start it",
                        ),
                    )
                    "restart" -> ServerWatch.startHeadless(ctx)
                }
            } finally {
                pr.finish()
            }
        }.start()
    }
}
