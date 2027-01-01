package com.a2heng.androc

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.a2heng.androc.ui.LocalShellSpawner
import com.a2heng.androc.ui.OpenCodeMobileHost
import com.a2heng.androc.ui.OverlayBubble
import com.a2heng.androc.ui.data.AppBuild
import com.a2heng.androc.ui.data.LocalGitHost
import com.a2heng.androc.ui.data.LocalRuntimeHost
import com.a2heng.androc.ui.data.LocalRuntimeLauncher
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * 内置 Compose 前端（Androc 的 :ui 模块）的轻量宿主。
 *
 * 不加载 WebView 也不加载旧布局：只准备本地 runtime、等服务端响应，然后挂载 Compose UI。
 * 这就是 Androc 的「一个 APK = 后端 + 前端」模式。
 */
class MobileFrontendActivity : AppCompatActivity() {
    private val ui = Handler(Looper.getMainLooper())
    private var mounted = false
    private var starting = false

    @Volatile
    private var preparingCancelled = false
    private var status: TextView? = null
    private var cancelButton: Button? = null
    private var retryAction: (() -> Unit)? = null
    private var notifPermLauncher: ActivityResultLauncher<String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 先铺好 HOME/XDG 目录（含 OpenCode 持久终端状态目录），避免终端 503 ENOENT。
        runCatching { LocalRuntime.ensureRuntimeDirs(this) }
        // 内置浏览器的 MCP 服务（仅 127.0.0.1 + 随机 token，产品功能）。
        BrowserMcpServer.start(this)
        // 临时调试接口：源码只在 debug source set 里；release/localRelease 根本不编译。
        if (BuildConfig.DEBUG) {
            startDebugSurface("com.a2heng.androc.DebugApi")
            startDebugSurface("com.a2heng.androc.AutomationServer")
        }
        if ("mobile" != BuildConfig.UI_MODE) {
            // 兜底：旧的 WebView 前端。
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        // 和独立的 OpenCode Mobile APK 一样：edge-to-edge + adjustNothing；
        // IME 由 Compose 的 imePadding() 处理。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView)?.let { c ->
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
        setContentView(buildLoading())
        // 自更新要选对发行版：ui / oc / apk 分别下载同名 APK。
        AppBuild.flavor = BuildConfig.FLAVOR
        // 悬浮球挂在进程生命周期上：任意 Activity 退到后台都能显示。
        OverlayBubble.install(applicationContext)
        // 连接保活是前台服务：Android 13+ 没有通知权限时通知栏不显示，
        // 部分 ROM 会更快回收进程。登录页的独立客户端会主动申请，这里补齐。
        notifPermLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { }
        requestNotifPermission()
        // 先准备内置包（只解压一次），再显示 UI；本机 server 仍然等用户点
        // 「本机 → 启动并登录」才启动。准备和连接分成两步，各自有固定展示。
        // 每次启动都先 ensure（已解压时立即返回）：保证不会在解压完成前
        // 自动恢复上次的本机连接。
        showPreparation()
    }

    /** 调试类只存在于 debug source set，main 里用反射调用，release 不会引用到类。 */
    private fun startDebugSurface(className: String) {
        runCatching {
            Class.forName(className)
                .getMethod("start", android.content.Context::class.java)
                .invoke(null, this)
        }.onFailure { Log.w("OpenCodeLocal", "debug surface $className unavailable: $it") }
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val sp = getSharedPreferences("app", MODE_PRIVATE)
        if (sp.getBoolean("notif_perm_asked", false)) return
        sp.edit().putBoolean("notif_perm_asked", true).apply()
        try {
            notifPermLauncher?.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (_: Exception) {
        }
    }

    private fun buildLoading(): FrameLayout {
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val background = if (dark) 0xFF0A0A0B.toInt() else 0xFFF5F5F7.toInt()
        val cardColor = if (dark) 0xFF1E1E1E.toInt() else 0xFFFFFFFF.toInt()
        val textColor = if (dark) 0xFFEDEDEF.toInt() else 0xFF141416.toInt()
        val subColor = if (dark) 0xFFA0A0A8.toInt() else 0xFF6B6B73.toInt()

        val root = FrameLayout(this)
        root.setBackgroundColor(background)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.minimumWidth = dp(280)
        card.setPadding(dp(28), dp(26), dp(28), dp(22))
        val bg = GradientDrawable()
        bg.setColor(cardColor)
        bg.cornerRadius = dp(24).toFloat()
        bg.setStroke(dp(1), if (dark) 0x33FFFFFF else 0x1F000000)
        card.background = bg

        val title = TextView(this)
        title.text = "本机 OpenCode"
        title.setTextColor(textColor)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        title.gravity = Gravity.CENTER
        card.addView(title)

        val bar = ProgressBar(this)
        bar.indeterminateDrawable.setTint(if (dark) 0xFFEDEDEF.toInt() else 0xFF16181C.toInt())
        val blp = LinearLayout.LayoutParams(dp(38), dp(38))
        blp.topMargin = dp(18)
        card.addView(bar, blp)

        status = TextView(this).apply {
            text = "正在启动 opencode…"
            setTextColor(subColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        lp.topMargin = dp(12)
        card.addView(status, lp)

        val cancel = Button(this)
        cancel.text = "取消"
        cancel.isAllCaps = false
        cancel.setTextColor(textColor)
        cancel.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (dark) 0xFF2C2C31.toInt() else 0xFFEFEFF2.toInt(),
        )
        cancel.setOnClickListener {
            val retry = retryAction
            if (retry != null) {
                retry.invoke()
            } else {
                preparingCancelled = true
                finish()
            }
        }
        cancelButton = cancel
        val clp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        clp.topMargin = dp(14)
        card.addView(cancel, clp)

        val cardLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        cardLp.gravity = Gravity.CENTER
        cardLp.leftMargin = dp(28)
        cardLp.rightMargin = dp(28)
        root.addView(card, cardLp)
        return root
    }

    private fun dp(v: Int): Int = Math.round(
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics),
    )

    /** 内置 runtime / Android 工具链是否已经解压好。 */
    private fun needsPreparation(): Boolean {
        if ("ui" == BuildConfig.FLAVOR) return false
        val runtime = RuntimeAssets.rootfs(this) != null
        val android = "apk" != BuildConfig.FLAVOR || AndroidAssets.rootfs(this) != null
        val tools = "oc" != BuildConfig.FLAVOR || RuntimeAssets.toolsReady(this)
        val gradle = "apk" != BuildConfig.FLAVOR || GradleSeed.ready(this)
        return !runtime || !android || !tools || !gradle
    }

    /** 首次/升级后：单独的解压页，带取消；完成后再进登录/连接 UI。 */
    private fun showPreparation() {
        // ui flavor 是纯客户端：没有本地 runtime，直接进登录/连接页。
        if ("ui" == BuildConfig.FLAVOR) {
            showFrontend()
            return
        }
        preparingCancelled = false
        retryAction = null
        PrepareProgress.start("正在准备运行环境…")
        setContentView(buildLoading())
        status?.text = PrepareProgress.describe()
        ui.post(object : Runnable {
            override fun run() {
                if (preparingCancelled || mounted) return
                if (retryAction == null) {
                    val desc = PrepareProgress.describe()
                    if (desc.isNotBlank()) status?.text = desc
                }
                ui.postDelayed(this, 400)
            }
        })
        Thread({
            try {
                RuntimeAssets.ensure(this)
                if ("oc" == BuildConfig.FLAVOR) RuntimeAssets.ensureTools(this)
                AndroidAssets.ensure(this)
                if ("apk" == BuildConfig.FLAVOR) GradleSeed.ensure(this)
                if (!preparingCancelled) ui.post { showFrontend() }
            } catch (e: Exception) {
                val raw = e.message ?: e.javaClass.simpleName
                val msg = if (raw.contains("ENOSPC", true) || raw.contains("No space", true) ||
                    raw.contains("space left", true) || raw.contains("磁盘", true)) {
                    "存储空间不足，请清理后重试（$raw）"
                } else raw
                ui.post {
                    if (preparingCancelled) return@post
                    retryAction = { showPreparation() }
                    cancelButton?.text = "重试"
                    status?.text = "准备失败：$msg"
                }
            }
        }, "androc-prepare").start()
    }

    private fun startServerAndShow() {
        if (starting || mounted) return
        starting = true
        LocalServerService.start(this)
        Thread({
            val deadline = System.currentTimeMillis() + HEALTH_TIMEOUT_MS
            var ok = false
            while (System.currentTimeMillis() < deadline) {
                if (probe()) {
                    ok = true
                    break
                }
                try {
                    Thread.sleep(600)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
            val healthy = ok
            ui.post {
                starting = false
                if (healthy) showFrontend()
                else status?.text = "服务没有启动起来，退出重进一次（或查看日志 OpenCodeLocal）"
            }
        }, "mobile-health").start()
    }

    private fun probe(): Boolean {
        var c: HttpURLConnection? = null
        return try {
            c = URL("$URL/api/info").openConnection() as HttpURLConnection
            c.connectTimeout = 1200
            c.readTimeout = 2000
            c.useCaches = false
            val auth = Base64.encodeToString(
                "opencode:${LocalRuntime.serverPassword(this)}".toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP,
            )
            c.setRequestProperty("Authorization", "Basic $auth")
            c.responseCode == 200
        } catch (_: Exception) {
            false
        } finally {
            c?.disconnect()
        }
    }

    private fun showFrontend() {
        if (mounted) return
        mounted = true
        val pwd = LocalRuntime.serverPassword(this)
        try {
            // 把本机组件暴露给共用的登录/设置对话框。
            // oc/apk 自带 runtime；ui 只有下载/解压后才有。
            LocalRuntimeHost.launcher = object : LocalRuntimeLauncher {
                override val installed: Boolean
                    // oc/apk 自带 runtime + OC，永远算已安装；
                    // ui 只有下载/解压后才算。
                    get() = "ui" != BuildConfig.FLAVOR ||
                        RuntimeAssets.available(this@MobileFrontendActivity) ||
                        MuslRootfs.available(this@MobileFrontendActivity)

                override val version: String
                    get() = BuildConfig.OPENCODE_VERSION

                override fun start(onReady: (url: String, password: String) -> Unit, onError: (String) -> Unit) {
                    Thread({
                        LocalServerService.start(this@MobileFrontendActivity)
                        val deadline = System.currentTimeMillis() + HEALTH_TIMEOUT_MS
                        while (System.currentTimeMillis() < deadline) {
                            LocalServerService.resumePending(this@MobileFrontendActivity)
                            if (probe()) {
                                onReady(URL, LocalRuntime.serverPassword(this@MobileFrontendActivity))
                                return@Thread
                            }
                            try {
                                Thread.sleep(600)
                            } catch (_: InterruptedException) {
                                return@Thread
                            }
                        }
                        // 健康检查可能比 OkHttp 严格；到时间也让 connect 试一次，
                        // 避免第一次点“本机”一直空等。
                        onReady(URL, LocalRuntime.serverPassword(this@MobileFrontendActivity))
                    }, "local-launcher").start()
                }

                override fun consoleUrl(): String? =
                    LocalRuntime.pairingUrl(this@MobileFrontendActivity)

                override fun stop() {
                    LocalServerService.stop(this@MobileFrontendActivity)
                }
            }
            // 文件浏览器和终端用真实文件系统：
            // "/" 是 Android 根，"~" 是 App 的 HOME。以前传的是软链 rootfs，
            // 但 v2 服务端不列 symlink，根目录显示为空。
            // 本机 Git：直接在 shim 沙箱里跑 git，不走 OpenCode 的 location 缓存。
            LocalGitHost.runner = { command, timeout ->
                LocalRuntime.runInSandbox(this, command, timeout, 4_000_000)
            }
            LocalRuntime.workspaceDir(this)
            val shell = LocalShellSpawner {
                try {
                    LocalRuntime.localShell(this)
                } catch (t: Throwable) {
                    Log.w(TAG, "no se pudo abrir el shell local: $t")
                    null
                }
            }
            // 默认模型来自服务端；这个 writer 是服务端没有 fs.write 时的本机兜底。
            OpenCodeMobileHost.setServerModelWriter(AppServerModelWriter(this))
            OpenCodeMobileHost.show(
                this, if ("ui" == BuildConfig.FLAVOR) "" else URL, pwd, shell,
                LocalRuntime.homeDir(this).absolutePath,
                true, true,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "frontend Compose fallo; se abre el WebView", t)
            mounted = false
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        // 进程被重建或服务还没就绪时会自动重试。
        // ui 构建永远不启动本机 server。
        // 不在 onResume 自动拉起本机 server；由用户显式启动。
        // 唯一例外：之前后台/锁屏被系统拒绝启动的请求，这里补上。
        LocalServerService.resumePending(this)
    }

    companion object {
        private const val TAG = "OpenCodeLocal"
        private val PORT: Int = BuildConfig.SERVER_PORT
        private val URL: String = "http://127.0.0.1:" + PORT
        private const val HEALTH_TIMEOUT_MS = 25_000L
    }
}
