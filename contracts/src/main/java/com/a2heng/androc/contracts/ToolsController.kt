package com.a2heng.androc.contracts

/**
 * Optional on-device Android toolchain (skills, device API, JDK/SDK/Gradle).
 *
 * Only the full product embeds it. The kernel must run without it: a
 * missing toolchain degrades the agent's build skills, never the server.
 */
interface ToolsController {
    /** True once the bundled skills and scripts are installed in HOME. */
    fun installed(): Boolean

    /** Installed tools bundle version, or an empty string when unknown. */
    fun version(): String

    /**
     * Installs or repairs the bundle. May be called from the main thread;
     * implementations must do the work off it and report on the main thread.
     */
    fun ensureInstalled(callback: Callback)

    fun interface Callback {
        fun onToolsResult(ok: Boolean, message: String?)
    }
}
