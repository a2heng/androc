package com.a2heng.androc.plugin

import com.a2heng.androc.contracts.RuntimeConnection
import org.json.JSONObject

/**
 * Parse the JSON returned by [IRuntimePlugin.start] / connection().
 *
 * ```
 * {"url":"http://127.0.0.1:4096","username":"opencode","password":"…","running":true}
 * ```
 */
class PluginConnection private constructor(
    @JvmField val url: String,
    @JvmField val username: String,
    @JvmField val password: String,
    @JvmField val running: Boolean,
    @JvmField val message: String,
) {
    fun toRuntimeConnection(): RuntimeConnection = RuntimeConnection(url, username, password)

    companion object {
        @JvmStatic
        fun parse(raw: String?): PluginConnection {
            return try {
                val o = JSONObject(raw ?: "{}")
                PluginConnection(
                    o.optString("url", ""),
                    o.optString("username", RuntimeConnection.DEFAULT_USERNAME),
                    o.optString("password", ""),
                    o.optBoolean("running", false),
                    o.optString("message", ""),
                )
            } catch (e: Exception) {
                PluginConnection("", RuntimeConnection.DEFAULT_USERNAME, "", false, e.message ?: "")
            }
        }
    }
}
