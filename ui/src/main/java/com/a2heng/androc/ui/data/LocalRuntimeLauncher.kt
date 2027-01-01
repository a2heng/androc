package com.a2heng.androc.ui.data

/**
 * Host hook for the on-device OpenCode component (pack / runtime plugin).
 *
 * The UI only asks: is it installed, and can you start it for me? The host
 * owns syscall-shim, the server process and the password; it hands back the same
 * RuntimeConnection the remote path uses. UI-only builds leave this null;
 * oc/apk bundle the component.
 */
interface LocalRuntimeLauncher {
    val installed: Boolean
    val version: String?

    fun start(onReady: (url: String, password: String) -> Unit, onError: (String) -> Unit)

    /** 本机 Web Console 的自动登录 URL（pairing URL）；服务未启动或不可用时为 null。 */
    fun consoleUrl(): String? = null

    fun stop() {}
}

object LocalRuntimeHost {
    @Volatile
    var launcher: LocalRuntimeLauncher? = null
}
