package com.a2heng.androc

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Linux syscall shim: in-process userland runner (seccomp-BPF + SIGSYS).
 *
 * It runs the guest ELF on the Android kernel without ptrace, namespaces or a
 * VM. Only path-related syscalls are trapped and translated into the rootfs;
 * the rest execute natively. The loader is a freestanding static AArch64
 * ET_EXEC packed as jniLibs/arm64-v8a/libsyscall_shim.so.
 */
internal object SyscallShimRuntime {
    private const val LOADER = "libsyscall_shim.so"
    private const val TAG = "SyscallShimRuntime"

    @JvmStatic
    fun loader(ctx: Context): File? {
        val f = File(ctx.applicationInfo.nativeLibraryDir, LOADER)
        return if (f.isFile) f else null
    }

    @JvmStatic
    fun available(ctx: Context): Boolean {
        val nd = File(ctx.applicationInfo.nativeLibraryDir)
        return File(nd, LOADER).isFile && File(nd, "libopencode2_bin.so").isFile
    }

    /** Guest path of the distribution's dynamic loader. */
    @JvmStatic
    fun interp(rootfs: File): String? {
        val candidates = listOf(
            "lib/ld-musl-aarch64.so.1",
            "lib64/ld-linux-aarch64.so.1",
            "lib/ld-linux-aarch64.so.1",
            "usr/lib/ld-linux-aarch64.so.1",
        )
        for (rel in candidates) {
            if (File(rootfs, rel).exists()) return "/$rel"
        }
        return null
    }

    /**
     * Builds the loader argv:
     *   libsyscall_shim.so -m guest:host ... <rootfs> <interp> <guest> [args...]
     */
    @JvmStatic
    fun command(
        ctx: Context,
        rootfs: File,
        home: File,
        nd: File,
        bin: File,
        env: Map<String, String>,
        guestArgs: List<String>,
    ): MutableList<String>? {
        val loader = loader(ctx) ?: return null
        val interp = interp(rootfs) ?: return null
        if (guestArgs.isEmpty()) return null
        // DSH maps /dev/shm into the rootfs and needs /tmp inside the rootfs.
        File(rootfs, "dev/shm").mkdirs()
        File(rootfs, "tmp").mkdirs()

        val binds = LinkedHashSet<String>()
        fun bind(guest: String, host: String) {
            val hosts = LinkedHashSet<String>()
            try { hosts.add(File(host).canonicalPath) } catch (_: Exception) {}
            hosts.add(File(host).absolutePath)
            for (h in hosts.toList()) {
                if (h.startsWith("/data/data/")) hosts.add("/data/user/0/" + h.removePrefix("/data/data/"))
                else if (h.startsWith("/data/user/0/")) hosts.add("/data/data/" + h.removePrefix("/data/user/0/"))
            }
            for (h in hosts) binds.add("$guest:$h")
        }

        val homePath = home.absolutePath
        bind(homePath, homePath)
        bind("/opt/androc/lib", nd.absolutePath)
        val binDir = bin.parentFile
        if (binDir != null && binDir != nd) {
            bind("/opt/androc/bin", binDir.absolutePath)
        }
        // DSH passes /proc, /sys and /dev through to the host itself.
        // /system is not implicit: Android tools occasionally look at it.
        if (File("/system").isDirectory) bind("/system", "/system")
        val etc = File(home, ".oc-etc")
        val hosts = File(etc, "hosts")
        if (hosts.isFile) bind("/etc/hosts", hosts.absolutePath)
        val resolv = File(etc, "resolv.conf")
        if (resolv.isFile) bind("/etc/resolv.conf", resolv.absolutePath)

        // DSH-style host roots: bind the real host directories at the same paths
        // (most-specific first, /data last). This makes every ancestor used by
        // realpath()/lstat() exist on the host side and keeps host absolute paths
        // working inside the container, instead of relying on per-path aliases.
        for (root in listOf(
            "/data/data", "/data/user", "/data",
            "/storage/emulated/0", "/storage", "/sdcard",
        )) {
            if (File(root).isDirectory) bind(root, root)
        }

        // Bind mount points must exist inside the rootfs as directories:
        // musl realpath() traverses parent components before resolving the
        // final path, otherwise the server's Location check fails with
        // DirectoryNotFoundError for the home directory.
        for (spec in binds) {
            val sep = spec.lastIndexOf(':')
            if (sep <= 0) continue
            val guest = spec.substring(0, sep)
            val host = File(spec.substring(sep + 1))
            val dir = if (host.isDirectory) File(guest) else File(guest).parentFile
            val rel = dir?.path?.trimStart('/') ?: continue
            if (rel.isNotEmpty()) {
                val stub = File(rootfs, rel)
                if (!stub.mkdirs() && !stub.isDirectory) {
                    Log.w(TAG, "cannot create bind mount point: $stub")
                }
            }
        }

        val cmd = ArrayList<String>()
        cmd.add(loader.absolutePath)
        for (spec in binds) {
            cmd.add("-m")
            cmd.add(spec)
        }
        cmd.add(rootfs.absolutePath)
        cmd.add(interp)
        cmd.addAll(guestArgs)
        return cmd
    }
}
