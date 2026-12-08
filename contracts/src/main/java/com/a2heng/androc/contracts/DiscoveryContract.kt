package com.a2heng.androc.contracts

/**
 * Optional local discovery provider.
 *
 * A kernel may export a read-only `content://<applicationId>.local-server/info`
 * provider so another app on the same phone can discover the loopback URL and
 * password without copy/paste. This is a convenience only: it is **not** the
 * interoperability contract. The official opencode app and other clients use
 * the standard HTTP API plus [Pairing].
 */
object DiscoveryContract {
    const val AUTHORITY_SUFFIX: String = ".local-server"
    const val PATH_INFO: String = "info"
    const val PERMISSION_SUFFIX: String = ".permission.LOCAL_SERVER_INFO"
    const val COLUMN_INFO: String = "info"

    @JvmStatic
    fun authority(applicationId: String): String = applicationId + AUTHORITY_SUFFIX

    @JvmStatic
    fun permission(applicationId: String): String = applicationId + PERMISSION_SUFFIX

    @JvmStatic
    fun uri(applicationId: String): String =
        "content://" + authority(applicationId) + "/" + PATH_INFO
}
