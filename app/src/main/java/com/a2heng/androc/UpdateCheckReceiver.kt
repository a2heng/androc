package com.a2heng.androc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 每天检查一次 launcher 的更新（runtime 的更新在 APK 里，不在这里查）。 */
class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
        if (ctx == null) return
        if (intent != null && Intent.ACTION_BOOT_COMPLETED == intent.action) {
            ServerWatch.rearmUpdateCheck(ctx)
            return
        }
        ServerWatch.armUpdateCheck(ctx)
        val pr = goAsync()
        Thread {
            try {
                val rel = UpdateCheck.launcherRelease()
                val cur = UpdateCheck.appVersion(ctx)
                if (rel != null && cur.isNotEmpty() && UpdateCheck.cmpVer(rel[0], cur) > 0 &&
                    rel[0] != UpdateCheck.p(ctx).getString("appupd_notified", "")
                ) {
                    if (
                        ServerWatch.notifyId(
                            ctx, ServerWatch.NID_APP,
                            ServerWatch.t(ctx, "Nueva versión de la app", "New app version"),
                            ServerWatch.t(ctx, "Disponible ", "Available ") + rel[0] +
                                ServerWatch.t(
                                    ctx,
                                    ": abre la app para descargarla",
                                    ": open the app to download it",
                                ),
                        )
                    ) {
                        UpdateCheck.p(ctx).edit().putString("appupd_notified", rel[0]).apply()
                    }
                }
            } catch (_: Exception) {
            } finally {
                pr.finish()
            }
        }.start()
    }
}
