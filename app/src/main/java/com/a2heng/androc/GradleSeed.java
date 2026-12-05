package com.a2heng.androc;

import android.content.Context;
import android.util.Log;

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * APK 版首次启动时铺好 Gradle 依赖缓存（~/.gradle/caches/modules-2）。
 *
 * 这样端侧第一次构建 Android 项目也能直接 `--offline`，不需要联网下载
 * AGP / Gradle 插件依赖。缓存由 PC 上同版本 Gradle 构建生成。
 */
final class GradleSeed {
    private static final String TAG = "AndrocGradleSeed";
    private static final String ASSET = "android/gradle-deps.tar.zst";
    private static final String MARKER = ".androc-seed-v1";
    private static final Object LOCK = new Object();

    private GradleSeed() {
    }

    private static File gradleHome(Context ctx) {
        return new File(LocalRuntime.homeDir(ctx), ".gradle");
    }

    static boolean ready(Context ctx) {
        if (!hasBundled(ctx)) return true;
        return new File(gradleHome(ctx), MARKER).isFile();
    }

    private static boolean hasBundled(Context ctx) {
        try {
            ctx.getAssets().open(ASSET).close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void ensure(Context ctx) throws IOException {
        File userHome = LocalRuntime.homeDir(ctx);
        File gradleHome = gradleHome(ctx);
        File marker = new File(gradleHome, MARKER);
        if (marker.isFile()) return;
        if (!hasBundled(ctx)) {
            Log.i(TAG, "no bundled gradle seed, skip");
            return;
        }
        synchronized (LOCK) {
            if (marker.isFile()) return;
            if (!gradleHome.isDirectory() && !gradleHome.mkdirs() && !gradleHome.isDirectory()) {
                throw new IOException("cannot create " + gradleHome);
            }
            // 旧版误把归档解到 ~/.gradle 里面，先清掉嵌套目录。
            RuntimeAssets.deleteTree(new File(gradleHome, ".gradle"));
            Log.i(TAG, "extracting " + ASSET + " -> " + userHome);
            try (InputStream raw = new BufferedInputStream(ctx.getAssets().open(ASSET), 1 << 16);
                 InputStream dec = new ZstdCompressorInputStream(raw);
                 TarArchiveInputStream tar = new TarArchiveInputStream(dec)) {
                // 归档路径是 .gradle/...，所以要解到用户 home，而不是 ~/.gradle。
                RuntimeAssets.extract(tar, userHome);
            }
            //noinspection ResultOfMethodCallIgnored
            marker.createNewFile();
            Log.i(TAG, "gradle seed ready");
        }
    }
}
