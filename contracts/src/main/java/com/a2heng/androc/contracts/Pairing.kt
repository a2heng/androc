package com.a2heng.androc.contracts

/**
 * The standard opencode pairing contract.
 *
 * This is what makes the kernel interoperable with the official Android
 * app and with every other opencode client. We do not invent a discovery
 * protocol: the server issues a one-time code, the client opens
 * `<baseUrl>/auth/connect/<code>` and receives a session token.
 */
object Pairing {
    /** One-time codes are valid for 5 minutes on the server. */
    const val CODE_TTL_SECONDS: Long = 5 * 60

    /** `<baseUrl>/auth/connect/<code>` without duplicate slashes. */
    @JvmStatic
    fun link(baseUrl: String?, code: String): String {
        val base = (baseUrl ?: "").trim().trimEnd('/')
        return "$base/auth/connect/$code"
    }

    /**
     * JSON payload embedded in the pairing QR code for reachable server URLs:
     * `{"code":"...","urls":["http://..."]}`.
     */
    @JvmStatic
    fun qrPayload(code: String, urls: List<String>?): String {
        val out = StringBuilder(64)
        out.append("{\"code\":\"").append(escape(code)).append("\",\"urls\":[")
        urls?.forEachIndexed { index, url ->
            if (index > 0) out.append(',')
            out.append('"').append(escape(url)).append('"')
        }
        return out.append("]}").toString()
    }

    /** Convenience overload for a single reachable URL. */
    @JvmStatic
    fun qrPayload(code: String, url: String?): String =
        qrPayload(code, url?.let { listOf(it) } ?: emptyList())

    private fun escape(value: String?): String {
        if (value == null) return ""
        val out = StringBuilder(value.length + 8)
        for (c in value) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else ->
                    if (c < ' ') out.append(String.format("\\u%04x", c.code))
                    else out.append(c)
            }
        }
        return out.toString()
    }
}
