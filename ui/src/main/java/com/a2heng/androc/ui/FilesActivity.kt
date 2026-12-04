package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.ui.FilesScreen
import com.a2heng.androc.ui.ui.StandalonePage

/** 独立文件页：返回由系统 Activity 预测式转场收回。 */
class FilesActivity : ComponentActivity() {
    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, FilesActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        setContent {
            StandalonePage(model) {
                FilesScreen(model, wide = false, standalone = true)
            }
        }
    }
}
