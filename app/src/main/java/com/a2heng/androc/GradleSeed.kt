package com.a2heng.androc

import android.content.Context
import android.util.Log
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * APK 版首次启动时铺好 Gradle 依赖缓存（~/.gradle/caches/modules-2）。
 *
 * 这样端侧第一次构建 Android 项目也能直接 `--offline`，不需要联网下载
 * AGP / Gradle 插件依赖。缓存由 PC 上同版本 Gradle 构建生成。
 */
internal object GradleSeed {
    private const val TAG = "AndrocGradleSeed"
    private const val ASSET = "android/gradle-deps.tar.zst"
    private const val MARKER = ".androc-seed-v1"
    private val LOCK = Any()

    private fun gradleHome(ctx: Context): File = File(LocalRuntime.homeDir(ctx), ".gradle")

    @JvmStatic
    fun ready(ctx: Context): Boolean {
        if (!hasBundled(ctx)) return true
        return File(gradleHome(ctx), MARKER).isFile
    }

    private fun hasBundled(ctx: Context): Boolean = try {
        ctx.assets.open(ASSET).close()
        true
    } catch (_: Exception) {
        false
    }

    @JvmStatic
    @Throws(IOException::class)
    fun ensure(ctx: Context) {
        val userHome = LocalRuntime.homeDir(ctx)
        val gradleHome = gradleHome(ctx)
        val marker = File(gradleHome, MARKER)
        if (marker.isFile) return
        if (!hasBundled(ctx)) {
            Log.i(TAG, "no gradle seed asset, skip")
            return
        }
        synchronized(LOCK) {
            if (marker.isFile) return
            if (!gradleHome.isDirectory && !gradleHome.mkdirs() && !gradleHome.isDirectory) {
                throw IOException("cannot create $gradleHome")
            }
            // 旧版误把归档解到 ~/.gradle 里面，先清掉嵌套目录。
            RuntimeAssets.deleteTree(File(gradleHome, ".gradle"))
            Log.i(TAG, "extracting $ASSET -> $userHome")
            PrepareProgress.start("正在准备 Gradle 依赖缓存…")
            BufferedInputStream(ctx.assets.open(ASSET), 1 shl 16).use { raw ->
                ZstdCompressorInputStream(raw).use { dec ->
                    TarArchiveInputStream(dec).use { tar ->
                        // 归档路径是 .gradle/...，所以要解到用户 home，而不是 ~/.gradle。
                        RuntimeAssets.extract(tar, userHome) { f, b -> PrepareProgress.tick(f, b) }
                    }
                }
            }
            marker.createNewFile()
            Log.i(TAG, "gradle seed ready")
        }
    }
}
