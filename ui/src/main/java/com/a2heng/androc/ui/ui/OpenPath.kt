package com.a2heng.androc.ui.ui

import android.content.Context
import com.a2heng.androc.ui.FilesActivity
import com.a2heng.androc.ui.PreviewActivity
import com.a2heng.androc.ui.data.AppModel

/**
 * 打开文本/Markdown 里的文件或文件夹路径：
 * - 文件夹：打开文件页并直接进入该目录（和底部「文件」入口同一个 FilesActivity）；
 * - 文件：打开统一预览 PreviewActivity；
 * - 查不到但看起来是文件：仍进预览页，由错误态显示原因。
 */
suspend fun openLocalPath(
    context: Context,
    model: AppModel,
    raw: String,
    baseDir: String,
    homeDir: String = model.homeDir,
    sessionId: String? = null,
) {
    val abs = resolveFileRef(raw, baseDir, homeDir)
    val info = model.resolveFsPathInfo(abs, "")
    if (info?.isDirectory == true) {
        FilesActivity.start(context, info.path, sessionId, useRemembered = false)
        return
    }
    PreviewActivity.startFile(context, abs)
}
