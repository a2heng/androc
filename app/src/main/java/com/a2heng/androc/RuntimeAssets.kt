package com.a2heng.androc

import android.content.Context
import android.util.Log
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

/**
 * 内置 runtime-core（assets/runtime/rootfs.tar.zst）的解压与定位。
 *
 * oc/apk 自带这一份，装完就能起本机 OpenCode；ui 不带，只能连远程。
 */

/** 启动解压进度（仅 UI 展示，不参与业务逻辑）。 */
object PrepareProgress {
    @Volatile var stage: String = ""
    @Volatile var files: Long = 0
    @Volatile var bytes: Long = 0

    fun start(s: String) { stage = s; files = 0; bytes = 0 }
    fun tick(f: Long, b: Long) { files = f; bytes = b }
    fun describe(): String {
        val mb = bytes / (1024 * 1024)
        return if (files > 0) "$stage（$files 个文件 / ${mb}MB）" else stage
    }
}

internal object RuntimeAssets {
    private const val TAG = "OpenCodeRuntimeAssets"
    private val ASSETS = arrayOf("runtime/rootfs.tar.zst", "runtime/rootfs.tar.xz")
    private const val MARKER = ".installed-v2"

    /** OC 额外工具层（jq/rg/fd/build-base/cmake/zip/rsync 等），解压进 rootfs。 */
    private const val TOOLS_ASSET = "runtime/oc-tools.tar.zst"
    private const val TOOLS_MARKER = ".androc-oc-tools-v1"

    /** 同一进程里可能同时有多个启动请求；解压必须串行，否则会互相删掉半成品。 */
    private val LOCK = Any()

    /** 已解压的 rootfs，或 null。 */
    @JvmStatic
    fun rootfs(ctx: Context): File? {
        val root = File(ctx.filesDir, "runtime-core")
        val marker = File(root, MARKER)
        val fs = File(root, "rootfs")
        return if (marker.isFile && fs.isDirectory) fs else null
    }

    /** 有内置 asset 但还没解压。 */
    @JvmStatic
    fun pending(ctx: Context): Boolean = rootfs(ctx) == null && hasBundled(ctx)

    @JvmStatic
    fun available(ctx: Context): Boolean = rootfs(ctx) != null

    private fun hasBundled(ctx: Context): Boolean = ASSETS.any {
        try {
            ctx.assets.open(it).close()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** OC 工具层是否已解压；没有内置工具层的构建视为就绪。 */
    @JvmStatic
    fun toolsReady(ctx: Context): Boolean {
        val fs = rootfs(ctx) ?: return true
        if (!hasBundledTools(ctx)) return true
        return File(fs, TOOLS_MARKER).isFile
    }

    private fun hasBundledTools(ctx: Context): Boolean = try {
        ctx.assets.open(TOOLS_ASSET).close()
        true
    } catch (_: Exception) {
        false
    }

    /** 把 OC 工具层叠到指定 rootfs；APK 的 Android pack 也用它。 */
    @JvmStatic
    @JvmOverloads
    @Throws(IOException::class)
    fun ensureTools(ctx: Context, fs: File? = rootfs(ctx)) {
        if (fs == null || !fs.isDirectory) return
        val marker = File(fs, TOOLS_MARKER)
        if (marker.isFile) return
        if (!hasBundledTools(ctx)) {
            Log.i(TAG, "no oc tools asset, skip")
            return
        }
        synchronized(LOCK) {
            if (marker.isFile) return
            try {
                PrepareProgress.start("正在解压终端工具层…")
                BufferedInputStream(ctx.assets.open(TOOLS_ASSET), 1 shl 18).use { raw ->
                    ZstdCompressorInputStream(raw).use { dec ->
                        TarArchiveInputStream(dec).use { tar ->
                            Log.i(TAG, "extracting oc tools: $TOOLS_ASSET")
                            extract(tar, fs) { f, b -> PrepareProgress.tick(f, b) }
                        }
                    }
                }
            } catch (e: IOException) {
                Log.w(TAG, "oc tools layer failed: ${e.message}")
                throw e
            }
            marker.createNewFile()
        }
    }

    private fun bundledAsset(ctx: Context): String? = ASSETS.firstOrNull {
        try {
            ctx.assets.open(it).close()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 解压内置 runtime；已解压时直接返回。 */
    @JvmStatic
    @Throws(IOException::class)
    fun ensure(ctx: Context): File {
        synchronized(LOCK) {
            rootfs(ctx)?.let { return it }
            val root = File(ctx.filesDir, "runtime-core")
            // 上一次解压可能被系统杀掉，留下半成品和断掉的 symlink；先清干净再从头解。
            deleteTree(root)
            if (!root.mkdirs() && !root.isDirectory) throw IOException("cannot create $root")
            val asset = bundledAsset(ctx) ?: throw IOException("no runtime asset")
            Log.i(TAG, "extracting runtime: $asset")
            try {
                PrepareProgress.start("正在解压 OpenCode 运行时…")
                BufferedInputStream(ctx.assets.open(asset), 1 shl 18).use { raw ->
                    val dec: InputStream =
                        if (asset.endsWith(".zst")) ZstdCompressorInputStream(raw) else XZInputStream(raw)
                    dec.use { TarArchiveInputStream(it).use { tar -> extract(tar, root) { f, b -> PrepareProgress.tick(f, b) } } }
                }
            } catch (e: Exception) {
                // 不留下半个 rootfs，下一次启动可以重新解压。
                deleteTree(root)
                throw e
            }
            File(root, MARKER).createNewFile()
            Log.i(TAG, "runtime ready: " + File(root, "rootfs"))
            return File(root, "rootfs")
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun extract(tar: TarArchiveInputStream, dest: File, onProgress: ((Long, Long) -> Unit)? = null) {
        val buf = ByteArray(1 shl 18)
        var entry: TarArchiveEntry? = tar.nextEntry
        var fileCount = 0L
        var byteCount = 0L
        while (entry != null) {
            val e = entry!!
            val out = File(dest, safeEntryName(e.name))
            when {
                e.isDirectory -> {
                    if (!out.isDirectory && !out.mkdirs() && !out.isDirectory) {
                        throw IOException("cannot create $out")
                    }
                }
                e.isLink -> {
                    // 硬链接：解压时直接链到目标；目标不可用时退化为复制。
                    val target = File(dest, safeEntryName(e.linkName))
                    out.parentFile?.mkdirs()
                    Files.deleteIfExists(out.toPath())
                    try {
                        Files.createLink(out.toPath(), target.toPath())
                    } catch (_: Exception) {
                        Files.copy(target.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                }
                e.isSymbolicLink -> {
                    out.parentFile?.mkdirs()
                    // File.exists() 会跟随断链返回 false，断链本身还在；必须按路径删。
                    Files.deleteIfExists(out.toPath())
                    Files.createSymbolicLink(out.toPath(), Paths.get(e.linkName))
                }
                else -> {
                    out.parentFile?.mkdirs()
                    Files.deleteIfExists(out.toPath())
                    BufferedOutputStream(FileOutputStream(out), 1 shl 18).use { os ->
                        var n = tar.read(buf)
                        while (n > 0) {
                            os.write(buf, 0, n)
                            byteCount += n
                            n = tar.read(buf)
                        }
                    }
                    fileCount++
                    if (onProgress != null && (fileCount and 31L) == 0L) onProgress(fileCount, byteCount)
                    val mode = e.mode
                    if ((mode and 0x49) != 0) { // 0111: 可执行
                        out.setExecutable(true, false)
                        out.setReadable(true, false)
                    } else if ((mode and 0x124) != 0) { // 0444: 可读
                        out.setReadable(true, false)
                    }
                }
            }
            entry = tar.nextEntry
        }
        onProgress?.invoke(fileCount, byteCount)
    }

    @JvmStatic
    @Throws(IOException::class)
    fun safeEntryName(name: String): String {
        val parts = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." } || name.startsWith("/")) {
            throw IOException("unsafe tar entry $name")
        }
        return parts.joinToString("/")
    }

    @JvmStatic
    fun deleteTree(file: File?): Boolean {
        if (file == null) return true
        val path: Path = file.toPath()
        return try {
            // 断掉的 symlink 用 File.exists() 看不见，必须用 NOFOLLOW_LINKS。
            if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                Files.deleteIfExists(path)
                return !Files.exists(path, LinkOption.NOFOLLOW_LINKS)
            }
            Files.newDirectoryStream(path).use { kids: DirectoryStream<Path> ->
                for (kid in kids) deleteTree(kid.toFile())
            }
            Files.deleteIfExists(path)
            !Files.exists(path, LinkOption.NOFOLLOW_LINKS)
        } catch (e: IOException) {
            Log.w(TAG, "cannot delete $path: ${e.message}")
            false
        }
    }
}
