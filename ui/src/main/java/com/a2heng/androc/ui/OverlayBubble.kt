package com.a2heng.androc.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.a2heng.androc.ui.ui.themeAccentColor
import kotlin.math.abs

/**
 * 系统悬浮窗（SYSTEM_ALERT_WINDOW）：退出应用后显示一个圆形悬浮球，
 * 点击回 App；可拖动；用颜色和短标签表示状态。
 *
 * 持有一个常驻的悬浮 View 是有意的（它要跨 Activity 存活），`hide()` 会把所有
 * View/Context 引用清空，所以只在悬浮球显示期间存在，不构成真正的泄漏。
 */
@SuppressLint("StaticFieldLeak")
object OverlayBubble {

    enum class State(val label: String, val color: Int) {
        Idle("", 0xFF4ADE80.toInt()),      // 已连接，空闲：绿点、无文字
        Running("运行中", 0xFFFACC15.toInt()),
        Done("完成", 0xFF4ADE80.toInt()),
        Error("失败", 0xFFF87171.toInt()),
        Offline("离线", 0xFF9CA3AF.toInt()),
    }

    private var view: View? = null
    private var root: View? = null
    private var iconView: ImageView? = null
    private var bubbleContainer: FrameLayout? = null
    private var dot: View? = null
    private var label: TextView? = null
    private var windowManager: WindowManager? = null
    private var params: WindowManager.LayoutParams? = null
    private var state = State.Idle
    private var baseState = State.Idle
    private val handler = Handler(Looper.getMainLooper())
    private var restoreJob: Runnable? = null

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    private var installed = false

    /**
     * 进程级生命周期：不再依赖某个 Activity 的 onStop。
     * 不管当前在最上层的是列表、会话、文件、终端还是设置，只要整个
     * App 退到后台就显示，回到前台就隐藏。
     */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                    hide()
                }

                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                    val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
                    if (prefs.getBoolean("overlay_bubble", false) && canShow(app)) show(app)
                }
            },
        )
    }

    fun setState(newState: State) {
        baseState = newState
        state = newState
        apply(newState)
    }

    /** 短暂显示一个结果状态（完成/失败），之后回到之前的状态。 */
    fun flash(newState: State, durationMs: Long = 4000) {
        state = newState
        apply(newState)
        restoreJob?.let { handler.removeCallbacks(it) }
        restoreJob = Runnable {
            state = baseState
            apply(baseState)
        }.also { handler.postDelayed(it, durationMs) }
    }

    private fun apply(s: State) {
        val d = dot ?: return
        val l = label ?: return
        handler.post {
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(s.color)
                setStroke((2 * d.resources.displayMetrics.density).toInt(), Color.WHITE)
            }
            d.background = bg
            if (s.label.isBlank()) {
                l.visibility = View.GONE
            } else {
                l.text = s.label
                l.visibility = View.VISIBLE
            }
            // 标签出现会改变宽度，重新夹到安全区。
            val r = root
            val lp = params
            val wm = windowManager
            if (r != null && lp != null && wm != null) {
                handler.post {
                    clamp(l.resources.displayMetrics.widthPixels, l.resources.displayMetrics.heightPixels, dp(l, 16), dp(l, 80), dp(l, 120), r, lp)
                    runCatching { wm.updateViewLayout(r, lp) }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(context: Context) {
        if (!canShow(context) || view != null) return
        val app = context.applicationContext
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val density = app.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
        val night = (app.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val style = prefs.getString("overlay_style", "follow") ?: "follow"
        val (bubbleColor, iconColor) = styleColors(style, night, prefs, app)
        val borderColor = if (night) 0x33FFFFFF else 0x1F000000
        val alpha = opacityValue(prefs.getString("overlay_opacity", "semi"))

        val row = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipToPadding = false
            // 固定透明度，由设置决定，不随触摸/状态变化。
            this.alpha = alpha
        }

        val labelView = TextView(app).apply {
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0xCC16181C.toInt())
                setStroke(dp(1), 0x33FFFFFF)
            }
            visibility = View.GONE
        }
        label = labelView
        row.addView(labelView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { rightMargin = dp(8) })

        val bubble = FrameLayout(app)
        bubbleContainer = bubble
        val icon = ImageView(app).apply {
            setImageResource(R.drawable.ic_bubble_terminal)
            setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "OpenCode"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bubbleColor)
                setStroke(dp(1), borderColor)
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        iconView = icon
        bubble.addView(icon, FrameLayout.LayoutParams(dp(42), dp(42)))

        val dotView = View(app).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(State.Idle.color)
                setStroke(dp(2), Color.WHITE)
            }
        }
        dot = dotView
        // 状态点放在圆内部右下角，不突到圆外。
        bubble.addView(dotView, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.BOTTOM or Gravity.END).apply {
            bottomMargin = dp(8)
            rightMargin = dp(8)
        })

        row.addView(bubble, LinearLayout.LayoutParams(dp(42), dp(42)))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
            x = prefs.getInt("overlay_x", app.resources.displayMetrics.widthPixels - dp(66))
            y = prefs.getInt("overlay_y", dp(240))
            clamp(
                app.resources.displayMetrics.widthPixels,
                app.resources.displayMetrics.heightPixels,
                dp(16), dp(80), dp(120), row, this,
            )
        }
        params = lp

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
                    clamp(
                        app.resources.displayMetrics.widthPixels,
                        app.resources.displayMetrics.heightPixels,
                        dp(16), dp(80), dp(120), row, lp,
                    )
                    runCatching { wm.updateViewLayout(row, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        openApp(app)
                    } else {
                        app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
                            .edit().putInt("overlay_x", lp.x).putInt("overlay_y", lp.y).apply()
                    }
                    true
                }
                else -> false
            }
        }

        view = row
        root = row
        row.alpha = alpha
        runCatching { wm.addView(row, lp) }
            .onFailure { android.util.Log.w("AndrocOverlay", "addView failed", it) }
        row.post {
            clamp(
                app.resources.displayMetrics.widthPixels,
                app.resources.displayMetrics.heightPixels,
                dp(16), dp(80), dp(120), row, lp,
            )
            runCatching { wm.updateViewLayout(row, lp) }
        }
        apply(state)
    }

    fun hide() {
        val v = view ?: return
        view = null
        iconView = null
        bubbleContainer = null
        root = null
        dot = null
        label = null
        runCatching { windowManager?.removeView(v) }
        windowManager = null
        params = null
    }

    /** 安全区：四边各留出距离，避免拖到屏幕外或被状态栏/导航栏吃掉。 */
    private fun clamp(screenW: Int, screenH: Int, margin: Int, top: Int, bottom: Int, v: View, lp: WindowManager.LayoutParams) {
        val w = v.width.coerceAtLeast(margin * 2)
        val h = v.height.coerceAtLeast(margin * 2)
        val maxX = (screenW - w - margin).coerceAtLeast(margin)
        val maxY = (screenH - h - bottom).coerceAtLeast(top)
        lp.x = lp.x.coerceIn(margin, maxX)
        lp.y = lp.y.coerceIn(top, maxY)
    }

    private fun dp(v: View, value: Int): Int =
        (value * v.resources.displayMetrics.density).toInt()

    /** 设置变化后立即套用到已显示的悬浮球。 */
    fun refresh(context: Context) {
        val v = root ?: return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
        val night = (app.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val style = prefs.getString("overlay_style", "follow") ?: "follow"
        val (bubbleColor, iconColor) = styleColors(style, night, prefs, app)
        v.alpha = opacityValue(prefs.getString("overlay_opacity", "semi"))
        iconView?.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN)
        val density = app.resources.displayMetrics.density
        bubbleContainer?.background = GradientDrawable().apply {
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
