package com.a2heng.androc.ui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Compress
import top.yukonga.miuix.kmp.icon.symbol.Data
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.GeneratePdf
import top.yukonga.miuix.kmp.icon.symbol.HtmlViewer
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Install
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.OpenWithOtherApp
import top.yukonga.miuix.kmp.icon.symbol.Ppt
import top.yukonga.miuix.kmp.icon.symbol.Translate
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class FileKind {
    Image, Audio, Video, Markdown, Pdf, Word, Sheet, Slides,
    Archive, Code, Html, Font, Apk, Text, File,
}

private data class FileVisual(val icon: VariableSymbol, val color: Color)

// Miuix 可变符号图标（Apache-2.0）里实际看过的对应图标；颜色用于一眼区分类型。
private val VisualImage = FileVisual(MiuixIcons.Symbol.Image, Color(0xFF34A853))
private val VisualAudio = FileVisual(MiuixIcons.Symbol.Music1, Color(0xFFF59E0B))
private val VisualVideo = FileVisual(MiuixIcons.Symbol.Video, Color(0xFF8B5CF6))
private val VisualMarkdown = FileVisual(MiuixIcons.Symbol.Book, Color(0xFF3B82F6))
private val VisualPdf = FileVisual(MiuixIcons.Symbol.GeneratePdf, Color(0xFFEF4444))
private val VisualWord = FileVisual(MiuixIcons.Symbol.Document, Color(0xFF2563EB))
private val VisualSheet = FileVisual(MiuixIcons.Symbol.Data, Color(0xFF16A34A))
private val VisualSlides = FileVisual(MiuixIcons.Symbol.Ppt, Color(0xFFEA580C))
private val VisualArchive = FileVisual(MiuixIcons.Symbol.Compress, Color(0xFFD97706))
private val VisualCode = FileVisual(MiuixIcons.Symbol.Install, Color(0xFF0891B2))
private val VisualHtml = FileVisual(MiuixIcons.Symbol.HtmlViewer, Color(0xFFE44D26))
private val VisualFont = FileVisual(MiuixIcons.Symbol.Translate, Color(0xFF9333EA))
private val VisualApk = FileVisual(MiuixIcons.Symbol.OpenWithOtherApp, Color(0xFF16A34A))
private val VisualText = FileVisual(MiuixIcons.Symbol.Notes, Color(0xFF64748B))
private val VisualFile = FileVisual(MiuixIcons.Symbol.File, Color(0xFF64748B))

private val ImageExts = setOf(
    "png", "jpg", "jpeg", "jfif", "gif", "webp", "bmp", "svg", "ico", "heic", "heif",
    "avif", "tif", "tiff", "psd", "raw", "dng", "cr2", "nef", "arw",
)
private val AudioExts = setOf(
    "mp3", "wav", "flac", "m4a", "aac", "ogg", "oga", "opus", "wma", "ape",
    "aiff", "aif", "alac", "mid", "midi", "amr", "mka",
)
private val VideoExts = setOf(
    "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "3g2", "ts", "m2ts",
    "mpg", "mpeg", "flv", "wmv", "ogv", "rmvb",
)
private val MarkdownExts = setOf("md", "markdown", "mdx", "mdown", "mkd")
private val PdfExts = setOf("pdf", "xps", "epub")
private val WordExts = setOf("doc", "docx", "odt", "rtf", "pages", "wps")
private val SheetExts = setOf("xls", "xlsx", "ods", "csv", "tsv", "numbers", "et")
private val SlidesExts = setOf("ppt", "pptx", "odp", "key", "dps")
private val ArchiveExts = setOf(
    "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "zst",
    "lz4", "cab", "iso", "jar", "war", "apkg",
)
private val HtmlExts = setOf("html", "htm", "xhtml", "xht")
private val CodeExts = setOf(
    "js", "mjs", "cjs", "jsx", "ts", "tsx", "json", "json5", "xml", "yaml", "yml",
    "toml", "ini", "cfg", "conf", "properties", "env", "py", "pyi", "rs", "kt", "kts",
    "java", "c", "h", "cc", "cpp", "cxx", "hpp", "hh", "cs", "go", "sh", "bash",
    "zsh", "fish", "ps1", "bat", "cmd", "sql", "css", "scss", "sass", "less",
    "vue", "svelte", "dart", "swift", "rb", "php", "lua", "r", "m", "mm",
    "gradle", "groovy", "pl", "asm", "s", "proto", "graphql", "gql", "cmake",
)
private val FontExts = setOf("ttf", "otf", "ttc", "woff", "woff2", "eot")
private val ApkExts = setOf("apk", "apks", "xapk", "aab")
private val TextExts = setOf("txt", "log", "nfo", "csv", "tsv", "readme", "license")

private fun fileKindOf(path: String): FileKind {
    val name = path.trimEnd('/').substringAfterLast('/').lowercase()
    if (name.isBlank()) return FileKind.File
    val ext = if (name.contains('.')) name.substringAfterLast('.', "") else ""
    return when {
        ext in ImageExts -> FileKind.Image
        ext in AudioExts -> FileKind.Audio
        ext in VideoExts -> FileKind.Video
        ext in MarkdownExts -> FileKind.Markdown
        ext in PdfExts -> FileKind.Pdf
        ext in WordExts -> FileKind.Word
        ext in SheetExts -> FileKind.Sheet
        ext in SlidesExts -> FileKind.Slides
        ext in ArchiveExts -> FileKind.Archive
        ext in HtmlExts -> FileKind.Html
        ext in CodeExts -> FileKind.Code
        ext in FontExts -> FileKind.Font
        ext in ApkExts -> FileKind.Apk
        ext in TextExts -> FileKind.Text
        name.startsWith("readme") || name.startsWith("license") ||
            name.startsWith("changelog") || name.startsWith("agents") -> FileKind.Text
        else -> FileKind.File
    }
}

private fun fileVisual(path: String): FileVisual {
    val kind = fileKindOf(path)
    return when (kind) {
        FileKind.Image -> VisualImage
        FileKind.Audio -> VisualAudio
        FileKind.Video -> VisualVideo
        FileKind.Markdown -> VisualMarkdown
        FileKind.Pdf -> VisualPdf
        FileKind.Word -> VisualWord
        FileKind.Sheet -> VisualSheet
        FileKind.Slides -> VisualSlides
        FileKind.Archive -> VisualArchive
        FileKind.Code -> VisualCode
        FileKind.Html -> VisualHtml
        FileKind.Font -> VisualFont
        FileKind.Apk -> VisualApk
        FileKind.Text -> VisualText
        FileKind.File -> VisualFile
    }
}

/**
 * 文件列表图标：按扩展名选 Miuix 开源图标（图像/音频/视频/Markdown/PDF/Office/压缩包/代码/字体/APK…），
 * 放在同色浅底圆角块里；文件夹继续用主题色文件夹图标。
 */
@Composable
fun FileTypeIcon(
    path: String,
    isDir: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
) {
    val visual = if (isDir) FileVisual(MiuixIcons.Symbol.Folder, MiuixTheme.colorScheme.primary)
    else fileVisual(path)
    val dark = MiuixTheme.colorScheme.background.luminanceIsDark()
    // 深色背景下把类型色提亮一档，避免和黑底贴在一起看不清；浅色保持原来的饱和色。
    val tint = if (dark) lerp(visual.color, Color.White, 0.34f) else visual.color
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier
            .size(size)
            .background(tint.copy(alpha = if (dark) 0.20f else 0.14f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(
            visual.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.60f),
        )
    }
}
