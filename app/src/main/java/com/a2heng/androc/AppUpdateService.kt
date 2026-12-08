package com.a2heng.androc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * 支持 HTTP Range 断点续传的更新 APK 下载。
 *
 * .part 和 .apk 都在 getExternalFilesDir("updates") 里，所以杀掉 App、关屏、
 * 取消安装后再点「更新」都能继续。已经完整且有效的 .apk 不会重复下载。
 */
class AppUpdateService : Service() {
    @Volatile
    private var running = false

    @Volatile
    private var cancelled = false

    @Volatile
    private var active: HttpURLConnection? = null

    @Volatile
    private var currentPart: File? = null

    @Volatile
    private var lastUrl: String? = null

    @Volatile
    private var lastTag: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (ACTION_CANCEL == intent.action) {
            cancelDownload()
            return START_NOT_STICKY
        }
        if (ACTION_DOWNLOAD != intent.action) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        val url = intent.getStringExtra(EXTRA_URL)
        val tag = intent.getStringExtra(EXTRA_TAG)
        if (url.isNullOrEmpty() || tag.isNullOrEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        cancelled = false
        lastUrl = url
        lastTag = tag
        running = true
        startForeground(
            NID,
            notify(ServerWatch.t(this, "Preparando actualización", "Preparing update"), 0, 0, true, false),
        )
        Thread({
            try {
                download(url, tag)
            } catch (t: Throwable) {
                if (!cancelled) {
                    Log.w(TAG, "descarga fallida", t)
                    fail(t.message ?: t.javaClass.simpleName)
                }
            } finally {
                running = false
                stopForeground(
                    if (cancelled) Service.STOP_FOREGROUND_DETACH else Service.STOP_FOREGROUND_REMOVE,
                )
                stopSelf()
            }
        }, "app-update").start()
        return START_NOT_STICKY
    }

    /**
     * 取消正在进行的下载并删掉 .part。已完成的 .apk 不动；
     * 没有完整包时下一次点击从头开始。
     */
    private fun cancelDownload() {
        cancelled = true
        try {
            active?.disconnect()
        } catch (_: Exception) {
        }
        currentPart?.takeIf { it.isFile }?.delete()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager?)?.cancel(NID)
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun download(url: String, tag: String) {
        val dir = getExternalFilesDir("updates")
            ?: throw IOException("sin directorio de updates")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("no se pudo crear updates")
        val apk = File(dir, "launcher-$tag.apk")
        if (isValidApk(apk)) {
            ready(apk, tag)
            return
        }
        val part = File(dir, apk.name + ".part")
        currentPart = part
        var last: IOException? = null
        for (attempt in 0 until MAX_ATTEMPTS) {
            if (cancelled) return
            try {
                if (fetch(url, part)) {
                    if (apk.exists() && !apk.delete()) throw IOException("no se pudo reemplazar el APK")
                    if (!part.renameTo(apk)) throw IOException("no se pudo cerrar el APK")
                    if (!isValidApk(apk)) {
                        // 下错/损坏的包不能留着当「已就绪」。
                        apk.delete()
                        throw IOException("APK inválido")
                    }
                    ready(apk, tag)
                    return
                }
            } catch (e: IOException) {
                last = e
                Log.w(TAG, "intento ${attempt + 1} falló: ${e.message}")
            }
            if (attempt < MAX_ATTEMPTS - 1) {
                try {
                    Thread.sleep(1500L * (attempt + 1))
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
        }
        throw last ?: IOException("descarga incompleta")
    }

    /**
     * 下载/续传。只有 .part 达到服务端宣告的总大小时才返回 true。
     */
    private fun fetch(url: String, part: File): Boolean {
        if (cancelled) return false
        var have = if (part.isFile) part.length() else 0L
        var c: HttpURLConnection? = null
        try {
            c = URL(url).openConnection() as HttpURLConnection
            active = c
            c.instanceFollowRedirects = true
            c.connectTimeout = 20000
            c.readTimeout = 30000
            c.setRequestProperty("User-Agent", "androc")
            c.setRequestProperty("Accept", "application/octet-stream")
            c.setRequestProperty("Accept-Encoding", "identity")
            if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
            val code = c.responseCode
            if (code == 416) {
                // 服务端说 have 之后没有内容：大小一致就是完整，否则重来。
                val total = totalFromRange(c.getHeaderField("Content-Range"))
                if (total > 0 && have >= total) return true
                if (!part.delete()) throw IOException("no se pudo reiniciar")
                have = 0
                return false
            }
            if (code == 200) {
                // 服务端不接受 Range：从头开始。
                have = 0
            } else if (code != 206) {
                throw IOException("HTTP $code")
            }
            val length = c.contentLengthLong
            var total = if (code == 206) totalFromRange(c.getHeaderField("Content-Range")) else length
            if (total <= 0 && length > 0) total = have + length
            c.inputStream.use { input: InputStream ->
                FileOutputStream(part, have > 0).use { out: OutputStream ->
                    val buf = ByteArray(64 * 1024)
                    var done = have
                    var lastTick = 0L
                    var n = input.read(buf)
                    while (n > 0) {
                        if (cancelled) return false
                        out.write(buf, 0, n)
                        done += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTick > 800) {
                            updateProgress(done, total)
                            lastTick = now
                        }
                        n = input.read(buf)
                    }
                }
            }
            if (total > 0) return part.length() == total
            return part.length() > 0 && length < 0
        } finally {
            active = null
            c?.disconnect()
        }
    }

    private fun isValidApk(apk: File): Boolean {
        if (!apk.isFile || apk.length() < 1024 * 1024) return false
        return try {
            val info: PackageInfo? = packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            info != null && packageName == info.packageName
        } catch (_: Exception) {
            false
        }
    }

    private fun ready(apk: File, tag: String) {
        getSharedPreferences("app", MODE_PRIVATE).edit()
            .putString("app_apk", apk.name)
            .putString("app_apk_tag", tag)
            .putLong("app_apk_ready_at", System.currentTimeMillis())
            .apply()
        updateProgress(apk.length(), apk.length())
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager?
        if (nm != null) {
            val open = Intent(this, MobileFrontendActivity::class.java)
                .setAction(MainActivity.ACTION_INSTALL_APK)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getActivity(this, NID, open, flags)
            val n = NotificationCompat.Builder(this, channel())
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(ServerWatch.t(this, "Actualización lista", "Update ready"))
                .setContentText(ServerWatch.t(this, "Toca para instalar ", "Tap to install ") + tag)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            nm.notify(NID, n)
        }
    }

    private fun fail(message: String?) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager? ?: return
        val b = NotificationCompat.Builder(this, channel())
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(ServerWatch.t(this, "Descarga interrumpida", "Download interrupted"))
            .setContentText(message ?: "")
            .setAutoCancel(true)
        val url = lastUrl
        val tag = lastTag
        if (url != null && tag != null) {
            val retry = Intent(this, AppUpdateService::class.java)
                .setAction(ACTION_DOWNLOAD)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_TAG, tag)
            b.addAction(
                android.R.drawable.stat_notify_sync,
                ServerWatch.t(this, "Reintentar", "Retry"),
                pending(retry, 2211),
            )
        }
        nm.notify(NID, b.build())
    }

    private fun updateProgress(done: Long, total: Long) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager? ?: return
        nm.notify(
            NID,
            notify(
                ServerWatch.t(this, "Descargando actualización", "Downloading update"),
                done, total, false, true,
            ),
        )
    }

    private fun pending(intent: Intent, request: Int): PendingIntent {
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getService(this, request, intent, flags)
    }

    private fun channel(): String {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager?
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    ServerWatch.t(this, "Actualizaciones", "Updates"),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        return CHANNEL
    }

    private fun notify(
        title: String,
        done: Long,
        total: Long,
        indeterminate: Boolean,
        ongoing: Boolean,
    ): Notification {
        val b = NotificationCompat.Builder(this, channel())
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        if (ongoing) {
            val cancel = Intent(this, AppUpdateService::class.java).setAction(ACTION_CANCEL)
            b.addAction(
                android.R.drawable.ic_delete,
                ServerWatch.t(this, "Cancelar", "Cancel"),
                pending(cancel, 2212),
            )
        }
        if (total > 0) {
            b.setProgress(1000, (done * 1000 / total).coerceAtMost(1000L).toInt(), false)
            b.setContentText(
                String.format(
                    Locale.US, "%.1f / %.1f MB",
                    done / 1048576.0, total / 1048576.0,
                ),
            )
        } else {
            b.setProgress(0, 0, indeterminate)
        }
        return b.build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_DOWNLOAD = "com.a2heng.androc.APP_UPDATE_DOWNLOAD"
        const val ACTION_CANCEL = "com.a2heng.androc.APP_UPDATE_CANCEL"
        const val EXTRA_URL = "url"
        const val EXTRA_TAG = "tag"
        private const val TAG = "AdiaAppUpdate"
        private const val CHANNEL = "app_update"
        private const val NID = 2210
        private const val MAX_ATTEMPTS = 4

        @JvmStatic
        fun cancel(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, AppUpdateService::class.java).setAction(ACTION_CANCEL))
            } catch (e: Exception) {
                Log.w(TAG, "no se pudo cancelar: $e")
            }
        }

        @JvmStatic
        fun start(ctx: Context, url: String, tag: String) {
            val i = Intent(ctx, AppUpdateService::class.java)
                .setAction(ACTION_DOWNLOAD)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_TAG, tag)
            try {
                ctx.startForegroundService(i)
            } catch (e: Exception) {
                Log.w(TAG, "no se pudo arrancar AppUpdateService: $e")
            }
        }

        private fun totalFromRange(value: String?): Long {
            if (value == null) return 0
            val slash = value.lastIndexOf('/')
            if (slash < 0 || slash + 1 >= value.length) return 0
            return try {
                value.substring(slash + 1).trim().toLong()
            } catch (_: NumberFormatException) {
                0
            }
        }
    }
}
