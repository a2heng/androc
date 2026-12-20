package com.a2heng.androc.ui.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Forward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Share
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

// ---------------------------------------------------------------------------
// 图片：统一解码 + 缓存 + 全屏缩放浏览。所有地方（聊天、工具输出、文件页）共用这一套。
//   · data:image/...;base64、http(s)、file://、绝对路径都能读
//   · 命中缓存直接显示，解码最长边压到 maxSide，避免大图 OOM
//   · 全屏浏览用 Telephoto：双指缩放、双击放大、放大后可拖动、边界回弹都是现成的
// ---------------------------------------------------------------------------

private val imageCache: LruCache<String, Bitmap> =
    object : LruCache<String, Bitmap>(16 * 1024) { // 16 MB
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

private val imageHttp by lazy { OkHttpClient() }

/** 缓存按「解码尺寸 + 来源」区分，避免缩略图的小图污染全屏大图。 */
private fun imageCacheKey(src: String, maxSide: Int): String = "$maxSide:$src"

/** 已解码的图（只查缓存，不触发加载）。 */
fun cachedImage(src: String, maxSide: Int = 1600): Bitmap? = imageCache.get(imageCacheKey(src, maxSide))

/** 一张图的加载状态：还在解码、失败、或已就绪。 */
data class ImageBitmapState(val bitmap: Bitmap?, val loading: Boolean) {
    val failed: Boolean get() = !loading && bitmap == null
}

/**
 * 异步解码一张图，组合阶段只查缓存。
 * data: URI 的 base64 解码和 BitmapFactory 解码都是毫秒级以上的工作，不能放在组合里同步做。
 */
@Composable
fun rememberImageBitmapState(src: String?, maxSide: Int = 1600): ImageBitmapState {
    // 没有图片（绝大多数工具卡）：不创建 state，也不启动协程
    if (src == null) return ImageBitmapState(null, loading = false)
    val cached = remember(src, maxSide) { cachedImage(src, maxSide) }
    var state by remember(src, maxSide) {
        mutableStateOf(ImageBitmapState(cached, loading = src != null && cached == null))
    }
    LaunchedEffect(src, maxSide) {
        val url = src
        if (url != null && state.bitmap == null) {
            state = ImageBitmapState(loadImageBitmap(url, maxSide), loading = false)
        }
    }
    return state
}

/** 把字节流解码成 Bitmap，最长边不超过 maxSide。 */
fun decodeBitmapBytes(bytes: ByteArray, maxSide: Int = 1600): Bitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
    return runCatching {
        android.graphics.BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }.getOrNull()
}

/** 读一张图：支持 data: / http(s) / file:// / 本地路径。失败返回 null。 */
suspend fun loadImageBitmap(src: String, maxSide: Int = 1600): Bitmap? {
    cachedImage(src, maxSide)?.let { return it }
    val bitmap = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = when {
                src.startsWith("data:") -> {
                    val comma = src.indexOf(',')
                    if (comma < 0) null else Base64.decode(src.substring(comma + 1), Base64.DEFAULT)
                }
                src.startsWith("http://") || src.startsWith("https://") -> {
                    imageHttp.newCall(Request.Builder().url(src).build()).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.bytes() else null
                    }
                }
                else -> {
                    val path = if (src.startsWith("file://")) {
                        android.net.Uri.parse(src).path
                    } else {
                        src
                    }
                    path?.let { p -> File(p).takeIf { it.isFile }?.readBytes() }
                }
            }
            bytes?.let { decodeBitmapBytes(it, maxSide) }
        }.getOrNull()
    }
    if (bitmap != null) imageCache.put(imageCacheKey(src, maxSide), bitmap)
    return bitmap
}

/** 全屏图片浏览：黑底 + 顶部标题/关闭 + 底部分享/保存栏，手势全部交给 Telephoto。 */
@Composable
fun ZoomableImageDialog(
    bitmap: Bitmap,
    title: String? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            key(bitmap) {
                val zoomState = rememberZoomableState()
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = title ?: "图片",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .zoomable(zoomState),
                )
            }
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            0.22f to Color.Transparent,
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Symbol(MiuixIcons.Symbol.Close1, contentDescription = "关闭", tint = Color.White)
                }
                if (!title.isNullOrBlank()) {
                    Text(
                        title,
                        style = MiuixTheme.textStyles.body2,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                }
            }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
                    .background(Color(0xFF1F1F22), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { shareImage(context, bitmap, title ?: "image") },
                    modifier = Modifier.size(36.dp),
                ) {
                    Symbol(
                        MiuixIcons.Symbol.Share,
                        contentDescription = "分享图片",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
                IconButton(
                    onClick = {
                        val ok = saveImageToGallery(context, bitmap, title ?: "image")
                        android.widget.Toast.makeText(
                            context,
                            if (ok) "已保存到相册 Pictures/Androc" else "保存失败",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Symbol(
                        MiuixIcons.Symbol.Download,
                        contentDescription = "保存图片",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Text(
                    "${bitmap.width} × ${bitmap.height}",
                    style = MiuixTheme.textStyles.footnote2,
                    fontSize = AndrocTextSize.Badge,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.padding(start = 4.dp, end = 10.dp),
                )
            }
        }
    }
}

/** 保存到系统相册（Android 10+ 走 MediaStore，无需存储权限）。 */
fun saveImageToGallery(context: Context, bitmap: Bitmap, name: String = "image"): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    return try {
        val fileName = "androc-${safeShareName(name)}-${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_PICTURES}/Androc")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        val written = resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
        if (!written) {
            resolver.delete(uri, null, null)
            return false
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    } catch (_: Exception) {
        false
    }
}

/**
 * 分享：统一走「写 cache/share → FileProvider → 系统分享面板」。
 * 不需要任何存储权限（比「保存到相册」省掉 WRITE_EXTERNAL_STORAGE / MANAGE_MEDIA 之类）。
 */
private fun shareDir(context: Context): File {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    // 顺手清掉一天前的旧分享文件，避免 cache 越攒越大
    val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    dir.listFiles()?.forEach { f -> if (f.isFile && f.lastModified() < cutoff) f.delete() }
    return dir
}

private fun safeShareName(name: String): String =
    name.ifBlank { "androc" }.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)

/** 把 cache/share 里的文件交给系统分享面板。 */
internal fun shareFile(context: Context, file: File, mime: String, label: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, label))
}

/** 长按分享图片。 */
fun shareImage(context: Context, bitmap: Bitmap, name: String = "image") {
    try {
        val file = File(shareDir(context), "${safeShareName(name)}-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shareFile(context, file, "image/png", "分享图片")
    } catch (e: Exception) {
        android.widget.Toast.makeText(
            context,
            "分享失败：${e.message ?: "未知错误"}",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
}

/** 长按分享卡片：把格式化的输入/输出写成 .md 文件，以文件形式发出去。 */
fun shareText(context: Context, text: String, name: String = "card") {
    try {
        val file = File(shareDir(context), "${safeShareName(name)}-${System.currentTimeMillis()}.md")
        file.writeText(text)
        shareFile(context, file, "text/plain", "分享卡片")
    } catch (e: Exception) {
        android.widget.Toast.makeText(
            context,
            "分享失败：${e.message ?: "未知错误"}",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
}

/** 已经拿到 Bitmap 的预览图：点一下全屏看大图。 */
@Composable
fun ClickableBitmap(
    bitmap: Bitmap,
    title: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    contentDescription: String? = title,
) {
    var open by remember(bitmap) { mutableStateOf(false) }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.clickableNoRipple { open = true },
    )
    if (open) ZoomableImageDialog(bitmap, title) { open = false }
}

/**
 * 多图全屏查看：左右滑动翻页，单页仍支持双指缩放。
 * 缩放后横向手势会被图片吃掉，所以左右两侧另给翻页按钮兜底。
 */
@Composable
fun ZoomableImagePagerDialog(
    uris: List<String>,
    initialIndex: Int = 0,
    title: String = "图片",
    onClose: () -> Unit,
) {
    if (uris.isEmpty()) return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val pager = rememberPagerState(
                initialPage = initialIndex.coerceIn(0, uris.lastIndex),
            ) { uris.size }
            val currentBitmap = rememberImageBitmapState(
                uris[pager.currentPage.coerceIn(0, uris.lastIndex)],
            ).bitmap
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val uri = uris[page]
                val state = rememberImageBitmapState(uri)
                val bitmap = state.bitmap
                if (bitmap != null) {
                    key(bitmap) {
                        val zoomState = rememberZoomableState()
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .zoomable(zoomState),
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (state.loading) "加载中…" else "图片无法解码",
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }
            // 顶栏：渐变遮罩 + 关闭 + 标题 + 页码，没有悬浮圆钮
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            0.22f to Color.Transparent,
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.Top,
            ) {
                IconButton(onClick = onClose) {
                    Symbol(
                        MiuixIcons.Symbol.Close1,
                        contentDescription = "关闭",
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.width(2.dp))
                Text(
                    title,
                    style = MiuixTheme.textStyles.body2,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(top = 12.dp),
                )
                if (currentBitmap != null) {
                    IconButton(
                        onClick = { shareImage(context, currentBitmap, title) },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Symbol(
                            MiuixIcons.Symbol.Share,
                            contentDescription = "分享图片",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val ok = saveImageToGallery(context, currentBitmap, title)
                            android.widget.Toast.makeText(
                                context,
                                if (ok) "已保存到相册 Pictures/Androc" else "保存失败",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Symbol(
                            MiuixIcons.Symbol.Download,
                            contentDescription = "保存图片",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (uris.size > 1) {
                    Surface(
                        color = Color(0xFF1F1F22),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(
                            "${pager.currentPage + 1} / ${uris.size}",
                            style = MiuixTheme.textStyles.footnote2,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            // 底栏：一颗深色胶囊，多图时两端给轻量翻页箭头
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
                    .background(Color(0xFF1F1F22), RoundedCornerShape(50))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uris.size > 1) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0))
                            }
                        },
                        enabled = pager.currentPage > 0,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Symbol(
                            MiuixIcons.Symbol.Back,
                            contentDescription = "上一张",
                            tint = if (pager.currentPage > 0) Color.White
                            else Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    if (uris.size > 1) "左右滑动切换 · 双指缩放"
                    else "双指缩放 · 双击放大",
                    style = MiuixTheme.textStyles.footnote2,
                    fontSize = AndrocTextSize.Badge,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                if (uris.size > 1) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(uris.lastIndex))
                            }
                        },
                        enabled = pager.currentPage < uris.lastIndex,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Symbol(
                            MiuixIcons.Symbol.Forward,
                            contentDescription = "下一张",
                            tint = if (pager.currentPage < uris.lastIndex) Color.White
                            else Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
