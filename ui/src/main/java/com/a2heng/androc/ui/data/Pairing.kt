package com.a2heng.androc.ui.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 远程配对：与官方 opencode 客户端使用同一套协议。
 *
 * 服务端 `opencode pair` 打印一次性链接 `http(s)://host:port/auth/connect/<code>`；
 * 二维码里是同一份信息的 JSON：`{"code":"…","urls":["http://…","http://…"]}`。
 * 客户端把 code 换成 30 天有效的会话令牌，之后就是普通的 Basic auth 密码。
 *
 * 协议来源：`packages/app/src/servers/connect/pairing.ts`（官方 App）与
 * `packages/server/src/handlers/server.ts`（`GET /auth/connect/<code>` → `{token}`）。
 */
object Pairing {

    /** 一个待兑换的配对链接；`urls` 可能包含同一服务器的多个可达地址。 */
    data class Link(val urls: List<String>, val code: String)

    /** 兑换成功：地址 + 可直接当密码用的会话令牌。 */
    data class Session(val url: String, val token: String)

    private val codePattern = Regex("^[A-Za-z0-9_-]+$")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /**
     * 解析粘贴/扫码得到的内容；不是配对链接时返回 null。
     * 支持官方新版链接、二维码 JSON，以及旧版 `…/connect#<credentials>`（返回 null，由调用方提示）。
     */
    fun parse(raw: String): Link? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("{")) return parseJson(text)
        val url = runCatching { java.net.URI(text) }.getOrNull() ?: return null
        val scheme = url.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (!url.userInfo.isNullOrEmpty() || !url.query.isNullOrEmpty() || !url.fragment.isNullOrEmpty()) return null
        val path = url.path.orEmpty()
        val code = Regex("^/auth/connect/([^/]+)/?$").find(path)?.groupValues?.get(1)
            ?: return null
        if (!codePattern.matches(code)) return null
        val origin = serverAddress("$scheme://${url.rawAuthority}")
        return origin?.let { Link(listOf(it), code) }
    }

    private fun parseJson(text: String): Link? {
        val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        val code = (obj["code"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (!codePattern.matches(code)) return null
        val urls = obj["urls"]?.let { element ->
            runCatching { element.jsonArray.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } }.getOrNull()
        }.orEmpty()
        val servers = urls.mapNotNull(::serverAddress).distinct()
        if (servers.isEmpty()) return null
        return Link(servers, code)
    }

    /**
     * 依次尝试链接里的每个地址。code 是一次性的，所以一旦某个地址返回 401
     * 就说明已被兑换，不再继续试。
     */
    suspend fun redeem(link: Link): Result<Session> {
        var lastError: Exception? = null
        for (base in link.urls) {
            val request = Request.Builder()
                .url("$base/auth/connect/${link.code}")
                .header("Accept", "application/json")
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (response.code == 401 || response.code == 400) {
                        return Result.failure(PairingException("配对链接已过期或已被使用，请让服务端重新生成"))
                    }
                    if (!response.isSuccessful) {
                        lastError = PairingException("配对失败：HTTP ${response.code}")
                        continue
                    }
                    val body = response.body?.string().orEmpty()
                    val token = runCatching {
                        (json.parseToJsonElement(body) as JsonObject)["token"]?.jsonPrimitive?.content
                    }.getOrNull()
                    if (token.isNullOrBlank()) {
                        lastError = PairingException("服务端没有返回令牌")
                        continue
                    }
                    return Result.success(Session(base, token))
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        return Result.failure(lastError ?: PairingException("无法连接配对地址"))
    }

    /** 只接受 http(s)、无用户信息/查询/片段的服务器根地址。 */
    private fun serverAddress(raw: String): String? {
        val url = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return null
        val scheme = url.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (url.host.isNullOrEmpty()) return null
        if (!url.userInfo.isNullOrEmpty() || !url.query.isNullOrEmpty() || !url.fragment.isNullOrEmpty()) return null
        val port = if (url.port > 0) ":${url.port}" else ""
        val host = if (url.host.contains(':') && !url.host.startsWith("[")) "[${url.host}]" else url.host
        return OcClient.normalize("$scheme://$host$port")
    }

    class PairingException(message: String) : Exception(message)
}
