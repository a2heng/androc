package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import com.a2heng.androc.ui.rememberAndrocUriHandler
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
        private const val EXTRA_TOKEN = "chat_token"

        fun start(context: Context, session: SessionInfo) {
            val intent = Intent(context, ChatActivity::class.java).apply {
                putExtra(EXTRA_ID, session.id)
                putExtra(EXTRA_TITLE, session.title)
                putExtra(EXTRA_DIR, session.directory)
                putExtra(EXTRA_TOKEN, java.util.UUID.randomUUID().toString())
            }
            context.startActivity(intent)
        }
    }

    private var sessionId: String = ""
    private var token: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        sessionId = intent.getStringExtra(EXTRA_ID).orEmpty()
        token = intent.getStringExtra(EXTRA_TOKEN)
            ?: java.util.UUID.randomUUID().toString()
        val session = SessionInfo(
            id = sessionId,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            directory = intent.getStringExtra(EXTRA_DIR).orEmpty(),
        )
        // 不管 current 是否已经是它都要重新装载：返回后立刻再点同一个会话时，
        // 旧 Activity 的 onDestroy 可能刚把 messages 清掉。
        model.activeChatToken = token
        model.openSession(session, force = true)
        setContent {
            OcTheme(themeMode = model.themeMode, appearance = model.appearance, customColor = androidx.compose.ui.graphics.Color(model.themeCustomColor.toInt())) {
                // Markdown 里的 http(s) 链接统一走内置 BrowserActivity；缺少这个 provider
                // 时 Compose 默认的 LocalUriHandler 会调用系统 ACTION_VIEW 跳到外部浏览器。
                CompositionLocalProvider(LocalUriHandler provides rememberAndrocUriHandler()) {
                    ChatScreen(
                        model = model,
                        session = model.current ?: session,
                        standalone = true,
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val model = AppModelStore.get(application)
        if (model.activeChatToken != token) {
            // 上面已经有一个更新的 ChatActivity 接管了会话，这一层是旧页面。
            finish()
            return
        }
        if (model.current?.id != sessionId) {
            // 从缓存页/其它页面回来后状态被清过：重新装载，不要留空白页。
            model.openSession(
                SessionInfo(
                    id = sessionId,
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    directory = intent.getStringExtra(EXTRA_DIR).orEmpty(),
                ),
                force = true,
            )
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            // 同一会话快速重开时旧 Activity 的 onDestroy 会晚到：
            // 令牌已换成新页时绝对不能 closeSession，否则新页立刻变空白。
            val model = AppModelStore.get(application)
            if (model.activeChatToken == token) {
                model.activeChatToken = null
                model.closeSession()
            }
        }
        super.onDestroy()
    }
}