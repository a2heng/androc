package com.a2heng.androc.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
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
import kotlin.math.abs

/**
 * 系统悬浮窗（SYSTEM_ALERT_WINDOW）：退出应用后显示一个圆形悬浮球，
 * 点击回 App；可拖动；用颜色和短标签表示状态。
 */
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
    private var dot: View? = null
    private var label: TextView? = null
    private var windowManager: WindowManager? = null
    private var params: WindowManager.LayoutParams? = null
    private var state = State.Idle
    private var baseState = State.Idle
    private val handler = Handler(Looper.getMainLooper())
    private var restoreJob: Runnable? = null
    private var fadeJob: Runnable? = null

    fun canShow(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(context)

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
            scheduleFade()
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
        val night = (app.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val bubbleColor = if (night) 0xFF1C1C1E.toInt() else 0xFFF7F7F8.toInt()
        val iconColor = if (night) Color.WHITE else 0xFF16181C.toInt()
        val borderColor = if (night) 0x33FFFFFF else 0x1F000000

        val row = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipToPadding = false
            // 刚出现时必须是不透明的，只有空闲计时到了才淡出。
            alpha = 1f
        }

        val labelView = TextView(app).apply {
            textSize = 12f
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
            setPadding(dp(13), dp(13), dp(13), dp(13))
        }
        bubble.addView(icon, FrameLayout.LayoutParams(dp(52), dp(52)))

        val dotView = View(app).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(State.Idle.color)
                setStroke(dp(2), Color.WHITE)
            }
        }
        dot = dotView
        // 状态点放在圆内部右下角，不突到圆外。
        bubble.addView(dotView, FrameLayout.LayoutParams(dp(11), dp(11), Gravity.BOTTOM or Gravity.END).apply {
            bottomMargin = dp(6)
            rightMargin = dp(6)
        })

        row.addView(bubble, LinearLayout.LayoutParams(dp(52), dp(52)))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val prefs = app.getSharedPreferences("opencode-mobile", Context.MODE_PRIVATE)
            x = prefs.getInt("overlay_x", app.resources.displayMetrics.widthPixels - dp(76))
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
                    wake()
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
                    scheduleFade()
                    true
                }
                else -> false
            }
        }

        view = row
        root = row
        runCatching { wm.addView(row, lp) }
        row.post {
            clamp(
                app.resources.displayMetrics.widthPixels,
                app.resources.displayMetrics.heightPixels,
                dp(16), dp(80), dp(120), row, lp,
            )
            runCatching { wm.updateViewLayout(row, lp) }
        }
        apply(state)
        wake()
        scheduleFade()
    }

    fun hide() {
        val v = view ?: return
        fadeJob?.let { handler.removeCallbacks(it) }
        view = null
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

    /** 空闲一段时间后半透明，不挡视线；有操作或运行中恢复不透明。 */
    private fun scheduleFade() {
        fadeJob?.let { handler.removeCallbacks(it) }
        val r = root ?: return
        if (state != State.Idle) {
            r.animate().alpha(1f).setDuration(150).start()
            return
        }
        fadeJob = Runnable {
            if (state == State.Idle) r.animate().alpha(0.45f).setDuration(350).start()
        }.also { handler.postDelayed(it, 3000) }
    }

    private fun wake() {
        fadeJob?.let { handler.removeCallbacks(it) }
        root?.animate()?.alpha(1f)?.setDuration(120)?.start()
    }

    private fun openApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { context.startActivity(intent) }
    }
}
