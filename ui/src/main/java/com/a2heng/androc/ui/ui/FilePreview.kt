package com.a2heng.androc.ui.ui

import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.a2heng.androc.ui.data.AppModel
import com.a2heng.androc.ui.data.SpecialPreview
import com.a2heng.androc.ui.data.ZipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ---------------------------------------------------------------------------
// 文件预览的唯一实现：聊天里的文件卡片、文件页、Markdown 里的文件引用都走这里。
// 一次改（图片缩放、Markdown、媒体播放、二进制提示）到处生效。
// 状态来自 AppModel.openFile()：先 openFile(path)，再渲染 FilePreviewContent()。
// ---------------------------------------------------------------------------

/** 文件内容预览骨架：加载中 / 媒体 / 图片 / 二进制 / Markdown / 纯文本。 */
@Composable
fun FilePreviewContent(
    model: AppModel,
    path: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val mediaUri = model.openFileMediaUri
    val mediaKind = model.openFileMediaKind
    val special = model.openFileSpecial
    when {
        model.openFileLoading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            top.yukonga.miuix.kmp.basic.CircularProgressIndicator(Modifier.size(20.dp), progress = null, strokeWidth = 2.dp)
        }

        special is SpecialPreview.Pdf -> PdfPreview(special.file, modifier)

        special is SpecialPreview.Archive -> ArchivePreview(special.entries, special.text, modifier)

        special is SpecialPreview.Apk -> ApkPreview(special.info, special.entries, modifier)

        special is SpecialPreview.Font -> FontPreview(special.file, modifier)

        special is SpecialPreview.Html -> HtmlPreview(special.content, special.svg, modifier)

        special is SpecialPreview.Hex -> HexPreview(special.dump, modifier)

        mediaUri != null && mediaKind != null -> Column(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MediaPreview(
                uri = mediaUri,
                kind = mediaKind,
                title = path.substringAfterLast('/'),
                modifier = Modifier.fillMaxWidth(),
            )
            FileMeta(model, mediaKind)
        }

        model.openFileImage != null -> ClickableBitmap(
            bitmap = model.openFileImage!!,
            title = path.substringAfterLast('/'),
            modifier = modifier.fillMaxSize(),
        )

        model.openFileBinary -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                model.openFileText,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }

        model.openFileMarkdown -> Box(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            val baseDir = path.substringBeforeLast('/', "")
            MarkdownText(
                model.openFileText,
                Modifier.fillMaxWidth(),
                compact = compact,
                onOpenPath = { ref -> model.openFile(resolveFileRef(ref, baseDir, model.homeDir)) },
            )
        }

        else -> Box(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FileMeta(model, "text")
                Text(
                    model.openFileText.take(120_000),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** 统一的一行元信息：MIME · 大小。 */
@Composable
private fun FileMeta(model: AppModel, fallbackKind: String) {
    val meta = listOfNotNull(
        model.openFileMime.ifBlank { fallbackKind },
        if (model.openFileBytesSize > 0L) "${model.openFileBytesSize / 1024} KB" else null,
    ).joinToString(" · ")
    if (meta.isBlank()) return
    Text(
        meta,
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}


private fun formatSize(bytes: Long): String = when {
    bytes < 0 -> ""
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0)
}

private data class PdfPageSize(val index: Int, val width: Int, val height: Int)

/**
 * 只先读每页尺寸，渲染按可见页惰性进行。
 * 旧实现一次把最多 30 页全解码成整宽位图（每页约 10 MB），打开大 PDF 会直接 OOM。
 */
@Composable
private fun PdfPreview(file: File, modifier: Modifier) {
    val pages by produceState<List<PdfPageSize>?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        (0 until minOf(renderer.pageCount, 30)).mapNotNull { index ->
                            runCatching {
                                renderer.openPage(index).use { page ->
                                    PdfPageSize(index, page.width.coerceAtLeast(1), page.height.coerceAtLeast(1))
                                }
                            }.getOrNull()
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
    val loaded = pages
    if (loaded == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            top.yukonga.miuix.kmp.basic.CircularProgressIndicator(progress = null, size = 16.dp)
        }
        return
    }
    if (loaded.isEmpty()) {
        Text("PDF 无法渲染", style = MiuixTheme.textStyles.footnote1, modifier = modifier)
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(loaded, key = { it.index }) { page ->
            PdfPage(file, page)
        }
    }
}

@Composable
private fun PdfPage(file: File, page: PdfPageSize) {
    val bitmap by produceState<Bitmap?>(initialValue = null, file, page.index) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        renderer.openPage(page.index).use { p ->
                            val scale = 1400f / p.width.coerceAtLeast(1)
                            val w = (p.width * scale).toInt().coerceAtLeast(1)
                            val h = (p.height * scale).toInt().coerceAtLeast(1)
                            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                it.eraseColor(android.graphics.Color.WHITE)
                                p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(page.width.toFloat() / page.height.toFloat()),
    ) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = "PDF 页",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ArchivePreview(entries: List<ZipItem>, text: String, modifier: Modifier) {
    if (text.isNotBlank()) {
        Column(
            modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("${entries.size} 个条目 · 已提取文本", style = MiuixTheme.textStyles.footnote2)
            Text(
                text,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        return
    }
    Column(modifier) {
        Text(
            "${entries.size} 个条目",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(entries) { item ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        item.name,
                        style = MiuixTheme.textStyles.footnote1,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (!item.isDir) {
                        Text(
                            formatSize(item.size),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkPreview(info: String, entries: List<ZipItem>, modifier: Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            info.ifBlank { "APK" },
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
        if (entries.isNotEmpty()) {
            Text("文件: ${entries.size} 个", style = MiuixTheme.textStyles.footnote2)
            entries.take(200).forEach {
                Text(
                    it.name,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FontPreview(file: File, modifier: Modifier) {
    val tf = remember(file) { runCatching { Typeface.createFromFile(file) }.getOrNull() }
    Column(
        modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (tf == null) {
            Text("字体无法加载", style = MiuixTheme.textStyles.footnote1)
            return@Column
        }
        (listOf(16, 24, 32, 48)).forEach { size ->
            Text(
                "Androc 字体预览 $size — 汉字 0123456789",
                fontFamily = FontFamily(tf),
                fontSize = size.sp,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        Text(
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ\nabcdefghijklmnopqrstuvwxyz\n你好，世界！",
            fontFamily = FontFamily(tf),
            fontSize = 20.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun HtmlPreview(content: String, svg: Boolean, modifier: Modifier) {
    val html = remember(content, svg) {
        if (!svg) {
            content
        } else {
            val b64 = Base64.encodeToString(content.toByteArray(), Base64.NO_WRAP)
            "<html><body style='margin:0;padding:8px;background:transparent'>" +
                "<img style='max-width:100%;height:auto' src='data:image/svg+xml;base64,$b64'>" +
                "</body></html>"
        }
    }
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        update = { wv ->
            wv.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        },
    )
}

@Composable
private fun HexPreview(dump: String, modifier: Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()),
    ) {
        Text(
            dump,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}
