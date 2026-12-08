package com.a2heng.androc

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

/** 无 UI 启动（开机、看门狗）+ 看门狗闹钟 + 通知。不引入新依赖。 */
object ServerWatch {
    const val PREF_BOOT = "boot_start"
    const val PREF_WD_MODE = "watchdog_mode" // off|notify|restart
    const val PREF_WD_MIN = "watchdog_min" // 15|30|60
    const val PREF_WD_HOLD = "watchdog_hold"

    internal const val CH = "vigia"
    internal const val NID = 2101
    internal const val CH_UPD = "actualizaciones"
    const val NID_OC = 2102
    const val NID_APP = 2103
    internal const val UPD_REQ = 7
    internal const val HOST = "127.0.0.1"
    internal val PORT: Int = BuildConfig.SERVER_PORT

    @JvmStatic
    fun p(c: Context): SharedPreferences = c.getSharedPreferences("app", Context.MODE_PRIVATE)

    @JvmStatic
    fun bootOn(c: Context): Boolean = try {
        p(c).getBoolean(PREF_BOOT, false)
    } catch (_: Exception) {
        false
    }

    @JvmStatic
    fun wdMode(c: Context): String = try {
        val m = p(c).getString(PREF_WD_MODE, "off")
        if ("notify" == m || "restart" == m) m else "off"
    } catch (_: Exception) {
        "off"
    }

    @JvmStatic
    fun wdMin(c: Context): Int = try {
        val m = p(c).getInt(PREF_WD_MIN, 30)
        if (m == 15 || m == 60) m else 30
    } catch (_: Exception) {
        30
    }

    /** Activity 之外用 ES/EN（接收器没有 T()）。 */
    @JvmStatic
    fun t(c: Context, es: String, en: String): String {
        if (Zh.isZh(c)) return Zh.tr(en)
        try {
            when (p(c).getString("lang", "auto")) {
                "es" -> return es
                "en" -> return en
            }
        } catch (_: Exception) {
        }
        val dl = Locale.getDefault().language
        return if (dl != null && dl.startsWith("es")) es else en
    }

    @JvmStatic
    fun portOpen(): Boolean = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(HOST, PORT), 1500)
            true
        }
    } catch (_: Exception) {
        false
    }

    /** 用内置 runtime 无 UI 启动服务端（开机或看门狗）。 */
    @JvmStatic
    fun startHeadless(ctx: Context): String {
        if (!LocalRuntime.available(ctx)) return "sin-runtime"
        return try {
            LocalServerService.start(ctx)
            "local"
        } catch (e: Exception) {
            "local-fallo:" + e.message
        }
    }

    internal fun wdIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, WatchdogReceiver::class.java)
        var fl = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 31) fl = fl or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, 0, i, fl)
    }

    /** 设置（或 off 时取消）看门狗的非精确闹钟。幂等。 */
    @JvmStatic
    fun arm(ctx: Context) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = wdIntent(ctx)
            try {
                am.cancel(pi)
            } catch (_: Exception) {
            }
            if ("off" == wdMode(ctx)) return
            val interval = wdMin(ctx).toLong() * 60L * 1000L
            am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + interval,
                interval,
                pi,
            )
        } catch (_: Exception) {
        }
    }

    internal fun updIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, UpdateCheckReceiver::class.java)
        var fl = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 31) fl = fl or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, UPD_REQ, i, fl)
    }

    /** 每日更新闹钟（只排一次；由接收器重新排下一次）。
     *  不要每次打开就重排，否则会无限顺延。 */
    @JvmStatic
    fun armUpdateCheck(ctx: Context) {
        try {
            val sp = p(ctx)
            if (sp.getLong("appupd_alarm_at", 0) > System.currentTimeMillis()) return
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = updIntent(ctx)
            val next = System.currentTimeMillis() + AlarmManager.INTERVAL_DAY
            am.set(AlarmManager.RTC_WAKEUP, next, pi)
            sp.edit().putLong("appupd_alarm_at", next).apply()
        } catch (_: Exception) {
        }
    }

    /** 重启后闹钟会丢，即使 prefs 里还有标记。 */
    @JvmStatic
    fun rearmUpdateCheck(ctx: Context) {
        p(ctx).edit().remove("appupd_alarm_at").apply()
        armUpdateCheck(ctx)
    }

    /** 在更新通道发通知。只有真的发出去（权限、通知开关、通道未屏蔽）才返回 true。 */
    @JvmStatic
    fun notifyId(ctx: Context, nid: Int, title: String, text: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            if (!nm.areNotificationsEnabled()) return false
            nm.createNotificationChannel(
                NotificationChannel(CH_UPD, "Actualizaciones", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val cur = nm.getNotificationChannel(CH_UPD)
            if (cur != null && cur.importance == NotificationManager.IMPORTANCE_NONE) return false
            val open = Intent(ctx, MobileFrontendActivity::class.java)
            open.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            var fl = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) fl = fl or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getActivity(ctx, nid, open, fl)
            nm.notify(
                nid,
                NotificationCompat.Builder(ctx, CH_UPD)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build(),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    @JvmStatic
    fun notify(ctx: Context, title: String, text: String) {
        try {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel(CH, "Vigia", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val open = Intent(ctx, MobileFrontendActivity::class.java)
            open.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            var fl = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) fl = fl or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getActivity(ctx, 0, open, fl)
            nm.notify(
                NID,
                NotificationCompat.Builder(ctx, CH)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build(),
            )
        } catch (_: Exception) {
        }
    }
}
