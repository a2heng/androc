package com.a2heng.androc

import java.io.File
import java.io.FileWriter
import java.io.IOException

/**
 * 生成少量诊断命令（oc-doctor / oc-repair / oc-engine）。
 *
 * 现在只有一个运行时：android 插件下发的 musl rootfs。没有 Termux 前缀、
 * 没有 dpkg、没有可切换的引擎。
 */
object CommandResolver {
    const val SHELL_NAME = "oc-shell"
    const val PROOT_NAME = "oc-proot"
    const val NATIVE_ENV_NAME = "oc-native-env.sh"
    const val ENGINE_NAME = "oc-engine"
    const val DOCTOR_NAME = "oc-doctor"
    const val REPAIR_NAME = "oc-repair"

    @JvmStatic
    @Throws(IOException::class)
    fun install(home: File, binDir: File) {
        if (!binDir.isDirectory && !binDir.mkdirs() && !binDir.isDirectory) {
            throw IOException("no se pudo crear $binDir")
        }
        for (old in arrayOf(SHELL_NAME, PROOT_NAME, NATIVE_ENV_NAME)) {
            File(binDir, old).delete()
        }
        write(File(binDir, DOCTOR_NAME), doctorScript())
        write(File(binDir, REPAIR_NAME), repairScript())
        write(File(binDir, ENGINE_NAME), engineScript())
    }

    @Throws(IOException::class)
    private fun write(file: File, body: String) {
        FileWriter(file, false).use { w -> w.write(body) }
        file.setExecutable(true, true)
        file.setReadable(true, false)
    }

    /** oc-doctor：检查 musl rootfs 里的 Android 构建环境。 */
    private fun doctorScript(): String = """
        #!/system/bin/sh
        # Generado por CommandResolver. Uso: oc-doctor
        echo "== oc-doctor =="
        echo "engine=syscall-shim (musl rootfs)"
        echo "HOME=${'$'}HOME"
        echo "PWD=${'$'}PWD"
        echo "JAVA_HOME=${'$'}{JAVA_HOME:-<no definido>}"
        echo "ANDROID_HOME=${'$'}{ANDROID_HOME:-<no definido>}"
        echo "-- binarios --"
        check() { if command -v "${'$'}1" >/dev/null 2>&1; then echo "OK      ${'$'}1 -> ${'$'}(command -v "${'$'}1")"; else echo "MISSING ${'$'}1"; fi; }
        check bash
        check java
        check aapt2
        check zipalign
        check apksigner
        check gradle
        echo "-- versiones --"
        bash --version 2>&1 | head -1
        java -version 2>&1 | head -1
        aapt2 version 2>&1 | head -1
        echo
    """.trimIndent() + "\n"

    /** oc-repair：提示重装 android 插件（rootfs 由市场包下发）。 */
    private fun repairScript(): String = """
        #!/system/bin/sh
        # Generado por CommandResolver. Uso: oc-repair
        echo "oc-repair: rootfs 由 Android 插件下发。"
        echo "请在 设置 → 组件与插件 里重新安装 Android 插件。"
    """.trimIndent() + "\n"

    /** oc-engine：没有引擎可切换。 */
    private fun engineScript(): String = """
        #!/system/bin/sh
        # Generado por CommandResolver. Todo corre en syscall-shim + musl rootfs.
        case "${'$'}{1:-status}" in
          status|get|"") echo syscall-shim ;;
          auto|syscall-shim) echo "engine=syscall-shim (fijo; musl rootfs)" ;;
          help|-h|--help)
            echo "oc-engine: Androc corre todo dentro de syscall-shim; no hay modos."
            echo "  oc-engine status -> syscall-shim"
            echo "  oc-doctor       -> diagnostico del entorno" ;;
          *)
            echo "uso: oc-engine [status|help]" >&2
            exit 2 ;;
        esac
    """.trimIndent() + "\n"
}
