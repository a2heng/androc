package com.a2heng.androc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/** 本机 OpenCode 进程的前台宿主。 */
class NativeRuntimeService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null && ACTION_STOP == intent.action) {
            NativeRuntime.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NID, notification("OpenCode 正在启动…"))
        Thread({
            try {
                NativeRuntime.start(applicationContext)
                if (NativeRuntime.awaitReady(applicationContext, 120_000L)) {
                    update("OpenCode 已在本机运行")
                    Log.i(TAG, "ready on 127.0.0.1:" + NativeRuntime.port(applicationContext))
                } else {
                    Log.w(TAG, "health check failed: " + NativeRuntime.logTail(this))
                    update("OpenCode 启动失败")
                    NativeRuntime.stop()
                    stopSelf()
                }
            } catch (e: Exception) {
                Log.w(TAG, "start failed", e)
                update("OpenCode 启动失败")
                stopSelf()
            }
        }, "native-runtime").start()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        NativeRuntime.stop()
        super.onDestroy()
    }

    private fun update(text: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NID, notification(text))
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "本机 OpenCode", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = Intent(this, MobileFrontendActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Androc")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val TAG = "NativeRuntimeService"
        private const val ACTION_START = "com.a2heng.androc.NATIVE_START"
        private const val ACTION_STOP = "com.a2heng.androc.NATIVE_STOP"
        private const val CHANNEL = "native_runtime"
        private const val NID = 2210

        @JvmStatic
        fun start(ctx: Context) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, NativeRuntimeService::class.java).setAction(ACTION_START),
            )
        }

        @JvmStatic
        fun stop(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, NativeRuntimeService::class.java).setAction(ACTION_STOP))
            } catch (_: Exception) {
            }
        }
    }
}
