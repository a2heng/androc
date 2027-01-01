package com.a2heng.androc.ui.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.a2heng.androc.ui.BrowserActivity
import java.lang.ref.WeakReference
import org.json.JSONObject

/** 内置浏览器状态与控制桥（供自动化/MCP 调用）。 */
object BrowserBridge {
    @Volatile
    private var ref: WeakReference<BrowserActivity>? = null

    fun attach(activity: BrowserActivity) {
        ref = WeakReference(activity)
    }

    fun detach(activity: BrowserActivity) {
        if (ref?.get() === activity) ref = null
    }

    fun state(): String {
        val a = ref?.get() ?: return JSONObject().put("open", false).toString()
        return JSONObject()
            .put("open", true)
            .put("url", a.snapshotUrl)
            .put("title", a.snapshotTitle)
            .put("canGoBack", a.snapshotCanGoBack)
            .put("canGoForward", a.snapshotCanGoForward)
            .toString()
    }

    fun open(context: Context, url: String): String {
        Handler(Looper.getMainLooper()).post {
            val current = ref?.get()
            if (current != null) {
                current.navigate(url)
            } else {
                BrowserActivity.start(context, url)
            }
        }
        return JSONObject().put("ok", true).put("url", url).toString()
    }

    fun action(action: String): String {
        val a = ref?.get() ?: return error("browser not open")
        when (action) {
            "back" -> a.goBackAction()
            "forward" -> a.goForwardAction()
            "reload" -> a.reloadAction()
            else -> return error("unknown action: $action")
        }
        return JSONObject().put("ok", true).put("action", action).toString()
    }

    fun evaluate(script: String, callback: (String) -> Unit) {
        val a = ref?.get()
        if (a == null) {
            callback("{\"ok\":false,\"error\":\"browser not open\"}")
            return
        }
        a.evalJs(script, callback)
    }

    fun webMcpList(callback: (String) -> Unit) {
        val a = ref?.get()
        if (a == null) {
            callback("{\"ok\":false,\"error\":\"browser not open\"}")
            return
        }
        a.webMcpList(callback)
    }

    fun webMcpExecute(name: String, inputJson: String, callback: (String) -> Unit) {
        val a = ref?.get()
        if (a == null) {
            callback("{\"ok\":false,\"error\":\"browser not open\"}")
            return
        }
        a.webMcpExecute(name, inputJson, callback)
    }

    fun evaluatePromise(script: String, callback: (String) -> Unit) {
        val a = ref?.get()
        if (a == null) {
            callback("{\"ok\":false,\"error\":\"browser not open\"}")
            return
        }
        a.evalPromise(script, callback)
    }

    private fun error(message: String): String =
        JSONObject().put("ok", false).put("error", message).toString()
}
