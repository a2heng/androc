package com.a2heng.androc.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.a2heng.androc.ui.data.AppModelStore
import com.a2heng.androc.ui.ui.GitScreen
import com.a2heng.androc.ui.ui.StandalonePage

/** 独立 Git 页：和文件 / 终端一样从聊天按钮或外部入口打开。 */
class GitActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_DIR = "directory"

        fun start(context: Context, directory: String?) {
            val intent = Intent(context, GitActivity::class.java).apply {
                if (!directory.isNullOrBlank()) putExtra(EXTRA_DIR, directory)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = AppModelStore.get(application)
        val directory = intent.getStringExtra(EXTRA_DIR)
            ?: model.current?.directory
            ?: model.gitDirectory
            ?: model.homeDir
        // 和原来聊天内层页一样：进入前先 openGit，GitScreen 只负责渲染返回值。
        model.openGit(directory)
        setContent {
            StandalonePage(model) {
                GitScreen(model, directory, standalone = true, onBack = { finish() })
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) AppModelStore.get(application).closeGit()
        super.onDestroy()
    }
}
