package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.ui.StandalonePage
import com.a2heng.androc.ui.ui.TerminalScreen

/** 独立终端页：返回由系统 Activity 预测式转场收回。 */
class TerminalActivity : ComponentActivity() {
    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, TerminalActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        setContent {
            StandalonePage(model) {
                TerminalScreen(model, standalone = true)
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) AppModelStore.get(application).detachPty()
        super.onDestroy()
    }
}
