package com.a2heng.androc.ui.ui

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.EyeProtection
import top.yukonga.miuix.kmp.icon.symbol.AiWriting
import top.yukonga.miuix.kmp.icon.symbol.HtmlViewer
import top.yukonga.miuix.kmp.icon.symbol.Install
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Repair1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 不同工具用不同图标，一眼能分清 shell / 读文件 / 编辑 / 搜索 / 网络。 */
fun toolIcon(name: String): top.yukonga.miuix.kmp.symbol.VariableSymbol = when (name.lowercase()) {
    // 统一用 Miuix 官方符号：语义最接近的替代
    "shell", "bash", "sh", "terminal" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Install
    // 读取 = 眼睛，正好表达「看内容」
    "read", "cat" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.EyeProtection
    // 新建文件：用文件符号，不用「正在写」的编辑符号
    "write", "create" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.HtmlViewer
    "edit", "patch", "multiedit" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.AiWriting
    "glob", "grep", "search", "find" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Search
    "webfetch", "fetch", "websearch" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Link
    // 子任务
    "task", "agent", "subagent" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Ai
    "question", "ask" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Info
    "todowrite", "todo", "todos" -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Ok
    else -> top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Repair1
}

/** 把 data:image/...;base64,... 解码成 Bitmap，限制最大边避免 OOM。 */
fun decodeDataUri(uri: String, maxSide: Int = 1600): Bitmap? {
    val comma = uri.indexOf(',')
    if (!uri.startsWith("data:") || comma < 0) return null
    return runCatching {
        decodeBitmapBytes(Base64.decode(uri.substring(comma + 1), Base64.DEFAULT), maxSide)
    }.getOrNull()
}

/**
 * 对话里的图片只显示缩略图，点一下全屏看原图（双指缩放、双击放大）。
 * 缩略图固定方形 + Crop，多条图片排成一行，不会把整段对话顶高。
 */
@Composable
fun DataUriImage(
    uri: String,
    thumbSize: Dp = 112.dp,
    title: String = "图片",
) {
    val state = rememberImageBitmapState(uri)
    val bitmap = state.bitmap
    if (state.failed) {
        Text(
            "[图片无法解码]",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        return
    }
    var open by remember(bitmap) { mutableStateOf(false) }
    Box(
        Modifier
            .size(thumbSize)
            .background(MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .then(if (bitmap != null) Modifier.clickableNoRipple { open = true } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                // 缩略图显示完整图片，不裁中间
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    if (open && bitmap != null) {
        ZoomableImageDialog(bitmap, title) { open = false }
    }
}

/** 一组图片缩略图：整张图 Fit 显示，点击进入可左右翻页的全屏查看。 */
@Composable
fun DataUriImageStrip(
    uris: List<String>,
    thumbSize: Dp = 112.dp,
    title: String = "图片",
    modifier: Modifier = Modifier,
) {
    if (uris.isEmpty()) return
    val thumbs = uris.map { rememberImageBitmapState(it) }
    var viewerIndex by remember(uris) { mutableStateOf<Int?>(null) }
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        uris.forEachIndexed { index, _ ->
            val state = thumbs[index]
            val bitmap = state.bitmap
            when {
                state.failed -> Text(
                    "[图片无法解码]",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                bitmap == null -> Box(
                    Modifier
                        .size(thumbSize)
                        .background(MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)),
                )
                else -> Box(
                    Modifier
                        .size(thumbSize)
                        .background(MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .clickableNoRipple { viewerIndex = index },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
    viewerIndex?.let { start ->
        ZoomableImagePagerDialog(uris, start, title) { viewerIndex = null }
    }
}

/** 统一 diff：+ 绿、- 红、@@ 蓝；跳过 Index/---/+++ 这些噪声头。 */
@Composable
fun DiffView(diff: String, maxLines: Int = Int.MAX_VALUE) {
    val dark = MiuixTheme.colorScheme.background.luminanceIsDark()
    val plus = if (dark) Color(0xFF4ADE80) else Color(0xFF17864A)
    val minus = if (dark) Color(0xFFF87171) else Color(0xFFC0323D)
    val hunk = if (dark) Color(0xFF7DD3FC) else Color(0xFF1D7FA6)
    val lines = remember(diff, maxLines) {
        val all = meaningfulDiffLines(diff)
        if (maxLines == Int.MAX_VALUE) {
            all
        } else {
            // 预览优先显示真正的改动行，避免 4 行全被 @@ 头和上下文占满。
            val changes = all.filter { it.startsWith("+") || it.startsWith("-") }
            (changes.ifEmpty { all }).take(maxLines)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .background(MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
            .padding(vertical = 4.dp),
    ) {
        lines.forEach { line ->
            val color = when {
                line.startsWith("@@") -> hunk
                line.startsWith("+") -> plus
                line.startsWith("-") -> minus
                else -> MiuixTheme.colorScheme.onSurface
            }
            val bg = when {
                line.startsWith("+") -> plus.copy(alpha = 0.10f)
                line.startsWith("-") -> minus.copy(alpha = 0.10f)
                line.startsWith("@@") -> hunk.copy(alpha = 0.10f)
                else -> Color.Transparent
            }
            Text(
                line.ifEmpty { " " },
                fontFamily = FontFamily.Monospace,
                fontSize = AndrocTextSize.Detail,
                lineHeight = AndrocTextSize.DetailLineHeight,
                color = color,
                softWrap = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
            )
        }
    }
}

fun meaningfulDiffLines(diff: String): List<String> =
    diff.lineSequence().filterNot { line ->
        line.startsWith("Index: ") || line.startsWith("===") ||
            line.startsWith("--- ") || line.startsWith("+++ ")
    }.toList()

/** 折叠状态只显示真正的改动行，避免前 10 行全是 patch 头。 */
fun diffPreview(diff: String, maxLines: Int): String =
    meaningfulDiffLines(diff).take(maxLines).joinToString("\n")
