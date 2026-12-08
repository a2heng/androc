package com.a2heng.androc

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.function.BiFunction
import java.util.function.Consumer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 悬浮菜单里的私有 HOME 文件浏览器。
 *
 * 查看项目里真实的文件夹和文件，并把它们从手机里取出来，两种方式：
 *  - 分享：系统分享面板（ACTION_SEND）+ FileProvider。
 *  - 保存到手机：ACTION_CREATE_DOCUMENT（下载/文档）。
 * 文件夹在分享或保存前会先打成 ZIP。
 */
class FilesSheet(
    private val activity: Activity,
    private val t: BiFunction<String, String, String>,
    private val snack: Consumer<String>,
    private val exportLauncher: Consumer<Intent>,
) {
    private val ui = Handler(Looper.getMainLooper())
    private val home: File = LocalRuntime.homeDir(activity)

    private var dialog: BottomSheetDialog? = null
    private var current: File? = null

    /** 正在导出：来源和需要删除的临时 ZIP。 */
    private var pendingSource: File? = null
    private var pendingTemp: File? = null
    private var pendingName: String? = null

    fun show() {
        val start = File(home, "workspace")
        show(if (start.isDirectory) start else home)
    }

    fun show(dir: File?) {
        var target = dir
        if (target == null || !target.isDirectory) target = home
        current = target
        try {
            dialog?.dismiss()
        } catch (_: Exception) {
        }
        val d = BottomSheetDialog(activity)
        d.setContentView(build())
        d.setCanceledOnTouchOutside(true)
        d.show()
        // 列表在底部弹窗内部滚动：往下拖弹窗不应该关闭或移动它（以前会和滚动抢手势）。
        try {
            val behavior: BottomSheetBehavior<*> = d.behavior
            behavior.isDraggable = false
            behavior.skipCollapsed = true
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
        } catch (_: Exception) {
        }
        dialog = d
    }

    private fun build(): View {
        val cur = current ?: home
        val root = LinearLayout(activity)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(0, dp(4), 0, dp(8))

        val title = TextView(activity)
        title.text = t.apply("Archivos", "Files")
        title.textSize = 18f
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        title.setPadding(dp(20), dp(8), dp(20), 0)
        root.addView(title)

        val path = TextView(activity)
        path.text = pretty(cur)
        path.textSize = 12f
        path.maxLines = 1
        path.ellipsize = TextUtils.TruncateAt.MIDDLE
        path.setPadding(dp(20), dp(2), dp(20), dp(8))
        path.setTextColor(secondaryColor())
        root.addView(path)

        val bar = LinearLayout(activity)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(12), 0, dp(12), dp(4))
        if (!sameFile(cur, home)) {
            bar.addView(
                action(t.apply("↑ Subir", "↑ Up")) {
                    cur.parentFile?.let { show(it) }
                },
            )
        }
        bar.addView(action(t.apply("Nueva carpeta", "New folder")) { newFolder() })
        bar.addView(action(t.apply("Compartir carpeta", "Share folder")) { confirmShare(cur) })
        root.addView(bar)

        val sep = View(activity)
        sep.setBackgroundColor(dividerColor())
        root.addView(sep, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(1))))

        val scroll = ScrollView(activity)
        val sp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        scroll.layoutParams = sp
        val list = LinearLayout(activity)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(0, dp(4), 0, dp(4))
        scroll.addView(
            list,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        root.addView(scroll)

        val count = fillList(list)
        val maxHeight = (activity.resources.displayMetrics.heightPixels * 0.58f).toInt()
        val wanted = dp(70) * maxOf(1, count) + dp(10)
        sp.height = minOf(maxHeight, wanted)
        scroll.layoutParams = sp
        return root
    }

    private fun fillList(list: LinearLayout): Int {
        list.removeAllViews()
        val cur = current ?: home
        val all = cur.listFiles() ?: emptyArray()
        val entries = all.toMutableList()
        entries.sortWith { a, b ->
            val ha = a.name.startsWith(".")
            val hb = b.name.startsWith(".")
            when {
                ha != hb -> if (ha) 1 else -1
                a.isDirectory != b.isDirectory -> if (a.isDirectory) -1 else 1
                else -> a.name.compareTo(b.name, ignoreCase = true)
            }
        }
        if (entries.isEmpty()) {
            val empty = TextView(activity)
            empty.text = t.apply("Carpeta vacía", "Empty folder")
            empty.textSize = 14f
            empty.setPadding(dp(20), dp(20), dp(20), dp(20))
            empty.setTextColor(secondaryColor())
            list.addView(empty)
            return 1
        }
        for (f in entries) list.addView(row(f))
        return entries.size
    }

    private fun row(f: File): View {
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(20), dp(10), dp(12), dp(10))
        val bg = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, bg, true)
        row.setBackgroundResource(bg.resourceId)
        row.isClickable = true

        val icon = ImageView(activity)
        icon.setImageResource(if (f.isDirectory) R.drawable.ic_folder else R.drawable.ic_file)
        icon.setColorFilter(secondaryColor())
        row.addView(icon, LinearLayout.LayoutParams(dp(24), dp(24)))

        val col = LinearLayout(activity)
        col.orientation = LinearLayout.VERTICAL
        val cp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        cp.leftMargin = dp(14)
        col.layoutParams = cp
        val name = TextView(activity)
        name.text = f.name
        name.textSize = 15f
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.MIDDLE
        col.addView(name)
        val sub = TextView(activity)
        sub.textSize = 11f
        sub.setTextColor(secondaryColor())
        sub.text = if (f.isDirectory) t.apply("Carpeta", "Folder") else human(f.length())
        col.addView(sub)
        row.addView(col)

        // 没有分享按钮：长按分享。
        row.setOnClickListener {
            if (f.isDirectory) show(f) else actions(f)
        }
        row.setOnLongClickListener {
            actions(f)
            true
        }
        return row
    }

    /** 在当前目录里新建文件夹。 */
    private fun newFolder() {
        val cur = current ?: home
        val input = EditText(activity)
        input.hint = t.apply("Nombre de la carpeta", "Folder name")
        input.isSingleLine = true
        val p = dp(20)
        input.setPadding(p, dp(8), p, dp(8))
        MaterialAlertDialogBuilder(activity)
            .setTitle(t.apply("Nueva carpeta", "New folder"))
            .setView(input)
            .setPositiveButton(t.apply("Crear", "Create")) { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isEmpty() || name.contains("/") || name == "." || name == "..") {
                    snack.accept(t.apply("Nombre no válido", "Invalid name"))
                    return@setPositiveButton
                }
                val dir = File(cur, name)
                if (dir.exists()) {
                    snack.accept(t.apply("Ya existe", "Already exists"))
                    return@setPositiveButton
                }
                if (dir.mkdirs()) {
                    snack.accept(t.apply("Carpeta creada", "Folder created"))
                    show(cur)
                } else {
                    snack.accept(t.apply("No se pudo crear", "Could not create"))
                }
            }
            .setNegativeButton(t.apply("Cancelar", "Cancel"), null)
            .show()
    }

    private fun actions(f: File) {
        val labels = ArrayList<String>()
        val runs = ArrayList<() -> Unit>()
        if (f.isDirectory) {
            labels.add(t.apply("Abrir", "Open"))
            runs.add { show(f) }
            labels.add(t.apply("Compartir carpeta (ZIP)", "Share folder (ZIP)"))
            runs.add { confirmShare(f) }
            labels.add(t.apply("Guardar carpeta (ZIP)", "Save folder (ZIP)"))
            runs.add { zipAndSave(f) }
        } else {
            labels.add(t.apply("Compartir archivo", "Share file"))
            runs.add { shareFile(f) }
            labels.add(t.apply("Guardar en el teléfono", "Save to phone"))
            runs.add { exportFile(f) }
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(f.name)
            .setItems(labels.toTypedArray()) { _, which -> runs[which]() }
            .setNegativeButton(t.apply("Cancelar", "Cancel"), null)
            .show()
    }

    private fun confirmShare(dir: File) {
        val size = treeSize(dir)
        MaterialAlertDialogBuilder(activity)
            .setTitle(t.apply("Compartir carpeta", "Share folder"))
            .setMessage(
                t.apply(
                    "Se comprimirá en un ZIP y se abrirá la hoja de compartir:",
                    "It will be zipped and the share sheet will open:",
                ) + "\n" + dir.name + " (" + human(size) + ")",
            )
            .setPositiveButton(t.apply("Compartir", "Share")) { _, _ -> zipThen(dir) { shareFile(it) } }
            .setNegativeButton(t.apply("Cancelar", "Cancel"), null)
            .show()
    }

    private fun zipAndSave(dir: File) {
        val size = treeSize(dir)
        MaterialAlertDialogBuilder(activity)
            .setTitle(t.apply("Guardar carpeta", "Save folder"))
            .setMessage(
                t.apply(
                    "Se comprimirá en un ZIP para guardarlo en Descargas o Documentos:",
                    "It will be zipped so you can save it to Downloads or Documents:",
                ) + "\n" + dir.name + " (" + human(size) + ")",
            )
            .setPositiveButton(t.apply("Guardar", "Save")) { _, _ ->
                zipThen(dir) { zip ->
                    pendingTemp = zip
                    export(zip, zip.name, "application/zip")
                }
            }
            .setNegativeButton(t.apply("Cancelar", "Cancel"), null)
            .show()
    }

    private fun zipThen(dir: File, done: (File) -> Unit) {
        val progress = arrayOfNulls<AlertDialog>(1)
        progress[0] = MaterialAlertDialogBuilder(activity)
            .setTitle(t.apply("Comprimiendo…", "Zipping…"))
            .setMessage(dir.name)
            .setCancelable(false)
            .show()
        Thread({
            var zip: File? = null
            var error: String? = null
            try {
                zip = zip(dir)
            } catch (e: Exception) {
                error = e.message.toString()
            }
            val out = zip
            val err = error
            ui.post {
                try {
                    progress[0]?.dismiss()
                } catch (_: Exception) {
                }
                if (err != null) {
                    snack.accept(
                        t.apply("No se pudo comprimir", "Could not zip") + " (" + err + ")",
                    )
                } else if (out != null) {
                    done(out)
                }
            }
        }, "androc-zip").start()
    }

    private fun shareFile(f: File) {
        try {
            val uri = FileProvider.getUriForFile(
                activity, activity.packageName + ".fileprovider", f,
            )
            val send = Intent(Intent.ACTION_SEND)
            send.type = mimeOf(f)
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.putExtra(Intent.EXTRA_SUBJECT, f.name)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(Intent.createChooser(send, t.apply("Compartir", "Share")))
        } catch (_: ActivityNotFoundException) {
            snack.accept(t.apply("No hay ninguna app para compartir", "No app available to share"))
        } catch (e: Exception) {
            snack.accept(t.apply("No se pudo compartir", "Could not share") + " (" + e.message + ")")
        }
    }

    private fun exportFile(f: File) {
        export(f, f.name, mimeOf(f))
    }

    private fun export(source: File, name: String, mime: String) {
        pendingSource = source
        pendingName = name
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = mime
        i.putExtra(Intent.EXTRA_TITLE, name)
        try {
            exportLauncher.accept(i)
        } catch (_: Exception) {
            cleanupPending()
            snack.accept(t.apply("No se pudo abrir el selector de archivos", "Could not open the file picker"))
        }
    }

    /** Activity 把 ACTION_CREATE_DOCUMENT 的结果转发到这里。 */
    fun onExportResult(resultCode: Int, data: Intent?): Boolean {
        val source = pendingSource
        val name = pendingName
        val temp = pendingTemp
        pendingSource = null
        pendingName = null
        pendingTemp = null
        val target: Uri? = data?.data
        if (resultCode != Activity.RESULT_OK || target == null) {
            temp?.delete()
            return true
        }
        if (source == null || !source.exists()) {
            temp?.delete()
            snack.accept(t.apply("El archivo ya no existe", "The file no longer exists"))
            return true
        }
        Thread({
            var error: String? = null
            try {
                FileInputStream(source).use { input: InputStream ->
                    val out: OutputStream? = activity.contentResolver.openOutputStream(target)
                    if (out == null) throw IOException("sin destino")
                    out.use { o ->
                        val buf = ByteArray(64 * 1024)
                        var n = input.read(buf)
                        while (n > 0) {
                            o.write(buf, 0, n)
                            n = input.read(buf)
                        }
                        o.flush()
                    }
                }
            } catch (e: Exception) {
                error = e.message.toString()
            } finally {
                temp?.delete()
            }
            val err = error
            ui.post {
                if (err != null) {
                    snack.accept(t.apply("No se pudo guardar", "Could not save") + " (" + err + ")")
                } else {
                    snack.accept(t.apply("Guardado: ", "Saved: ") + name)
                }
            }
        }, "androc-export").start()
        return true
    }

    private fun cleanupPending() {
        pendingTemp?.delete()
        pendingTemp = null
        pendingSource = null
        pendingName = null
    }

    @Throws(IOException::class)
    private fun zip(dir: File): File {
        val outDir = File(activity.cacheDir, "share")
        if (!outDir.exists() && !outDir.mkdirs()) throw IOException("sin cache")
        val zip = File(outDir, safeName(dir.name) + ".zip")
        if (zip.exists() && !zip.delete()) throw IOException("zip ocupado")
        ZipOutputStream(FileOutputStream(zip)).use { zos -> addTree(dir, dir, zos) }
        return zip
    }

    @Throws(IOException::class)
    private fun addTree(root: File, f: File, zos: ZipOutputStream) {
        val rootCanon: String
        val fileCanon: String
        try {
            rootCanon = root.canonicalPath
            fileCanon = f.canonicalPath
        } catch (_: IOException) {
            return
        }
        // 不跟随指到文件夹外面的链接（sdcard 挂载等）。
        if (fileCanon != rootCanon && !fileCanon.startsWith(rootCanon + File.separator)) {
            return
        }
        val base = root.parentFile?.absolutePath ?: root.name
        val path = f.absolutePath
        var entry = if (path.startsWith(base + File.separator)) path.substring(base.length + 1) else f.name
        entry = entry.replace(File.separatorChar, '/')
        if (f.isDirectory) {
            zos.putNextEntry(ZipEntry("$entry/"))
            zos.closeEntry()
            val kids = f.listFiles()
            if (kids != null) {
                kids.sortWith { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
                for (k in kids) addTree(root, k, zos)
            }
        } else {
            try {
                zos.putNextEntry(ZipEntry(entry))
                FileInputStream(f).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var n = input.read(buf)
                    while (n > 0) {
                        zos.write(buf, 0, n)
                        n = input.read(buf)
                    }
                }
                zos.closeEntry()
            } catch (_: IOException) {
                // 一个没有权限的文件不能让整个 ZIP 失败。
                try {
                    zos.closeEntry()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun mimeOf(f: File): String {
        val name = f.name
        val dot = name.lastIndexOf('.')
        if (dot >= 0) {
            val ext = name.substring(dot + 1).lowercase(Locale.US)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (mime != null) return mime
        }
        return "application/octet-stream"
    }

    private fun human(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    private fun pretty(f: File): String {
        val base = home.absolutePath
        val path = f.absolutePath
        if (path == base) return "~"
        if (path.startsWith("$base/")) return "~/" + path.substring(base.length + 1)
        return path
    }

    private fun action(label: String, run: Runnable): TextView {
        val b = TextView(activity)
        b.text = label
        b.textSize = 13f
        b.setPadding(dp(12), dp(8), dp(12), dp(8))
        val bg = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, bg, true)
        b.setBackgroundResource(bg.resourceId)
        b.isClickable = true
        b.setOnClickListener { run.run() }
        return b
    }

    private fun secondaryColor(): Int {
        val tv = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.textColorSecondary, tv, true)
        if (tv.resourceId != 0) return activity.getColor(tv.resourceId)
        return tv.data
    }

    private fun dividerColor(): Int {
        val tv = TypedValue()
        activity.theme.resolveAttribute(com.google.android.material.R.attr.colorOutlineVariant, tv, true)
        if (tv.resourceId != 0) return activity.getColor(tv.resourceId)
        return 0x22808080
    }

    private fun dp(v: Int): Int =
        Math.round(v * activity.resources.displayMetrics.density)

    private fun treeSize(f: File): Long {
        if (f.isFile) return f.length()
        var total = 0L
        val kids = f.listFiles()
        if (kids != null) for (k in kids) total += treeSize(k)
        return total
    }

    private fun sameFile(a: File?, b: File?): Boolean =
        a != null && b != null && a.absolutePath == b.absolutePath

    companion object {
        private fun safeName(name: String?): String {
            val n = (name ?: "carpeta").replace(Regex("[^A-Za-z0-9._-]"), "_")
            return n.ifEmpty { "carpeta" }
        }
    }
}
