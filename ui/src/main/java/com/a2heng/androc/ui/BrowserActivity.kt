package com.a2heng.androc.ui

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.webkit.WebViewCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import com.a2heng.androc.ui.data.BrowserBridge
import com.a2heng.androc.ui.data.LocalRuntimeHost
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONObject

/**
 * 内置浏览器：打开 URL、保留 Cookie/登录态、支持文件选择与下载。
 * 所有 http(s) 打开都留在应用内，特殊 scheme（mailto/tel/intent）才交给系统。
 */
class BrowserActivity : ComponentActivity() {
    companion object {
        const val EXTRA_URL = "browser_url"
        const val EXTRA_CODE = "browser_code"
        const val EXTRA_OPENCODE_URL = "browser_opencode_url"
        private const val REQ_FILE = 4201
        private const val PREFS = "browser_state"
        private const val HOME_BASE = "https://androc.local/"

        fun startHome(context: Context, opencodeUrl: String = "") {
            val intent = Intent(context, BrowserActivity::class.java).apply {
                if (opencodeUrl.isNotBlank()) putExtra(EXTRA_OPENCODE_URL, opencodeUrl)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        fun start(context: Context, url: String, code: String? = null) {
            val intent = Intent(context, BrowserActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                if (!code.isNullOrBlank()) putExtra(EXTRA_CODE, code)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var titleView: TextView
    private lateinit var backBtn: TextView
    private lateinit var forwardBtn: TextView
    private lateinit var refreshBtn: TextView
    private lateinit var starBtn: TextView
    private var isHome = false
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingCode: String? = null
    private var autoFilled = false
    private val mcpPending = ConcurrentHashMap<String, (String) -> Unit>()

    private inner class WebMcpJsBridge {
        @JavascriptInterface
        fun deliver(id: String, payload: String) {
            val callback = mcpPending.remove(id) ?: return
            runOnUiThread { callback(payload) }
        }
    }

    @Volatile
    var snapshotUrl: String = ""
        private set
    @Volatile
    var snapshotTitle: String = ""
        private set
    @Volatile
    var snapshotCanGoBack: Boolean = false
        private set
    @Volatile
    var snapshotCanGoForward: Boolean = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingCode = intent.getStringExtra(EXTRA_CODE)
        intent.getStringExtra(EXTRA_OPENCODE_URL)?.takeIf { it.isNotBlank() }?.let {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("opencode_url", it).apply()
        }
        buildUi()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (::web.isInitialized && web.canGoBack()) {
                    web.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
        val initial = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (initial.isNotBlank()) loadUrl(initial) else showHome()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics,
    ).toInt()

    private fun buildUi() {
        val night = (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val bg = if (night) Color.rgb(20, 20, 22) else Color.WHITE
        val fg = if (night) Color.rgb(236, 236, 238) else Color.rgb(26, 26, 28)
        val surface = if (night) Color.rgb(30, 30, 33) else Color.rgb(244, 244, 247)
        val accent = if (night) Color.rgb(122, 162, 247) else Color.rgb(46, 90, 172)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surface)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        // 标题栏：与状态栏分开，页面标题 + 关闭按钮
        val titleBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(surface)
            setPadding(dp(16), 0, dp(4), 0)
        }
        titleView = TextView(this).apply {
            text = "浏览器"
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(fg)
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            gravity = Gravity.CENTER_VERTICAL
        }
        titleBar.addView(titleView)
        starBtn = TextView(this).apply {
            text = "☆"
            contentDescription = "收藏"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(dp(10), dp(2), dp(10), dp(4))
            isClickable = true
            isFocusable = true
            minWidth = dp(40)
            setOnClickListener { toggleBookmark() }
        }
        titleBar.addView(starBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(46),
        ))
        val closeBtn = TextView(this).apply {
            text = "✕"
            contentDescription = "关闭"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            isClickable = true
            isFocusable = true
            minWidth = dp(42)
            setOnClickListener { finish() }
        }
        titleBar.addView(closeBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(46),
        ))
        root.addView(titleBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(46),
        ))
        root.addView(View(this).apply {
            setBackgroundColor(if (night) Color.rgb(48, 48, 52) else Color.rgb(224, 224, 228))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(surface)
            setPadding(dp(4), dp(5), dp(6), dp(5))
        }

        fun toolButton(label: String, desc: String): TextView = TextView(this).apply {
            text = label
            contentDescription = desc
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(dp(8), dp(2), dp(8), dp(4))
            isClickable = true
            isFocusable = true
            minWidth = dp(36)
            setOnClickListener { }
            toolbar.addView(this)
        }

        val homeBtn = toolButton("⌂", "主页")
        homeBtn.setOnClickListener { showHome() }
        backBtn = toolButton("‹", "后退")
        backBtn.setOnClickListener { if (web.canGoBack()) web.goBack() }
        forwardBtn = toolButton("›", "前进")
        forwardBtn.setOnClickListener { if (web.canGoForward()) web.goForward() }
        refreshBtn = toolButton("↻", "刷新")
        refreshBtn.setOnClickListener { if (::web.isInitialized) web.reload() }

        address = EditText(this).apply {
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 14f
            setTextColor(fg)
            setHintTextColor(if (night) Color.GRAY else Color.rgb(120, 120, 128))
            hint = "输入网址"
            setSelectAllOnFocus(true)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(bg)
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    submitAddress()
                    true
                } else false
            }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    setSelection(text.length)
                    post { showSoftInputOnFocusCompat(this) }
                }
            }
        }
        toolbar.addView(address)

        val go = TextView(this).apply {
            text = "前往"
            textSize = 14f
            setTextColor(accent)
            setPadding(dp(8), dp(8), dp(4), dp(8))
            isClickable = true
            setOnClickListener { submitAddress() }
        }
        toolbar.addView(go)

        root.addView(toolbar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(3),
        ))

        web = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
            setBackgroundColor(bg)
        }
        root.addView(web)
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val system = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(system.left, system.top, system.right, maxOf(system.bottom, ime.bottom))
            insets
        }
        ViewCompat.requestApplyInsets(root)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            setGeolocationEnabled(false)
            userAgentString = userAgentString + " AndrocBrowser/1.0"
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(web, true)
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return interceptUrl(request.url)
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String?): Boolean {
                return url != null && interceptUrl(Uri.parse(url))
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                snapshotUrl = url.orEmpty()
                isHome = isHomeUrl(snapshotUrl)
                if (!address.hasFocus()) address.setText(if (isHome) "" else snapshotUrl)
                updateNav()
                updateStar()
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String?) {
                snapshotUrl = url.orEmpty()
                snapshotTitle = view.title.orEmpty()
                if (!address.hasFocus()) address.setText(if (isHome) "" else snapshotUrl)
                titleView.text = if (isHome) "主页" else snapshotTitle.ifBlank { "浏览器" }
                progress.visibility = View.GONE
                updateNav()
                updateStar()
                if (!isHome) recordHistory(snapshotUrl, snapshotTitle)
                maybeAutoFill(view, snapshotUrl)
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: android.webkit.RenderProcessGoneDetail?,
            ): Boolean {
                Toast.makeText(this@BrowserActivity, "网页渲染进程崩溃，正在重新加载", Toast.LENGTH_SHORT).show()
                runCatching { recreate() }
                return true
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView,
                handler: android.webkit.HttpAuthHandler,
                host: String?,
                realm: String?,
            ) {
                // 本机配对 URL 已带 Cookie；不替用户弹密码框时交给系统默认处理。
                super.onReceivedHttpAuthRequest(view, handler, host, realm)
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                snapshotTitle = title.orEmpty()
                if (!isHome) titleView.text = snapshotTitle.ifBlank { "浏览器" }
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                return try {
                    val intent = fileChooserParams.createIntent()
                    if (fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    startActivityForResult(intent, REQ_FILE)
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    false
                }
            }
        }

        // 注入兼容垫片（老 WebView）和 W3C 官方 @w3c/webmcp-polyfill
        web.addJavascriptInterface(WebMcpJsBridge(), "AndrocWebMcp")
        for (assetName in listOf("oc-corejs.js", "oc-early.js", "webmcp-polyfill.js")) {
            runCatching {
                val js = assets.open(assetName).bufferedReader().use { it.readText() }
                WebViewCompat.addDocumentStartJavaScript(web, js, setOf("*"))
            }
        }

        web.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            try {
                val filename = URLUtil.guessFileName(url, contentDisposition, mimetype)
                val request = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimetype)
                    .setTitle(filename)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, filename)
                if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
                val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(this, "已开始下载：$filename", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "下载失败：${e.message ?: ""}", Toast.LENGTH_SHORT).show()
            }
        })

        updateNav()
    }

    private fun showSoftInputOnFocusCompat(view: View) {
        if (view is EditText) {
            view.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun submitAddress() {
        val raw = address.text?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return
        address.clearFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(address.windowToken, 0)
        loadUrl(raw)
    }

    private fun loadUrl(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return
        val lower = input.lowercase(Locale.ROOT)
        if (lower.startsWith("javascript:")) return
        val url = when {
            lower.startsWith("http://") || lower.startsWith("https://") ||
                lower.startsWith("file://") || lower.startsWith("about:") -> input
            lower.startsWith("data:") -> input
            input.contains(" ") || !input.contains(".") ->
                "https://www.bing.com/search?q=" + URLEncoder.encode(input, "UTF-8")
            else -> "https://$input"
        }
        address.setText(url)
        if (::web.isInitialized) web.loadUrl(url)
    }

    private fun interceptUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: ""
        if (scheme == "androc") {
            when (uri.host?.lowercase(Locale.ROOT)) {
                "opencode" -> openOpenCode()
                "clear-history" -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove("history").apply()
                    showHome()
                }
                else -> {}
            }
            return true
        }
        return when (scheme) {
            "http", "https", "about", "data", "blob", "file" -> false
            "" -> false
            else -> {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        if (this@BrowserActivity !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                }
                true
            }
        }
    }

    private fun updateNav() {
        if (!::web.isInitialized) return
        snapshotCanGoBack = web.canGoBack()
        snapshotCanGoForward = web.canGoForward()
        backBtn.alpha = if (snapshotCanGoBack) 1f else 0.35f
        forwardBtn.alpha = if (snapshotCanGoForward) 1f else 0.35f
    }

    private fun isHomeUrl(url: String): Boolean =
        url.startsWith(HOME_BASE) || url == "about:blank"

    private fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")

    private fun readEntries(key: String): org.json.JSONArray {
        val raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(key, "[]") ?: "[]"
        return runCatching { org.json.JSONArray(raw) }.getOrDefault(org.json.JSONArray())
    }

    private fun writeEntries(key: String, arr: org.json.JSONArray) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(key, arr.toString()).apply()
    }

    private fun recordHistory(url: String, title: String) {
        if (url.isBlank() || isHomeUrl(url) || url.startsWith("data:", true)) return
        val arr = readEntries("history")
        val next = org.json.JSONArray()
        next.put(org.json.JSONObject().put("url", url).put("title", title.ifBlank { url }))
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optString("url") == url) continue
            if (next.length() >= 50) break
            next.put(item)
        }
        writeEntries("history", next)
    }

    private fun toggleBookmark() {
        val url = if (isHome) "" else snapshotUrl
        if (url.isBlank() || !url.startsWith("http", ignoreCase = true)) {
            Toast.makeText(this, "当前页面不能收藏", Toast.LENGTH_SHORT).show()
            return
        }
        val arr = readEntries("bookmarks")
        val next = org.json.JSONArray()
        var removed = false
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optString("url") == url) {
                removed = true
            } else {
                next.put(item)
            }
        }
        if (!removed) {
            next.put(org.json.JSONObject().put("url", url).put("title", snapshotTitle.ifBlank { url }))
        }
        writeEntries("bookmarks", next)
        updateStar()
        Toast.makeText(this, if (removed) "已取消收藏" else "已收藏", Toast.LENGTH_SHORT).show()
    }

    private fun isBookmarked(url: String): Boolean {
        if (url.isBlank()) return false
        val arr = readEntries("bookmarks")
        for (i in 0 until arr.length()) {
            if (arr.optJSONObject(i)?.optString("url") == url) return true
        }
        return false
    }

    private fun updateStar() {
        if (!::starBtn.isInitialized) return
        val marked = !isHome && isBookmarked(snapshotUrl)
        starBtn.text = if (marked) "★" else "☆"
        starBtn.setTextColor(if (marked) android.graphics.Color.rgb(224, 168, 48) else
            if ((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES) android.graphics.Color.rgb(236, 236, 238)
            else android.graphics.Color.rgb(26, 26, 28))
    }

    private fun showHome() {
        isHome = true
        snapshotUrl = ""
        snapshotTitle = "主页"
        titleView.text = "主页"
        address.setText("")
        updateStar()
        val bookmarks = readEntries("bookmarks")
        val history = readEntries("history")
        val sb = StringBuilder()
        sb.append("<!doctype html><html><head><meta charset='utf-8'>")
        sb.append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
        sb.append("<title>主页</title><style>")
        sb.append("body{margin:0;padding:20px 16px;font-family:sans-serif;background:#fff;color:#16181c}")
        sb.append("@media(prefers-color-scheme:dark){body{background:#141416;color:#ececee}}")
        sb.append(".search{display:flex;gap:8px;margin:12px 0 24px}")
        sb.append(".search input{flex:1;min-width:0;padding:12px 14px;border-radius:22px;border:1px solid #8884;font-size:15px;background:transparent;color:inherit}")
        sb.append(".search button{padding:0 16px;border:0;border-radius:22px;background:#2e5aac;color:#fff;font-size:14px}")
        sb.append(".section{font-size:12px;color:#888;margin:18px 0 8px}")
        sb.append(".links{display:flex;flex-wrap:wrap;gap:10px}.links a{display:inline-block;padding:12px 16px;border-radius:14px;background:#f0f0f3;color:inherit;text-decoration:none;font-size:14px;max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}")
        sb.append("@media(prefers-color-scheme:dark){.links a{background:#2a2a2e}}")
        sb.append(".opencode{font-weight:600;color:#2e5aac!important}")
        sb.append(".history a{display:block;padding:10px 4px;border-bottom:1px solid #8882;color:inherit;text-decoration:none}")
        sb.append(".history .u{font-size:12px;color:#888;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}")
        sb.append(".clear{display:inline-block;margin-top:10px;font-size:12px;color:#888;text-decoration:underline}")
        sb.append("</style></head><body>")
        sb.append("<form class='search' onsubmit=\"location.href='https://www.bing.com/search?q='+encodeURIComponent(this.q.value);return false;\">")
        sb.append("<input name='q' placeholder='搜索或输入网址' autocomplete='off'><button type='submit'>搜索</button></form>")
        sb.append("<div class='section'>书签</div><div class='links'>")
        sb.append("<a class='opencode' href='androc://opencode'>OpenCode</a>")
        for (i in 0 until bookmarks.length()) {
            val it = bookmarks.optJSONObject(i) ?: continue
            val u = it.optString("url"); val t = it.optString("title").ifBlank { u }
            if (u.isNotBlank()) sb.append("<a href='").append(esc(u)).append("'>").append(esc(t)).append("</a>")
        }
        sb.append("</div>")
        if (history.length() > 0) {
            sb.append("<div class='section'>最近访问</div><div class='history'>")
            val count = minOf(history.length(), 20)
            for (i in 0 until count) {
                val it = history.optJSONObject(i) ?: continue
                val u = it.optString("url"); val t = it.optString("title").ifBlank { u }
                if (u.isNotBlank()) {
                    sb.append("<a href='").append(esc(u)).append("'><div>").append(esc(t)).append("</div><div class='u'>").append(esc(u)).append("</div></a>")
                }
            }
            sb.append("</div><a class='clear' href='androc://clear-history'>清除历史</a>")
        }
        sb.append("</body></html>")
        web.loadDataWithBaseURL(HOME_BASE, sb.toString(), "text/html", "utf-8", null)
    }

    private fun openOpenCode() {
        Toast.makeText(this, "正在打开 OpenCode…", Toast.LENGTH_SHORT).show()
        Thread({
            val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
            val pair = runCatching { LocalRuntimeHost.launcher?.consoleUrl() }.getOrNull()
            val url = pair?.takeIf { it.isNotBlank() }
                ?: prefs.getString("opencode_url", null)?.takeIf { it.isNotBlank() }
                ?: "http://127.0.0.1:4098"
            runOnUiThread {
                if (!isFinishing) {
                    isHome = false
                    loadUrl(url)
                }
            }
        }, "browser-open-opencode").start()
    }

    private fun maybeAutoFill(view: WebView, url: String) {
        val code = pendingCode?.trim().orEmpty()
        if (code.isEmpty() || autoFilled) return
        if (!url.contains("github.com", ignoreCase = true)) return
        val quoted = JSONObject.quote(code)
        val js = """
            (function(){
              var v=$quoted;
              var els=document.querySelectorAll('input');
              for(var i=0;i<els.length;i++){
                var e=els[i];
                var key=((e.id||'')+' '+(e.name||'')+' '+(e.placeholder||'')+' '+(e.getAttribute('aria-label')||'')).toLowerCase();
                if(key.indexOf('code')>=0||key.indexOf('otp')>=0||e.autocomplete==='one-time-code'){
                  e.focus(); e.value=v;
                  e.dispatchEvent(new Event('input',{bubbles:true}));
                  e.dispatchEvent(new Event('change',{bubbles:true}));
                  return true;
                }
              }
              return false;
            })()
        """.trimIndent()
        view.evaluateJavascript(js) { result ->
            if (result == "true") {
                autoFilled = true
                Toast.makeText(this, "已自动填入验证码", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** 在页面中以 Promise 语义执行 JS，结果经 JS bridge 回调（用于 WebMCP 异步 API）。 */
    fun evalPromise(script: String, callback: (String) -> Unit) {
        val id = UUID.randomUUID().toString()
        mcpPending[id] = callback
        val js = """
            (function(){
              var id=${JSONObject.quote(id)};
              try {
                Promise.resolve(($script)).then(function(v){
                  AndrocWebMcp.deliver(id, JSON.stringify({ok:true, value: v === undefined ? null : v}));
                }, function(e){
                  AndrocWebMcp.deliver(id, JSON.stringify({ok:false, error: String(e && e.message ? e.message : e)}));
                });
              } catch (e) {
                AndrocWebMcp.deliver(id, JSON.stringify({ok:false, error: String(e && e.message ? e.message : e)}));
              }
            })()
        """.trimIndent()
        runOnUiThread {
            if (!::web.isInitialized) {
                mcpPending.remove(id)
                callback("{\"ok\":false,\"error\":\"webview unavailable\"}")
            } else {
                web.evaluateJavascript(js, null)
            }
        }
    }

    /** 列出当前页面通过 WebMCP 注册的工具（官方 document.modelContext.getTools）。 */
    fun webMcpList(callback: (String) -> Unit) {
        evalPromise(
            """(async function(){
              var c = document.modelContext;
              if (!c) return {available:false, tools:[]};
              var tools = await c.getTools();
              return {available:true, tools: tools.map(function(t){
                return {
                  name: t.name,
                  title: t.title || '',
                  description: t.description || '',
                  inputSchema: t.inputSchema || null,
                  outputSchema: t.outputSchema || null,
                  annotations: t.annotations || null,
                  origin: t.origin || ''
                };
              })};
            })()""",
            callback,
        )
    }

    /** 调用当前页面某个 WebMCP 工具（官方 document.modelContext.executeTool）。 */
    fun webMcpExecute(name: String, inputJson: String, callback: (String) -> Unit) {
        val nameLit = JSONObject.quote(name)
        val inputLit = JSONObject.quote(inputJson.ifBlank { "{}" })
        evalPromise(
            """(async function(){
              var c = document.modelContext;
              if (!c) throw new Error('WebMCP not available on this page');
              var name = $nameLit;
              var input = JSON.parse($inputLit);
              var tools = await c.getTools();
              var tool = tools.find(function(t){ return t.name === name; });
              if (!tool) throw new Error('WebMCP tool not found: ' + name);
              return await c.executeTool(tool, input);
            })()""",
            callback,
        )
    }

    /** 供 MCP / 自动化调用：在当前页面上下文执行 JS，结果通过 evaluateJavascript 返回。 */
    fun evalJs(script: String, callback: (String) -> Unit) {
        runOnUiThread {
            if (!::web.isInitialized) {
                callback("null")
                return@runOnUiThread
            }
            web.evaluateJavascript(script) { value -> callback(value ?: "null") }
        }
    }

    fun navigate(url: String) {
        runOnUiThread { loadUrl(url) }
    }

    fun goBackAction() {
        runOnUiThread { if (::web.isInitialized && web.canGoBack()) web.goBack() }
    }

    fun goForwardAction() {
        runOnUiThread { if (::web.isInitialized && web.canGoForward()) web.goForward() }
    }

    fun reloadAction() {
        runOnUiThread { if (::web.isInitialized) web.reload() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_FILE) {
            val callback = fileCallback
            fileCallback = null
            if (callback == null) {
                super.onActivityResult(requestCode, resultCode, data)
                return
            }
            val uris: Array<Uri>? = if (resultCode == RESULT_OK && data != null) {
                val clip = data.clipData
                if (clip != null) {
                    Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
                } else {
                    data.data?.let { arrayOf(it) }
                }
            } else null
            callback.onReceiveValue(uris)
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) {
            web.resumeTimers()
            web.onResume()
        }
        BrowserBridge.attach(this)
    }

    override fun onPause() {
        if (::web.isInitialized) {
            web.onPause()
            web.pauseTimers()
        }
        Thread({ runCatching { CookieManager.getInstance().flush() } }, "browser-cookie-flush").apply {
            isDaemon = true
            start()
        }
        super.onPause()
    }

    override fun onDestroy() {
        BrowserBridge.detach(this)
        mcpPending.clear()
        if (::web.isInitialized) {
            web.stopLoading()
            web.destroy()
        }
        super.onDestroy()
    }
}

/** 统一打开外部/内置 URL：http(s) 走内置浏览器，其它 scheme 交给系统。 */
fun openUrl(context: Context, raw: String, code: String? = null) {
    val url = raw.trim()
    if (url.isEmpty()) return
    val lower = url.lowercase(Locale.ROOT)
    if (lower.startsWith("http://") || lower.startsWith("https://")) {
        BrowserActivity.start(context, url, code)
    } else {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}

@Composable
fun rememberAndrocUriHandler(): UriHandler {
    val context = LocalContext.current
    return remember(context) {
        object : UriHandler {
            override fun openUri(uri: String) {
                openUrl(context, uri)
            }
        }
    }
}
