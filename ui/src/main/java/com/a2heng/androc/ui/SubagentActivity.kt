package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.ui.StandalonePage
import com.a2heng.androc.ui.ui.SubagentScreen

/**
 * 子代理（task / subagent 工具）的临时只读页：
 * 完整沿用聊天卡片样式，默认小档，没有输入框，也不能选模型/模式。
 */
class SubagentActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_SESSION = "session"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, sessionID: String, title: String) {
            val intent = Intent(context, SubagentActivity::class.java).apply {
                putExtra(EXTRA_SESSION, sessionID)
                putExtra(EXTRA_TITLE, title)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        val sessionID = intent.getStringExtra(EXTRA_SESSION).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        setContent {
            StandalonePage(model) {
                SubagentScreen(
                    model = model,
                    sessionID = sessionID,
                    title = title,
                    onBack = { finish() },
                )
            }
        }
    }
}
