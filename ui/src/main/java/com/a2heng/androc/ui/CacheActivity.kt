package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.data.SessionInfo
import com.a2heng.androc.ui.ui.OcTheme
import com.a2heng.androc.ui.ui.SessionCacheScreen

/** 独立缓存页：会话列表和会话里点命中率都走这里，返回由系统 Activity 转场收回。 */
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
        model.openCache(session)
        setContent {
            OcTheme(themeMode = model.themeMode, appearance = model.appearance, customColor = androidx.compose.ui.graphics.Color(model.themeCustomColor.toInt())) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MiuixTheme.colorScheme.background,
                    contentColor = MiuixTheme.colorScheme.onBackground,
                ) {
                    SessionCacheScreen(
                        model = model,
                        session = model.cacheTarget ?: session,
                        standalone = true,
                        onBack = { finish() },
                        onOpenChat = { target ->
                            if (model.current?.id != target.id) ChatActivity.start(this, target)
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) AppModelStore.get(application).closeCache()
        super.onDestroy()
    }
}
