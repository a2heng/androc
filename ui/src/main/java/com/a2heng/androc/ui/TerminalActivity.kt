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
        private const val EXTRA_AGGREGATE = "aggregate_sessions"

        fun start(context: Context, aggregate: Boolean = false) {
            val intent = Intent(context, TerminalActivity::class.java).apply {
                putExtra(EXTRA_AGGREGATE, aggregate)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        val aggregate = intent.getBooleanExtra(EXTRA_AGGREGATE, false)
        setContent {
            StandalonePage(model) {
                TerminalScreen(model, aggregate = aggregate, standalone = true)
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) AppModelStore.get(application).detachPty()
        super.onDestroy()
    }
}
