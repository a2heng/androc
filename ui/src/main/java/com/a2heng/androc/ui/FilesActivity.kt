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
        private const val EXTRA_DIR = "directory"
        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_USE_REMEMBERED = "use_remembered"

        fun start(
            context: Context,
            directory: String? = null,
            sessionId: String? = null,
            useRemembered: Boolean = true,
        ) {
            val intent = Intent(context, FilesActivity::class.java).apply {
                if (!directory.isNullOrBlank()) putExtra(EXTRA_DIR, directory)
                if (!sessionId.isNullOrBlank()) putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_USE_REMEMBERED, useRemembered)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        setContent {
            StandalonePage(model) {
                FilesScreen(
                    model,
                    wide = false,
                    standalone = true,
                    startDir = intent.getStringExtra(EXTRA_DIR),
                    sessionId = intent.getStringExtra(EXTRA_SESSION_ID),
                    useRememberedDir = intent.getBooleanExtra(EXTRA_USE_REMEMBERED, true),
                )
            }
        }
    }
}
