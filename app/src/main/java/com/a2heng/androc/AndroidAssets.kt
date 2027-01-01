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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths

/**
 * apk flavor 内置的 Android 工具链包（assets/android/pack.tar.zst）。
 * 包结构与内置包规范一致：顶层含 skills/ 和 rootfs/。
 */
internal object AndroidAssets {
    private const val TAG = "OpenCodeAndroidAssets"
    const val PACK_VERSION = "builtin"
    private val ASSETS = arrayOf("android/pack.tar.zst", "android/pack.tar.xz")
    private const val MARKER = ".installed-v1"
    private val LOCK = Any()

    @JvmStatic
    fun packDir(ctx: Context): File? {
        val dir = File(ctx.filesDir, "packs/android/$PACK_VERSION")
        // 兼容旧目录名 bundled：直接改名，避免升级后重新解压 400MB。
        val legacy = File(ctx.filesDir, "packs/android/bundled")
        if (!File(dir, MARKER).isFile && File(legacy, MARKER).isFile) {
            legacy.renameTo(dir)
        }
        val marker = File(dir, MARKER)
        return if (marker.isFile && File(dir, "rootfs").isDirectory) dir else null
    }

    @JvmStatic
    fun rootfs(ctx: Context): File? {
        val dir = packDir(ctx) ?: return null
        val fs = File(dir, "rootfs")
        if (!fs.isDirectory) return null
        ensureSdkMeta(ctx, fs)
        return fs
    }

    /**
     * 旧 pack 里 platforms/android-37.0 缺 package.xml（AGP 9 会报
     * "Failed to find target android-37.0"）。用一个 18KB 的小补丁层自愈，
     * 避免重新分发 400MB 的 android pack。
     */
    private fun ensureSdkMeta(ctx: Context, rootfs: File) {
        val xml = File(rootfs, "opt/android-sdk/platforms/android-37.0/package.xml")
        if (xml.isFile) return
        synchronized(LOCK) {
            if (xml.isFile) return
            try {
                BufferedInputStream(ctx.assets.open("android/sdk-meta.tar.zst"), 1 shl 13).use { raw ->
                    ZstdCompressorInputStream(raw).use { dec ->
                        TarArchiveInputStream(dec).use { tar ->
                            RuntimeAssets.extract(tar, rootfs)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "sdk meta patch failed: ${e.message}")
            }
        }
    }

    @JvmStatic
    fun hasBundled(ctx: Context): Boolean = ASSETS.any {
        try {
            ctx.assets.open(it).close()
            true
        } catch (_: Exception) {
            false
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

    @JvmStatic
    fun available(ctx: Context): Boolean = rootfs(ctx) != null || hasBundled(ctx)

    @JvmStatic
    @Throws(IOException::class)
    fun ensure(ctx: Context): File? {
        synchronized(LOCK) {
            val existing = rootfs(ctx)
            if (existing != null) {
                repairPermissions(existing)
                ensureSkillsInstalled(ctx, packDir(ctx))
                return existing
            }
            if (!hasBundled(ctx)) return null
            val parent = File(ctx.filesDir, "packs/android")
            val dir = File(parent, PACK_VERSION)
            deleteTree(dir)
            if (!dir.mkdirs() && !dir.isDirectory) throw IOException("cannot create $dir")
            val asset = bundledAsset(ctx) ?: return null
            Log.i(TAG, "extracting built-in android pack: $asset")
            try {
                PrepareProgress.start("正在解压 Android 工具链…")
                BufferedInputStream(ctx.assets.open(asset), 1 shl 16).use { raw ->
                    val dec: InputStream =
                        if (asset.endsWith(".zst")) ZstdCompressorInputStream(raw) else XZInputStream(raw)
                    dec.use { TarArchiveInputStream(it).use { tar -> extract(tar, dir) { f, b -> PrepareProgress.tick(f, b) } } }
                }
            } catch (e: Exception) {
                deleteTree(dir)
                throw e
            }
            File(dir, MARKER).createNewFile()
            ensureSkillsInstalled(ctx, dir)
            Log.i(TAG, "built-in android pack ready")
            return File(dir, "rootfs")
        }
    }

    private fun repairPermissions(rootfs: File) {
        chmod755(
            File(rootfs, "opt/android-sdk/build-tools/36.0.0"),
            "aapt", "aapt2", "aidl", "dexdump", "split-select", "zipalign",
            "apksigner", "d8", "dx", "sdkmanager", "avdmanager",
        )
        chmod755(File(rootfs, "opt/android-sdk/platform-tools"), "adb", "fastboot", "sqlite3", "mke2fs")
        chmod755(File(rootfs, "opt/platform-tools"), "adb", "fastboot", "sqlite3", "mke2fs")
        chmod755(File(rootfs, "opt/gradle/gradle-9.9.1/bin"), "gradle")
        val fixexec = File(rootfs, "usr/local/lib/fixexec.so")
        if (fixexec.isFile) fixexec.setReadable(true, false)
    }

    private fun chmod755(dir: File?, vararg names: String) {
        if (dir == null || !dir.isDirectory) return
        for (name in names) {
            val f = File(dir, name)
            if (f.isFile) {
                f.setExecutable(true, false)
                f.setReadable(true, false)
            }
        }
    }

    /** 把 APK assets/skills 和包内 skills 复制到两个 opencode 配置目录。 */
    @JvmStatic
    fun ensureSkillsInstalled(ctx: Context, dir: File?) {
        val home = LocalRuntime.homeDir(ctx)
        val stamp = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val markerName = ".assets-skills-$stamp"
        val configDirs = arrayOf(
            File(home, ".config/opencode"),
            File(home, ".config/opencode-android"),
        )
        // 新布局：skills 作为 APK assets 分发（与工具链 tar 解耦）。
        try {
            val names = ctx.assets.list("skills")
            if (names != null && names.isNotEmpty()) {
                for (config in configDirs) {
                    val dest = File(config, "skills")
                    if (stamp > 0L && File(config, markerName).isFile) continue
                    for (name in names) {
                        try {
                            copyAssetTree(ctx, "skills/$name", File(dest, name))
                        } catch (e: IOException) {
                            Log.w(TAG, "copy asset skill failed: $name", e)
                        }
                    }
                    runCatching { if (config.mkdirs() || config.isDirectory) File(config, markerName).createNewFile() }
                }
                return
            }
        } catch (_: IOException) {
        }
        // 向后兼容：旧 pack 把 skills/ 放在解压目录里。
        if (dir == null) return
        val src = File(dir, "skills")
        val children = src.listFiles { f: File -> f.isDirectory } ?: return
        if (children.isEmpty()) return
        for (config in configDirs) {
            val dest = File(config, "skills")
            for (child in children) {
                try {
                    copyTree(child, File(dest, child.name))
                } catch (e: IOException) {
                    Log.w(TAG, "copy skill failed: ${child.name}", e)
                }
            }
        }
    }

    @Throws(IOException::class)
    private fun copyAssetTree(ctx: Context, assetPath: String, dest: File) {
        val children = ctx.assets.list(assetPath)
        if (children != null && children.isNotEmpty()) {
            if (!dest.isDirectory && !dest.mkdirs() && !dest.isDirectory) {
                throw IOException("cannot create $dest")
            }
            for (child in children) {
                copyAssetTree(ctx, "$assetPath/$child", File(dest, child))
            }
            return
        }
        dest.parentFile?.mkdirs()
        ctx.assets.open(assetPath).use { input ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(1 shl 16)
                var n = input.read(buf)
                while (n > 0) {
                    out.write(buf, 0, n)
                    n = input.read(buf)
                }
            }
        }
    }

    @Throws(IOException::class)
    private fun extract(tar: TarArchiveInputStream, dest: File, onProgress: ((Long, Long) -> Unit)? = null) {
        var fileCount = 0L
        var byteCount = 0L
        while (true) {
            val e: TarArchiveEntry = tar.nextEntry ?: break
            val out = File(dest, RuntimeAssets.safeEntryName(e.name))
            when {
                e.isDirectory -> {
                    if (!out.isDirectory && !out.mkdirs() && !out.isDirectory) {
                        throw IOException("cannot create $out")
                    }
                }
                e.isSymbolicLink -> {
                    out.parentFile?.mkdirs()
                    Files.deleteIfExists(out.toPath())
                    Files.createSymbolicLink(out.toPath(), Paths.get(e.linkName))
                }
                else -> {
                    out.parentFile?.mkdirs()
                    Files.deleteIfExists(out.toPath())
                    BufferedOutputStream(FileOutputStream(out), 1 shl 16).use { os ->
                        val buf = ByteArray(1 shl 16)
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
                    if ((mode and 0x49) != 0) { // 0111
                        out.setExecutable(true, false)
                        out.setReadable(true, false)
                    } else if ((mode and 0x124) != 0) { // 0444
                        out.setReadable(true, false)
                    }
                }
            }
        }
        onProgress?.invoke(fileCount, byteCount)
    }
    @Throws(IOException::class)
    private fun copyTree(src: File, dest: File) {
        if (src.isDirectory) {
            if (!dest.isDirectory && !dest.mkdirs() && !dest.isDirectory) {
                throw IOException("cannot create $dest")
            }
            val children = src.listFiles() ?: return
            for (child in children) copyTree(child, File(dest, child.name))
        } else {
            dest.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(1 shl 16)
                    var n = input.read(buf)
                    while (n > 0) {
                        out.write(buf, 0, n)
                        n = input.read(buf)
                    }
                }
            }
        }
    }

    private fun deleteTree(file: File?): Boolean {
        if (file == null) return true
        val path: Path = file.toPath()
        return try {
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
