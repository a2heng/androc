package com.a2heng.androc

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Process
import android.util.Log
import org.json.JSONObject

/**
 * 把本机 opencode 服务的信息（URL + 凭据）交给同一台手机上的其它客户端，
 * 用户不需要手动复制密码。
 *
 * 与 OpenCode Mobile（子模块 `mobile/`）的对接点：客户端查询
 * `content://<applicationId>.local-server/info`，拿到含 `url`、`username`、
 * `password`、`running`、`port` 的 JSON。
 *
 * 只读；导出但受普通权限 `com.a2heng.androc.permission.LOCAL_SERVER_INFO` 保护。
 * 任何在清单里声明该权限的 App 都能查询；除已经在 127.0.0.1 上监听的服务外不暴露别的东西。
 */
class LocalServerInfoProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(COLUMNS)
        val info = JSONObject()
        try {
            val ctx = context
            info.put("url", "http://127.0.0.1:" + BuildConfig.SERVER_PORT)
            info.put("port", BuildConfig.SERVER_PORT)
            info.put("username", "opencode")
            info.put("password", if (ctx == null) "" else LocalRuntime.serverPassword(ctx))
            info.put("running", LocalRuntime.running())
            info.put("pid", Process.myPid())
            info.put("app", "androc")
        } catch (e: Exception) {
            Log.w(TAG, "no se pudo preparar la info del servidor local: $e")
        }
        cursor.addRow(arrayOf<Any>(info.toString()))
        return cursor
    }

    override fun getType(uri: Uri): String = "application/json"

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("solo lectura")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException("solo lectura")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = throw UnsupportedOperationException("solo lectura")

    companion object {
        private const val TAG = "OpenCodeLocal"
        const val AUTHORITY_SUFFIX: String = ".local-server"
        val PERMISSION: String = BuildConfig.APPLICATION_ID + ".permission.LOCAL_SERVER_INFO"
        internal val COLUMNS = arrayOf("info")
    }
}
