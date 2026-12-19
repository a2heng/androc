package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.data.SessionInfo
import com.a2heng.androc.ui.ui.OcTheme
import com.a2heng.androc.ui.ui.SessionCacheScreen
import com.a2heng.androc.ui.ui.StandalonePage

/** 独立上下文 / 缓存页：会话列表、对话底栏的「ctx」和「命中」都打开同一张官方 Context 页。 */
class CacheActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_ID = "session_id"
        private const val EXTRA_TITLE = "session_title"
        private const val EXTRA_DIR = "session_dir"

        fun start(context: Context, session: SessionInfo) {
            val intent = Intent(context, CacheActivity::class.java).apply {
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
        // 用列表里的完整会话（tokens/model/cost）补全，避免首帧只拿到裸 id。
        val full = model.sessionById(session.id) ?: model.sessions.firstOrNull { it.id == session.id }
        val target = full?.copy(
            title = session.title.ifBlank { full.title },
            directory = session.directory.ifBlank { full.directory },
        ) ?: session
        model.openCache(target)
        setContent {
            StandalonePage(model) {
                SessionCacheScreen(
                    model = model,
                    session = model.cacheTarget ?: target,
                    standalone = true,
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) AppModelStore.get(application).closeCache()
        super.onDestroy()
    }
}
