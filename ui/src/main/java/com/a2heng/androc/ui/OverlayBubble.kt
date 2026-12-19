package com.a2heng.androc.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.graphics.toArgb
import com.a2heng.androc.ui.ui.themeAccentColor
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 系统悬浮窗（SYSTEM_ALERT_WINDOW）：离开 App 后显示一个圆形悬浮球，
 * 点击回 App，可拖动。
 *
 * 只有一个静态的极简图标（桌面图标的抽象：手机轮廓 + 终端提示符），
 * 单色、无状态文字/状态点；除了背景色、线条色和透明度，不做任何变化，
 * 尽量轻量、少资源占用。
 *
 * 持有一个常驻的悬浮 View 是有意的（它要跨 Activity 存活），`hide()` 会把所有
 * View/Context 引用清空，所以只在悬浮球显示期间存在，不构成真正的泄漏。
 */
@SuppressLint("StaticFieldLeak")
object OverlayBubble {

    private var view: View? = null
    private var iconView: ImageView? = null
    private var bubbleContainer: FrameLayout? = null
    private var windowManager: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())
    // 记住最近一次布局/拖动时的屏幕尺寸，旋转后用它把旧位置换算成相对位置。
    private var lastScreenW = 0
    private var lastScreenH = 0
    private var displayListener: DisplayManager.DisplayListener? = null
    private var displayManager: DisplayManager? = null
    // 可达区内的相对位置：旋转前后保持同一个相对位置。
    private var relX = Float.NaN
    private var relY = Float.NaN

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    private var installed = false

    /**
     * 进程级生命周期：最后一个 Activity 停下就显示，任意 Activity 回到前台就隐藏。
     * 用自己的计数而不是 ProcessLifecycleOwner：后者从 onStop 到 ON_STOP 有约
     * 700ms 的防旋转延迟，这里退出应用就立即出现。
     */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val application = app as? android.app.Application ?: return
        application.registerActivityLifecycleCallbacks(
            object : android.app.Application.ActivityLifecycleCallbacks {
                private var started = 0

                override fun onActivityStarted(activity: android.app.Activity) {
                    started++
                    hide()
                }

                override fun onActivityStopped(activity: android.app.Activity) {
                    started = (started - 1).coerceAtLeast(0)
                    if (started > 0) return
                    val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
                    if (prefs.getBoolean("overlay_bubble", false) && canShow(app)) show(app)
                }

                override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: Bundle?) {}
                override fun onActivityResumed(activity: android.app.Activity) {}
                override fun onActivityPaused(activity: android.app.Activity) {}
                override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: android.app.Activity) {}
            },
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(context: Context) {
        if (!canShow(context) || view != null) return
        val app = context.applicationContext
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val density = app.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val size = dp(BUBBLE_DP)
        val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
        val night = (app.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val style = prefs.getString("overlay_style", "follow") ?: "follow"
        val (bubbleColor, iconColor) = styleColors(style, night, prefs, app)
        val borderColor = if (night) 0x33FFFFFF else 0x1F000000
        val alpha = opacityValue(prefs.getString("overlay_opacity", "semi"))

        val bubble = FrameLayout(app).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bubbleColor)
                setStroke(dp(1), borderColor)
            }
            this.alpha = alpha
        }
        bubbleContainer = bubble
        val icon = ImageView(app).apply {
            setImageResource(R.drawable.ic_bubble_app)
            setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Androc"
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        iconView = icon
        bubble.addView(icon, FrameLayout.LayoutParams(size, size))

        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val (screenW, screenH) = screenSize(app)
            x = prefs.getInt("overlay_x", screenW - dp(66))
            y = prefs.getInt("overlay_y", dp(240))
            clamp(screenW, screenH, bubble, this)
        }
        relX = prefs.getFloat("overlay_rel_x", Float.NaN)
        relY = prefs.getFloat("overlay_rel_y", Float.NaN)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        bubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) dragged = true
                    lp.x = startX + dx.toInt()
                    lp.y = startY + dy.toInt()
                    val (screenW, screenH) = screenSize(app)
                    clamp(screenW, screenH, bubble, lp)
                    runCatching { wm.updateViewLayout(bubble, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        openApp(app)
                    } else {
                        val (screenW, screenH) = screenSize(app)
                        saveRelative(app, bubble, lp, screenW, screenH)
                    }
                    true
                }
                else -> false
            }
        }

        view = bubble
        runCatching { wm.addView(bubble, lp) }
            .onFailure { android.util.Log.w("AndrocOverlay", "addView failed", it) }
        bubble.post {
            val (screenW, screenH) = screenSize(app)
            lastScreenW = screenW
            lastScreenH = screenH
            if (relX.isNaN() || relY.isNaN()) {
                clamp(screenW, screenH, bubble, lp)
            } else {
                place(bubble, lp, screenW, screenH, relX, relY)
            }
            saveRelative(app, bubble, lp, screenW, screenH)
            runCatching { wm.updateViewLayout(bubble, lp) }
        }
        // 旋转/分屏时窗口尺寸会变：把旧的可达区相对位置映射到新可达区。
        // 用 DisplayManager 而不是 resources：App 在后台时 resources 可能还没跟上旋转。
        val manager = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        displayManager = manager
        if (manager != null) {
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {}
                override fun onDisplayRemoved(displayId: Int) {}
                override fun onDisplayChanged(displayId: Int) {
                    if (displayId == Display.DEFAULT_DISPLAY) {
                        handler.post { remapForNewScreen(app, bubble, lp, wm) }
                    }
                }
            }
            manager.registerDisplayListener(listener, handler)
            displayListener = listener
        }
    }

    fun hide() {
        val v = view ?: return
        displayListener?.let { l -> runCatching { displayManager?.unregisterDisplayListener(l) } }
        displayListener = null
        displayManager = null
        view = null
        iconView = null
        bubbleContainer = null
        runCatching { windowManager?.removeView(v) }
        windowManager = null
    }

    /**
     * 可达区 = 屏幕去掉底栏和四周留白后的范围。
     *
     * 留白按屏幕尺寸的比例算（不是固定 dp）：横竖屏两个矩形保持同一比例，
     * 球在矩形里的相对位置映射到屏幕上就是同一个视觉位置。
     */
    private fun insetX(screenW: Int): Int = (screenW * MARGIN_FRACTION).roundToInt()

    private fun insetTop(screenH: Int): Int = (screenH * TOP_FRACTION).roundToInt()

    private fun insetBottom(screenH: Int): Int = (screenH * BOTTOM_FRACTION).roundToInt()

    private fun bubblePx(v: View): Int =
        (BUBBLE_DP * v.resources.displayMetrics.density).roundToInt()

    /** 安全区：四边按比例留出距离，避免拖到屏幕外或被状态栏/导航栏吃掉。 */
    private fun clamp(screenW: Int, screenH: Int, v: View, lp: WindowManager.LayoutParams) {
        val b = bubblePx(v)
        val margin = insetX(screenW)
        val top = insetTop(screenH)
        val bottom = insetBottom(screenH)
        val maxX = (screenW - b - margin).coerceAtLeast(margin)
        val maxY = (screenH - b - bottom).coerceAtLeast(top)
        lp.x = lp.x.coerceIn(margin, maxX)
        lp.y = lp.y.coerceIn(top, maxY)
    }

    private fun relOf(value: Int, min: Int, max: Int): Float =
        if (max > min) ((value - min).toFloat() / (max - min)).coerceIn(0f, 1f) else 0f

    private fun absOf(rel: Float, min: Int, max: Int): Int =
        (min + rel * (max - min)).roundToInt().coerceIn(min, max)

    /** 保存成可达区内的相对位置；绝对坐标继续写，旧版本/旧数据仍能读。 */
    private fun saveRelative(
        app: Context,
        v: View,
        lp: WindowManager.LayoutParams,
        screenW: Int,
        screenH: Int,
    ) {
        val b = bubblePx(v)
        relX = relOf(lp.x, insetX(screenW), screenW - insetX(screenW) - b)
        relY = relOf(lp.y, insetTop(screenH), screenH - insetBottom(screenH) - b)
        app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE).edit()
            .putFloat("overlay_rel_x", relX)
            .putFloat("overlay_rel_y", relY)
            .putInt("overlay_x", lp.x)
            .putInt("overlay_y", lp.y)
            .apply()
        lastScreenW = screenW
        lastScreenH = screenH
    }

    private fun place(
        v: View,
        lp: WindowManager.LayoutParams,
        screenW: Int,
        screenH: Int,
        rx: Float,
        ry: Float,
    ) {
        val b = bubblePx(v)
        lp.x = absOf(rx.coerceIn(0f, 1f), insetX(screenW), screenW - insetX(screenW) - b)
        lp.y = absOf(ry.coerceIn(0f, 1f), insetTop(screenH), screenH - insetBottom(screenH) - b)
        clamp(screenW, screenH, v, lp)
    }

    /** 屏幕尺寸变化：旧可达区里的相对位置 → 新可达区里的同一相对位置。 */
    private fun remapForNewScreen(
        app: Context,
        v: View,
        lp: WindowManager.LayoutParams,
        wm: WindowManager,
    ) {
        val (newW, newH) = screenSize(app)
        if (newW == lastScreenW && newH == lastScreenH) return
        if (!relX.isNaN() && !relY.isNaN()) {
            place(v, lp, newW, newH, relX, relY)
        } else {
            clamp(newW, newH, v, lp)
        }
        saveRelative(app, v, lp, newW, newH)
        runCatching { wm.updateViewLayout(v, lp) }
    }

    // 相对屏幕的留白比例：竖屏时约等于原来的 16 / 80 / 120dp。
    private const val MARGIN_FRACTION = 0.045f
    private const val TOP_FRACTION = 0.10f
    private const val BOTTOM_FRACTION = 0.15f
    private const val BUBBLE_DP = 42

    /**
     * 当前真实屏幕尺寸。App 在后台时 `resources.displayMetrics` 可能还没跟上
     * 旋转，直接问 DisplayManager 更可靠。
     */
    private fun screenSize(app: Context): Pair<Int, Int> {
        val manager = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = manager?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display != null) {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            display.getRealMetrics(metrics)
            return metrics.widthPixels to metrics.heightPixels
        }
        val metrics = app.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    /** 设置变化后立即套用到已显示的悬浮球（只有颜色和透明度）。 */
    fun refresh(context: Context) {
        val v = bubbleContainer ?: return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
        val night = (app.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val style = prefs.getString("overlay_style", "follow") ?: "follow"
        val (bubbleColor, iconColor) = styleColors(style, night, prefs, app)
        val density = app.resources.displayMetrics.density
        v.alpha = opacityValue(prefs.getString("overlay_opacity", "semi"))
        iconView?.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bubbleColor)
            setStroke((1 * density).toInt(), if (night) 0x33FFFFFF else 0x1F000000)
        }
    }

    private fun opacityValue(key: String?): Float = when (key) {
        "solid" -> 1f
        "very" -> 0.45f
        else -> 0.75f
    }

    private fun styleColors(
        style: String,
        night: Boolean,
        prefs: SharedPreferences,
        context: Context,
    ): Pair<Int, Int> {
        if (style == "black") return 0xFF000000.toInt() to Color.WHITE
        if (style == "white") return 0xFFFFFFFF.toInt() to 0xFF111111.toInt()

        // 跟随主题：严格用 App 当前主题，不去壁纸取色；
        // 只有主题本身选的是「跟随系统取色」时才用系统 accent。
        val mode = prefs.getString("theme_mode", "mono") ?: "mono"
        val appearance = prefs.getString("appearance", "system") ?: "system"
        val dark = when (appearance) {
            "dark" -> true
            "light" -> false
            else -> night
        }
        if (mode == "mono") {
            return if (dark) 0xFF1C1C1E.toInt() to Color.WHITE
            else 0xFFF7F7F8.toInt() to 0xFF111111.toInt()
        }
        val accent = when {
            mode == "dynamic" && Build.VERSION.SDK_INT >= 31 -> runCatching {
                context.getColor(android.R.color.system_accent1_500)
            }.getOrDefault(if (dark) 0xFF1A8CFF.toInt() else 0xFF0080FF.toInt())
            mode == "custom" -> prefs.getLong("theme_custom_color", 0xFF8FA3B8).toInt()
            else -> themeAccentColor(mode, dark).toArgb()
        }
        return accent to if (luminance(accent) > 0.65f) 0xFF111111.toInt() else Color.WHITE
    }

    private fun luminance(color: Int): Float {
        val r = android.graphics.Color.red(color) / 255f
        val g = android.graphics.Color.green(color) / 255f
        val b = android.graphics.Color.blue(color) / 255f
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    private fun openApp(context: Context) {
        // 直接把自己的任务提到前台：之前停在会话就回会话，停在列表就回列表，
        // 不再从 launcher 重新进入而清掉栈顶的 ChatActivity。
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val task = am?.appTasks?.firstOrNull()
        if (task != null && runCatching { task.moveToFront() }.isSuccess) return
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
