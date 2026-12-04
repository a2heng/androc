package com.a2heng.androc.ui.data

/**
 * 当前 APK 的发行版，由 app 模块在启动时写入。
 *
 * 只有三种：ui / oc / apk。自更新按同名 APK 下载。
 */
object AppBuild {
    @Volatile
    var flavor: String = "ui"

    val isUi: Boolean get() = flavor == "ui"
}
