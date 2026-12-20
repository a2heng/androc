package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.data.SessionInfo
import com.a2heng.androc.ui.ui.SessionMediaScreen
import com.a2heng.androc.ui.ui.StandalonePage

/**
 * 独立会话媒体页：聊天顶栏图片按钮进入，和文件 / 终端 / Git 一样走 Activity。
 * 页面直接按服务端返回顺序铺开全部媒体，点任意条目在当前页内查看，返回回到列表。
 */
class MediaActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_ID = "session_id"
        private const val EXTRA_TITLE = "session_title"
        private const val EXTRA_DIR = "session_dir"

        fun start(context: Context, session: SessionInfo) {
            val intent = Intent(context, MediaActivity::class.java).apply {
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
        // 不要带着聊天/文件页上次留下的预览进入媒体页；但已有更新的预览页时不能清掉它。
        if (model.activePreviewToken == null) model.closeFile()
        setContent {
            StandalonePage(model) {
                SessionMediaScreen(model, session)
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            val model = AppModelStore.get(application)
            if (model.activePreviewToken == null) model.closeFile()
        }
        super.onDestroy()
    }
}
