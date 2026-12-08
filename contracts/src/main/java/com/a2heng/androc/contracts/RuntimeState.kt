package com.a2heng.androc.contracts

/**
 * Lifecycle state of the on-device opencode kernel.
 */
enum class RuntimeState {
    /** No server process; nothing is listening. */
    STOPPED,

    /** Toolbox repair or server startup is in progress. */
    STARTING,

    /** The HTTP API answers and [RuntimeController.connection] is usable. */
    READY,

    /** Startup failed; the reason is in the kernel log. */
    FAILED;

    val isRunning: Boolean get() = this == STARTING || this == READY

    val isReady: Boolean get() = this == READY
}
