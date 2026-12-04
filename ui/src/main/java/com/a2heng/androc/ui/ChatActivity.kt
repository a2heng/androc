package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.data.SessionInfo
import com.a2heng.androc.ui.ui.ChatScreen
import com.a2heng.androc.ui.ui.OcTheme

/**
 * 独立会话 Activity：会话列表在下面的 Activity 里，这个 Activity 叠在上面。
 * 返回时交给系统做 Activity 级预测式返回，不需要在单个 Activity 里自绘 progress。
 */
class ChatActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_ID = "session_id"
        private const val EXTRA_TITLE = "session_title"
        private const val EXTRA_DIR = "session_dir"

        fun start(context: Context, session: SessionInfo) {
            val intent = Intent(context, ChatActivity::class.java).apply {
                putExtra(EXTRA_ID, session.id)
                putExtra(EXTRA_TITLE, session.title)
                putExtra(EXTRA_DIR, session.directory)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        val session = SessionInfo(
            id = intent.getStringExtra(EXTRA_ID).orEmpty(),
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            directory = intent.getStringExtra(EXTRA_DIR).orEmpty(),
        )
        if (model.current?.id != session.id) model.openSession(session)
        setContent {
            OcTheme(themeMode = model.themeMode, appearance = model.appearance) {
                ChatScreen(
                    model = model,
                    session = model.current ?: session,
                    standalone = true,
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) AppModelStore.get(application).closeSession()
        super.onDestroy()
    }
}