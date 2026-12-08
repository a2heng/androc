package com.a2heng.androc.contracts

import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Objects

/**
 * Immutable description of one opencode server endpoint.
 *
 * This is the only connection shape passed between the kernel and the UI.
 * It deliberately mirrors the standard opencode HTTP contract: basic auth with
 * the fixed username [DEFAULT_USERNAME] plus the server password.
 * Nothing here is Androc-specific, so the same value can describe a server on
 * the phone, a computer on the LAN, or a tunnel.
 */
class RuntimeConnection(baseUrl: String, username: String?, password: String?) {
    private val url: String = Objects.requireNonNull(baseUrl, "baseUrl").trim().trimEnd('/').also {
        require(it.isNotEmpty()) { "baseUrl is empty" }
    }
    private val user: String = if (username.isNullOrEmpty()) DEFAULT_USERNAME else username
    private val pwd: String = password ?: ""

    /** Base URL without a trailing slash, for example `http://127.0.0.1:4096`. */
    fun baseUrl(): String = url

    fun username(): String = user

    fun password(): String = pwd

    fun hasPassword(): Boolean = pwd.isNotEmpty()

    /** Value for the `Authorization` request header. */
    fun authorizationHeader(): String {
        val raw = "$user:$pwd"
        return "Basic " + Base64.getEncoder().encodeToString(raw.toByteArray(StandardCharsets.UTF_8))
    }

    /**
     * One-time pairing link accepted by standard opencode clients.
     * The server consumes the code and issues a 30-day session token.
     */
    fun pairingLink(code: String): String = Pairing.link(url, code)

    override fun equals(other: Any?): Boolean =
        other is RuntimeConnection && url == other.url && user == other.user && pwd == other.pwd

    override fun hashCode(): Int = Objects.hash(url, user, pwd)

    override fun toString(): String =
        "RuntimeConnection{$url, user=$user, password=${if (pwd.isEmpty()) "<none>" else "<redacted>"}}"

    companion object {
        /** opencode's basic-auth username is always "opencode". */
        const val DEFAULT_USERNAME: String = "opencode"

        /** Standard opencode connection: `http://host:port` + password. */
        @JvmStatic
        fun basic(baseUrl: String, password: String?): RuntimeConnection =
            RuntimeConnection(baseUrl, DEFAULT_USERNAME, password)
    }
}
