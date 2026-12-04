package com.a2heng.androc.ui.data

import android.app.Application

/** 跨 Activity 共享同一个 AppModel（连接、SSE、会话都不重复建）。 */
object AppModelStore {
    @Volatile
    private var instance: AppModel? = null

    fun get(app: Application): AppModel {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: AppModel(app).also { instance = it }
        }
    }
}
