package com.a2heng.androc

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Runs commands inside the musl/Alpine rootfs.
 *
 * Rootfs priority: built-in android pack (apk flavor) → runtime/<ver>/rootfs →
 * built-in runtime-core (oc/apk) → legacy packs.
 */
internal object MuslRootfs {
    private const val TAG = "OpenCodeMusl"

    @JvmStatic
    fun dir(ctx: Context): File? {
        // 1) full flavor 内置的 Android 工具链 rootfs（JDK/SDK/Gradle）
        AndroidAssets.rootfs(ctx)?.let { return it }
        // 2) 已安装的 Android 包（兼容旧安装）
        packRootfs(ctx, "android")?.let { return it }
        // 3) OC 运行时：files/runtime/<ver>/rootfs
        val runtime = File(ctx.filesDir, "runtime")
        val versions = runtime.listFiles { f: File -> f.isDirectory }
        if (versions != null) {
            val best = versions
                .filter { File(it, "rootfs").isDirectory }
                .maxByOrNull { it.name }
            if (best != null) return File(best, "rootfs")
        }
        // 4) 内置 runtime
        RuntimeAssets.rootfs(ctx)?.let { return it }
        // 5) 兼容：旧版 runtime-core 包
        return packRootfs(ctx, "runtime-core")
    }

    private fun packRootfs(ctx: Context, id: String): File? {
        val parent = File(ctx.filesDir, "packs/$id")
        val dirs = parent.listFiles { f: File -> f.isDirectory } ?: return null
        if (dirs.isEmpty()) return null
        val best = dirs.maxBy { it.name }
        val rootfs = File(best, "rootfs")
        return if (rootfs.isDirectory) rootfs else null
    }

    @JvmStatic
    fun available(ctx: Context): Boolean = dir(ctx) != null

    /** Debug helper: run a shell command and return stdout+stderr. */
    @JvmStatic
    fun run(ctx: Context, command: String): String {
        if (dir(ctx) == null) return "musl rootfs not installed"
        return try {
            LocalRuntime.runInSandbox(ctx, command, 120000, 1 shl 20)
        } catch (e: Exception) {
            "error: " + e.message
        }
    }
}
