package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.ui.SettingsScreen
import com.a2heng.androc.ui.ui.StandalonePage

/** 独立设置页：返回由系统 Activity 预测式转场收回。 */
class SettingsActivity : ComponentActivity() {
    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        setContent {
            StandalonePage(model) {
                SettingsScreen(model)
            }
        }
    }
}
