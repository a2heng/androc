package com.a2heng.androc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 开机时：重新武装看门狗，并在用户开启时启动服务端。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
        if (ctx == null || intent == null || Intent.ACTION_BOOT_COMPLETED != intent.action) return
        ServerWatch.arm(ctx)
        ServerWatch.rearmUpdateCheck(ctx)
        if (!ServerWatch.bootOn(ctx)) return
        val pr = goAsync()
        Thread {
            try {
                ServerWatch.startHeadless(ctx)
            } finally {
                pr.finish()
            }
        }.start()
    }
}
