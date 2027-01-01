package com.a2heng.androc.contracts

/**
 * The UI-facing surface of the on-device opencode kernel.
 *
 * The UI must never start a process, touch the Termux prefix or know about
 * sandbox/runtime. It starts the controller, observes the state and receives a
 * [RuntimeConnection]. Every product that embeds a kernel supplies one
 * implementation; the UI-only product supplies none.
 *
 * All methods are safe to call from the main thread unless documented
 * otherwise. Implementations own their threading and must notify listeners on
 * the main thread.
 */
interface RuntimeController {
    /** Current lifecycle state. */
    fun state(): RuntimeState

    /**
     * Connection for the running server, or `null` when [state] is not
     * [RuntimeState.READY].
     */
    fun connection(): RuntimeConnection?

    /**
     * One-time pairing link for the official opencode clients, or `null`
     * if the server is not ready. The link expires; ask again for a new one.
     */
    fun pairingLink(): String?

    /** Starts toolbox repair (if needed) and the server. Idempotent. */
    fun start()

    /** Stops the server and releases its foreground service. Idempotent. */
    fun stop()

    fun addListener(listener: Listener)

    fun removeListener(listener: Listener)

    interface Listener {
        /** Called on the main thread whenever [state] changes. */
        fun onRuntimeStateChanged(state: RuntimeState)

        /**
         * Called on the main thread once a new connection is ready. A listener
         * that was added while already ready receives it immediately.
         */
        fun onRuntimeConnected(connection: RuntimeConnection) {
        }
    }
}
