package com.a2heng.androc.plugin

/** Shared names for the headless plugin APK contract. */
object PluginContract {
    /** Service action every plugin declares. */
    const val ACTION_BIND: String = "com.a2heng.androc.plugin.BIND"

    /** Signature-level permission; only plugins signed with the same key can bind. */
    const val PERMISSION: String = "com.a2heng.androc.permission.PLUGIN"

    /** Metadata asset inside the plugin APK. */
    const val ASSET_MANIFEST: String = "plugin.json"

    /** Category ids. */
    const val CATEGORY_CORE: String = "core"
    const val CATEGORY_RUNTIME: String = "runtime"
    const val CATEGORY_ANDROID: String = "android"
    const val CATEGORY_OTHER: String = "other"
}
