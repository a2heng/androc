package com.a2heng.androc;

import android.content.Context;
import android.util.Log;

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream;
import org.tukaani.xz.XZInputStream;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * apk flavor 内置的 Android 工具链包（assets/android/pack.tar.zst）。
 * 包结构与内置包规范一致：顶层含 skills/ 和 rootfs/。
 */
final class AndroidAssets {
    private static final String TAG = "OpenCodeAndroidAssets";
    static final String PACK_VERSION = "builtin";
    private static final String[] ASSETS = {"android/pack.tar.zst", "android/pack.tar.xz"};
    private static final String MARKER = ".installed-v1";
    private static final Object LOCK = new Object();

    private AndroidAssets() {
    }

    static File packDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "packs/android/" + PACK_VERSION);
        // 兼容旧目录名 bundled：直接改名，避免升级后重新解压 400MB。
        File legacy = new File(ctx.getFilesDir(), "packs/android/bundled");
        if (!new File(dir, MARKER).isFile() && new File(legacy, MARKER).isFile()) {
            //noinspection ResultOfMethodCallIgnored
            legacy.renameTo(dir);
        }
        File marker = new File(dir, MARKER);
        return marker.isFile() && new File(dir, "rootfs").isDirectory() ? dir : null;
    }

    static File rootfs(Context ctx) {
        File dir = packDir(ctx);
        if (dir == null) return null;
        File fs = new File(dir, "rootfs");
        if (!fs.isDirectory()) return null;
        ensureSdkMeta(ctx, fs);
        return fs;
    }

    /**
     * 旧 pack 里 platforms/android-37.0 缺 package.xml（AGP 9 会报
     * "Failed to find target android-37.0"）。用一个 18KB 的小补丁层自愈，
     * 避免重新分发 400MB 的 android pack。
     */
    private static void ensureSdkMeta(Context ctx, File rootfs) {
        File xml = new File(rootfs, "opt/android-sdk/platforms/android-37.0/package.xml");
        if (xml.isFile()) return;
        synchronized (LOCK) {
            if (xml.isFile()) return;
            try (java.io.InputStream raw = new java.io.BufferedInputStream(
                         ctx.getAssets().open("android/sdk-meta.tar.zst"), 1 << 13);
                 java.io.InputStream dec = new ZstdCompressorInputStream(raw);
                 TarArchiveInputStream tar = new TarArchiveInputStream(dec)) {
                RuntimeAssets.extract(tar, rootfs);
            } catch (Exception e) {
                android.util.Log.w(TAG, "sdk meta patch failed: " + e.getMessage());
            }
        }
    }

    static boolean hasBundled(Context ctx) {
        for (String a : ASSETS) {
            try { ctx.getAssets().open(a).close(); return true; } catch (Exception ignored) {}
        }
        return false;
    }

    private static String bundledAsset(Context ctx) {
        for (String a : ASSETS) {
            try { ctx.getAssets().open(a).close(); return a; } catch (Exception ignored) {}
        }
        return null;
    }

    static boolean available(Context ctx) {
        return rootfs(ctx) != null || hasBundled(ctx);
    }

    static File ensure(Context ctx) throws IOException {
        synchronized (LOCK) {
            File existing = rootfs(ctx);
            if (existing != null) {
                repairPermissions(existing);
                ensureSkillsInstalled(ctx, packDir(ctx));
                return existing;
            }
            if (!hasBundled(ctx)) return null;
            File parent = new File(ctx.getFilesDir(), "packs/android");
            File dir = new File(parent, PACK_VERSION);
            deleteTree(dir);
            if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("cannot create " + dir);
            String asset = bundledAsset(ctx);
            if (asset == null) return null;
            Log.i(TAG, "extracting built-in android pack: " + asset);
            try (InputStream raw = new BufferedInputStream(ctx.getAssets().open(asset), 1 << 16);
                 InputStream dec = asset.endsWith(".zst")
                         ? new ZstdCompressorInputStream(raw)
                         : new XZInputStream(raw);
                 TarArchiveInputStream tar = new TarArchiveInputStream(dec)) {
                extract(tar, dir);
            } catch (IOException | RuntimeException e) {
                deleteTree(dir);
                throw e;
            }
            File marker = new File(dir, MARKER);
            //noinspection ResultOfMethodCallIgnored
            marker.createNewFile();
            ensureSkillsInstalled(ctx, dir);
            Log.i(TAG, "built-in android pack ready");
            return new File(dir, "rootfs");
        }
    }

    private static void repairPermissions(File rootfs) {
        chmod755(new File(rootfs, "opt/android-sdk/build-tools/36.0.0"),
                "aapt", "aapt2", "aidl", "dexdump", "split-select", "zipalign",
                "apksigner", "d8", "dx", "sdkmanager", "avdmanager");
        chmod755(new File(rootfs, "opt/android-sdk/platform-tools"),
                "adb", "fastboot", "sqlite3", "mke2fs");
        chmod755(new File(rootfs, "opt/platform-tools"),
                "adb", "fastboot", "sqlite3", "mke2fs");
        chmod755(new File(rootfs, "opt/gradle/gradle-9.9.1/bin"),
                "gradle");
        File fixexec = new File(rootfs, "usr/local/lib/fixexec.so");
        if (fixexec.isFile()) fixexec.setReadable(true, false);
    }

    private static void chmod755(File dir, String... names) {
        if (dir == null || !dir.isDirectory()) return;
        for (String name : names) {
            File f = new File(dir, name);
            if (f.isFile()) {
                f.setExecutable(true, false);
                f.setReadable(true, false);
            }
        }
    }

    /** 把 APK assets/skills 和包内 skills 复制到两个 opencode 配置目录。 */
    static void ensureSkillsInstalled(Context ctx, File dir) {
        File home = LocalRuntime.homeDir(ctx);
        File[] configDirs = new File[] {
                new File(home, ".config/opencode"),
                new File(home, ".config/opencode-android"),
        };
        // New layout: skills shipped as APK assets (decoupled from toolchain tar).
        try {
            String[] names = ctx.getAssets().list("skills");
            if (names != null && names.length > 0) {
                for (File config : configDirs) {
                    File dest = new File(config, "skills");
                    for (String name : names) {
                        try {
                            copyAssetTree(ctx, "skills/" + name, new File(dest, name));
                        } catch (IOException e) {
                            Log.w(TAG, "copy asset skill failed: " + name, e);
                        }
                    }
                }
                return;
            }
        } catch (IOException ignored) {
        }
        // Backward compat: old packs included skills/ inside the extracted dir.
        if (dir == null) return;
        File src = new File(dir, "skills");
        File[] children = src.listFiles(File::isDirectory);
        if (children == null || children.length == 0) return;
        for (File config : configDirs) {
            File dest = new File(config, "skills");
            for (File child : children) {
                try {
                    copyTree(child, new File(dest, child.getName()));
                } catch (IOException e) {
                    Log.w(TAG, "copy skill failed: " + child.getName(), e);
                }
            }
        }
    }

    private static void copyAssetTree(Context ctx, String assetPath, File dest) throws IOException {
        String[] children = ctx.getAssets().list(assetPath);
        if (children != null && children.length > 0) {
            if (!dest.isDirectory() && !dest.mkdirs() && !dest.isDirectory()) {
                throw new IOException("cannot create " + dest);
            }
            for (String child : children) {
                copyAssetTree(ctx, assetPath + "/" + child, new File(dest, child));
            }
            return;
        }
        File parent = dest.getParentFile();
        if (parent != null) parent.mkdirs();
        try (InputStream in = ctx.getAssets().open(assetPath);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }

    private static void extract(TarArchiveInputStream tar, File dest) throws IOException {
        String root = dest.getCanonicalPath() + File.separator;
        org.apache.commons.compress.archivers.tar.TarArchiveEntry entry;
        while ((entry = tar.getNextTarEntry()) != null) {
            File out = new File(dest, entry.getName());
            String canonical = out.getCanonicalPath();
            if (!canonical.equals(dest.getCanonicalPath()) && !canonical.startsWith(root)) {
                throw new IOException("unsafe tar entry " + entry.getName());
            }
            if (entry.isDirectory()) {
                if (!out.isDirectory() && !out.mkdirs() && !out.isDirectory()) {
                    throw new IOException("cannot create " + out);
                }
            } else if (entry.isSymbolicLink()) {
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                java.nio.file.Files.deleteIfExists(out.toPath());
                java.nio.file.Files.createSymbolicLink(
                        out.toPath(), java.nio.file.Paths.get(entry.getLinkName()));
            } else {
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                java.nio.file.Files.deleteIfExists(out.toPath());
                try (BufferedOutputStream os = new BufferedOutputStream(
                        new FileOutputStream(out), 1 << 16)) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = tar.read(buf)) > 0) os.write(buf, 0, n);
                }
                int mode = entry.getMode();
                if ((mode & 0111) != 0) {
                    out.setExecutable(true, false);
                    out.setReadable(true, false);
                    if ((mode & 0444) != 0) out.setReadable(true, false);
                } else if ((mode & 0444) != 0) {
                    out.setReadable(true, false);
                }
            }
        }
    }

    private static void copyTree(File src, File dest) throws IOException {
        if (src.isDirectory()) {
            if (!dest.isDirectory() && !dest.mkdirs() && !dest.isDirectory()) {
                throw new IOException("cannot create " + dest);
            }
            File[] children = src.listFiles();
            if (children == null) return;
            for (File child : children) copyTree(child, new File(dest, child.getName()));
        } else {
            File parent = dest.getParentFile();
            if (parent != null) parent.mkdirs();
            try (InputStream in = new FileInputStream(src);
                 OutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        }
    }

    private static boolean deleteTree(File file) {
        if (file == null) return true;
        java.nio.file.Path path = file.toPath();
        try {
            if (java.nio.file.Files.isSymbolicLink(path) ||
                    !java.nio.file.Files.isDirectory(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                java.nio.file.Files.deleteIfExists(path);
                return !java.nio.file.Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS);
            }
            try (java.nio.file.DirectoryStream<java.nio.file.Path> kids =
                         java.nio.file.Files.newDirectoryStream(path)) {
                for (java.nio.file.Path kid : kids) deleteTree(kid.toFile());
            }
            java.nio.file.Files.deleteIfExists(path);
            return !java.nio.file.Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS);
        } catch (IOException e) {
            Log.w(TAG, "cannot delete " + path + ": " + e.getMessage());
            return false;
        }
    }
}
