package com.a2heng.androc.ui.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** 解码/分析后的音频可视化：顶部波形 + 底部 Mel 频谱合并进一张 Bitmap，播放时只叠加移动竖线。 */
data class AudioVisualData(val bitmap: Bitmap)

// 分析尽量用源采样率（最高 48kHz）直接做 1024/512，时间与频率分辨率都比先降到 16k 高。
private const val ANALYSIS_SAMPLE_RATE_CAP = 48_000

/** mel bin 跟随 FFT 规模分档：NFFT 512/1024/2048 分别用 80/128/256。 */
private fun melBinsFor(fftN: Int): Int = when {
    fftN >= 2048 -> 256
    fftN >= 1024 -> 128
    else -> 80
}

/**
 * 按源采样率选择 NFFT / HOP（全部保持 2 的幂，radix-2 FFT）：
 *  · 32k-48k：2048 / 256（高采样率下时间帧密度更密）
 *  · 16k-31.999k：1024 / 256
 *  · 8k-15.999k：512 / 128
 */
private fun fftConfigFor(sampleRate: Int): Pair<Int, Int> = when {
    sampleRate >= 32_000 -> 2048 to 256
    sampleRate >= 16_000 -> 1024 to 256
    else -> 512 to 128
}
private const val VIS_WIDTH = 2048
private const val VIS_HEIGHT = 512
private const val WAVE_HEIGHT = 96
private const val WAVE_GAP = 12
private const val SPEC_HEIGHT = VIS_HEIGHT - WAVE_HEIGHT - WAVE_GAP

/** 正在后台解码并计算波形/频谱，调用方在离开页面时取消。 */
suspend fun analyzeAudioVisual(context: Context, uri: Uri): AudioVisualData? {
    val decoded = withContext(Dispatchers.IO) { decodeMonoPcm(context.applicationContext, uri) } ?: return null
    val bitmap = withContext(Dispatchers.Default) {
        buildVisualBitmap(decoded.samples, decoded.sampleRate)
    }
    return bitmap?.let(::AudioVisualData)
}

@Composable
fun AudioVisualizer(
    uri: Uri,
    playing: Boolean,
    positionProvider: () -> Long,
    durationMs: Long,
    landscape: Boolean,
    onScrubStart: () -> Unit,
    onScrubFraction: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    lineRevision: Int = 0,
    sideHeader: @Composable () -> Unit = {},
    sideFooter: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visualHeight = 220.dp
    var visual by remember(uri) { mutableStateOf<AudioVisualData?>(null) }
    var loading by remember(uri) { mutableStateOf(true) }
    var failed by remember(uri) { mutableStateOf(false) }
    // 0f = 全部；否则是窗口秒数。实际窗口取 min(选项秒数, 全曲时长)。
    var windowSec by remember(uri) { mutableStateOf(0f) }
    var scroll by remember(uri) { mutableFloatStateOf(0f) }
    // 播放竖线单独逐帧更新，只触发自身 Draw 重绘，不带动整张卡片重组。
    var linePosMs by remember(uri) {
        mutableFloatStateOf(positionProvider().coerceAtLeast(0L).toFloat())
    }
    var dragging by remember(uri) { mutableStateOf(false) }
    var dragPos by remember(uri) { mutableLongStateOf(0L) }

    LaunchedEffect(uri) {
        loading = true
        failed = false
        visual = null
        windowSec = 0f
        scroll = 0f
        val result = runCatching { analyzeAudioVisual(context, uri) }.getOrNull()
        visual = result
        failed = result == null
        loading = false
    }

    LaunchedEffect(uri, playing, lineRevision) {
        if (!playing) {
            linePosMs = positionProvider().coerceAtLeast(0L).toFloat()
            return@LaunchedEffect
        }
        // 竖线不再跟随 currentPosition（播放器位置有粒度/会抖动）：
        // 纯帧间隔单调匀速推进；只在开始/暂停/seek/长帧中断时才读取播放器位置。
        var lastFrameNs = 0L
        var smoothMs = positionProvider().coerceAtLeast(0L).toFloat()
        while (true) {
            withFrameNanos { frameNs ->
                if (dragging) {
                    lastFrameNs = 0L
                    return@withFrameNanos
                }
                if (lastFrameNs == 0L) {
                    lastFrameNs = frameNs
                    smoothMs = positionProvider().coerceAtLeast(0L).toFloat()
                } else {
                    val deltaMs = (frameNs - lastFrameNs) / 1_000_000f
                    lastFrameNs = frameNs
                    if (deltaMs > 500f) {
                        smoothMs = positionProvider().coerceAtLeast(0L).toFloat()
                    } else {
                        smoothMs += deltaMs
                    }
                }
                linePosMs = smoothMs.coerceAtLeast(0f)
            }
        }
    }

    val dur = durationMs.coerceAtLeast(1L)
    val visible = if (windowSec <= 0f || durationMs <= 0L) {
        1f
    } else {
        (windowSec * 1000f / durationMs.toFloat()).coerceIn(0f, 1f)
    }
    val canScroll = visible < 0.995f && !loading && !failed
    val maxStart = (1f - visible).coerceAtLeast(0f)
    val startFraction = if (canScroll) scroll.coerceIn(0f, 1f) * maxStart else 0f
    val windowOptions = listOf(
        0f to "全部",
        20f to "20秒",
        10f to "10秒",
        5f to "5秒",
        2f to "2秒",
    )
    val selectWindow: (Float) -> Unit = { sec ->
        windowSec = sec
        if (sec <= 0f || durationMs <= 0L) {
            scroll = 0f
        } else {
            val newVisible = (sec * 1000f / durationMs.toFloat()).coerceIn(0f, 1f)
            val newMaxStart = (1f - newVisible).coerceAtLeast(0f)
            if (newMaxStart <= 0f) {
                scroll = 0f
            } else {
                val playFraction = (
                    positionProvider().coerceIn(0L, dur).toFloat() / dur.toFloat()
                    ).coerceIn(0f, 1f)
                val start = (playFraction - newVisible / 2f).coerceIn(0f, newMaxStart)
                scroll = (start / newMaxStart).coerceIn(0f, 1f)
            }
        }
    }

    val visualizer: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            boxModifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0D1117)),
            contentAlignment = Alignment.Center,
        ) {
            val data = visual
            when {
                loading -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), progress = null, strokeWidth = 2.dp)
                    Text(
                        "正在分析波形与频谱…",
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }

                failed || data == null -> Text(
                    "无法生成波形与频谱",
                    style = MiuixTheme.textStyles.footnote2,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )

                else -> {
                    val imageBitmap = remember(data) { data.bitmap.asImageBitmap() }
                    // 静态位图单独一层：只随窗口/横向滚动或分析结果重绘，并缓存成独立图层，
                    // 播放时竖线图层逐帧失效不会带动位图重新缩放绘制。
                    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                        val bmp = data.bitmap
                        val srcW = (bmp.width * visible).roundToInt().coerceIn(1, bmp.width)
                        val srcX = (bmp.width * startFraction).roundToInt().coerceIn(0, bmp.width - srcW)
                        drawImage(
                            image = imageBitmap,
                            srcOffset = IntOffset(srcX, 0),
                            srcSize = IntSize(srcW, bmp.height),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer()
                            .pointerInput(durationMs, visible, startFraction) {
                                if (durationMs <= 0L) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    dragging = true
                                    onScrubStart()
                                    try {
                                        val width = size.width.toFloat().coerceAtLeast(1f)
                                        val fraction = (startFraction + (down.position.x / width) * visible)
                                            .coerceIn(0f, 1f)
                                        dragPos = (fraction * durationMs).toLong().coerceIn(0L, durationMs)
                                        onScrubFraction(fraction)
                                        down.consume()
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                change.consume()
                                                break
                                            }
                                            val f = (startFraction + (change.position.x / width) * visible)
                                                .coerceIn(0f, 1f)
                                            dragPos = (f * durationMs).toLong().coerceIn(0L, durationMs)
                                            onScrubFraction(f)
                                            change.consume()
                                        }
                                    } finally {
                                        dragging = false
                                        onScrubEnd()
                                        linePosMs = positionProvider().coerceAtLeast(0L).toFloat()
                                    }
                                }
                            },
                    ) {
                        val durValue = durationMs.coerceAtLeast(1L)
                        val pos = if (dragging) dragPos.toFloat() else linePosMs
                        val playFraction = (pos.coerceIn(0f, durValue.toFloat()) / durValue.toFloat())
                            .coerceIn(0f, 1f)
                        val relative = if (visible > 0f) (playFraction - startFraction) / visible else -1f
                        if (relative in 0f..1f) {
                            val x = size.width * relative
                            // 只有一条干净的竖线，去掉圆坨和多余装饰。
                            drawLine(
                                color = Color.Black.copy(alpha = 0.45f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 3.dp.toPx(),
                            )
                            drawLine(
                                color = Color.White,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 1.5.dp.toPx(),
                            )
                        }
                    }
                }
            }
        }
    }
    val controls: @Composable (Modifier) -> Unit = { cardModifier ->
        Surface(
            color = MiuixTheme.colorScheme.surfaceContainerHigh,
            contentColor = MiuixTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(12.dp),
            modifier = cardModifier,
        ) {
            Column(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (landscape) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val full = windowOptions.first()
                        WindowOptionChip(
                            label = full.second,
                            selected = kotlin.math.abs(windowSec - full.first) < 0.01f,
                            fillWidth = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectWindow(full.first) },
                        )
                        windowOptions.drop(1).chunked(2).forEach { pair ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                pair.forEach { (sec, label) ->
                                    WindowOptionChip(
                                        label = label,
                                        selected = kotlin.math.abs(windowSec - sec) < 0.01f,
                                        fillWidth = true,
                                        modifier = Modifier.weight(1f),
                                        onClick = { selectWindow(sec) },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        windowOptions.forEach { (sec, label) ->
                            WindowOptionChip(
                                label = label,
                                selected = kotlin.math.abs(windowSec - sec) < 0.01f,
                                modifier = Modifier.weight(1f),
                                fillWidth = true,
                                onClick = { selectWindow(sec) },
                            )
                        }
                    }
                }
                Slider(
                    value = if (canScroll) scroll.coerceIn(0f, 1f) else 0f,
                    onValueChange = { if (canScroll) scroll = it.coerceIn(0f, 1f) },
                    enabled = canScroll,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (canScroll) 1f else 0.4f),
                )
            }
        }
    }
    if (landscape) {
        // 横屏：左侧只有频谱/波形并吃满可用高度，右侧竖排按钮/文件名/文件信息/两张卡片。
        Row(
            modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            visualizer(Modifier.weight(1f).fillMaxHeight())
            Column(
                Modifier.width(168.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sideHeader()
                controls(Modifier.fillMaxWidth())
                sideFooter()
            }
        }
    } else {
        Column(
            modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            visualizer(Modifier.fillMaxWidth().height(visualHeight))
            if (!loading && !failed) {
                controls(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WindowOptionChip(
    label: String,
    selected: Boolean,
    fillWidth: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) MiuixTheme.colorScheme.primary
        else MiuixTheme.colorScheme.secondaryContainer,
        contentColor = if (selected) MiuixTheme.colorScheme.onPrimary
        else MiuixTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.clickableNoRipple(onClick),
    ) {
        Box(
            Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MiuixTheme.textStyles.footnote2,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private class FloatList(initialCapacity: Int = 4096) {
    private var data = FloatArray(initialCapacity.coerceAtLeast(16))
    var size = 0
        private set

    fun add(value: Float) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = value
    }

    fun toArray(): FloatArray = data.copyOf(size)
}

/** 线性插值流式重采样到 targetRate（只降不升，保持足够分析精度又降低 FFT 次数）。 */
private class MonoResampler(val sourceRate: Int, val targetRate: Int) {
    private val out = FloatList(maxOf(4096, targetRate * 8))
    private val step = sourceRate.toDouble() / targetRate.toDouble()
    private val passthrough = sourceRate == targetRate
    private var started = false
    private var previous = 0f
    private var previousIndex = 0L
    private var t = 0.0

    fun add(sample: Float) {
        if (passthrough) {
            out.add(sample)
            return
        }
        if (!started) {
            started = true
            previous = sample
            previousIndex = 0L
            out.add(sample)
            t = step
            return
        }
        val currentIndex = previousIndex + 1
        while (t <= currentIndex.toDouble()) {
            val frac = (t - previousIndex.toDouble()).toFloat().coerceIn(0f, 1f)
            out.add(previous + (sample - previous) * frac)
            t += step
        }
        previous = sample
        previousIndex = currentIndex
    }

    fun finish(): FloatArray = out.toArray()
}

private data class DecodedAudio(val samples: FloatArray, val sampleRate: Int)

private fun decodeMonoPcm(context: Context, uri: Uri): DecodedAudio? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(context, uri, null)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = f
                break
            }
        }
        if (trackIndex < 0 || format == null) return null
        extractor.selectTrack(trackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
        val inputRate = format.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100).coerceAtLeast(8_000)
        val inputChannels = format.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
        val targetRate = min(ANALYSIS_SAMPLE_RATE_CAP, inputRate)

        // WAV/PCM 轨道可能直接给 audio/raw，不需要编解码器；直接按采样格式转单声道并重采样。
        if (mime == "audio/raw") {
            val encoding = format.getIntegerOrDefault(
                MediaFormat.KEY_PCM_ENCODING,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val resampler = MonoResampler(inputRate, targetRate)
            val buffer = ByteBuffer.allocateDirect(256 * 1024)
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                buffer.position(0)
                buffer.limit(size)
                appendPcm(buffer, inputChannels, encoding, resampler)
                extractor.advance()
            }
            return DecodedAudio(resampler.finish(), targetRate)
        }

        val decoder = MediaCodec.createDecoderByType(mime)
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()

        var sourceRate = inputRate
        var channels = inputChannels
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        var resampler = MonoResampler(sourceRate, min(ANALYSIS_SAMPLE_RATE_CAP, sourceRate))
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        while (!outputDone) {
            if (!inputDone) {
                val inIndex = decoder.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val input = decoder.getInputBuffer(inIndex)
                    val sampleSize = if (input != null) extractor.readSampleData(input, 0) else -1
                    if (sampleSize < 0) {
                        decoder.queueInputBuffer(
                            inIndex,
                            0,
                            0,
                            0,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val outIndex = decoder.dequeueOutputBuffer(info, 10_000)
            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outFormat = decoder.outputFormat
                    val rate = outFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sourceRate)
                    if (rate > 0 && rate != sourceRate) {
                        sourceRate = rate
                        resampler = MonoResampler(sourceRate, min(ANALYSIS_SAMPLE_RATE_CAP, sourceRate))
                    }
                    channels = outFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        .coerceAtLeast(1)
                    encoding = outFormat.getIntegerOrDefault(
                        MediaFormat.KEY_PCM_ENCODING,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                }

                outIndex >= 0 -> {
                    if (info.size > 0) {
                        val output = decoder.getOutputBuffer(outIndex)
                        if (output != null) {
                            output.position(info.offset)
                            output.limit(info.offset + info.size)
                            appendPcm(output, channels, encoding, resampler)
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        }
        return DecodedAudio(resampler.finish(), resampler.targetRate)
    } catch (_: Exception) {
        return null
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}

private fun MediaFormat.getIntegerOrDefault(key: String, fallback: Int): Int =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(fallback) else fallback

private fun appendPcm(
    buffer: ByteBuffer,
    channels: Int,
    encoding: Int,
    resampler: MonoResampler,
) {
    buffer.order(ByteOrder.LITTLE_ENDIAN)
    val bytesPerSample = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> 4
        AudioFormat.ENCODING_PCM_8BIT -> 1
        else -> 2
    }
    val frameBytes = bytesPerSample * channels
    if (frameBytes <= 0 || buffer.remaining() < frameBytes) return
    val frames = buffer.remaining() / frameBytes
    for (frame in 0 until frames) {
        var sum = 0f
        for (ch in 0 until channels) {
            val sample = when (encoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> buffer.float
                AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 0xFF) - 128) / 128f
                else -> buffer.short / 32768f
            }
            sum += sample
        }
        resampler.add(sum / channels)
    }
}

private suspend fun buildVisualBitmap(samples: FloatArray, sampleRate: Int): Bitmap? {
    if (samples.isEmpty()) return null
    val bitmap = Bitmap.createBitmap(VIS_WIDTH, VIS_HEIGHT, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(VIS_WIDTH * VIS_HEIGHT) { 0xFF0D1117.toInt() }
    drawWaveform(samples, pixels)
    drawSpectrogram(samples, sampleRate, pixels)
    bitmap.setPixels(pixels, 0, VIS_WIDTH, 0, 0, VIS_WIDTH, VIS_HEIGHT)
    return bitmap
}

private fun drawWaveform(samples: FloatArray, pixels: IntArray) {
    val center = WAVE_HEIGHT / 2
    val maxHalf = WAVE_HEIGHT / 2 - 1
    val color = 0xFF7DCFFF.toInt()
    for (col in 0 until VIS_WIDTH) {
        val start = (col.toLong() * samples.size / VIS_WIDTH).toInt().coerceIn(0, samples.size - 1)
        val end = (((col + 1).toLong() * samples.size) / VIS_WIDTH).toInt()
            .coerceAtLeast(start + 1)
            .coerceAtMost(samples.size)
        var peak = 0f
        for (i in start until end) {
            val a = abs(samples[i])
            if (a > peak) peak = a
        }
        val amp = sqrt(peak.coerceIn(0f, 1f))
        val half = (amp * maxHalf).toInt()
        if (half <= 0 && peak > 0.0005f) {
            pixels[col + center * VIS_WIDTH] = color
        } else if (half > 0) {
            for (y in (center - half)..(center + half)) {
                if (y in 0 until WAVE_HEIGHT) pixels[col + y * VIS_WIDTH] = color
            }
        }
    }
}

private class MelFilter(val start: Int, val weights: FloatArray)

private suspend fun drawSpectrogram(samples: FloatArray, sampleRate: Int, pixels: IntArray) {
    val (fftN, fftHop) = fftConfigFor(sampleRate)
    val melBins = melBinsFor(fftN)
    val window = FloatArray(fftN) { i ->
        (0.5 - 0.5 * cos(2.0 * Math.PI * i / (fftN - 1))).toFloat()
    }
    val bits = Integer.numberOfTrailingZeros(fftN)
    val bitRev = IntArray(fftN) { i -> Integer.reverse(i) ushr (32 - bits) }
    val cosTable = FloatArray(fftN / 2) { i -> cos(2.0 * Math.PI * i / fftN).toFloat() }
    val sinTable = FloatArray(fftN / 2) { i -> -sin(2.0 * Math.PI * i / fftN).toFloat() }
    val filters = buildMelFilters(sampleRate, fftN, melBins)
    val frames = ((samples.size + fftHop - 1) / fftHop).coerceAtLeast(1)
    val energies = FloatArray(frames * melBins)

    // 按采样率自适应 NFFT/HOP；帧之间并行分摊到多核。
    val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    val chunk = ((frames + threads - 1) / threads).coerceAtLeast(1)
    coroutineScope {
        (0 until frames step chunk).map { startFrame ->
            async(Dispatchers.Default) {
                val endFrame = min(frames, startFrame + chunk)
                val re = FloatArray(fftN)
                val im = FloatArray(fftN)
                for (frame in startFrame until endFrame) {
                    if ((frame and 31) == 0) currentCoroutineContext().ensureActive()
                    val base = frame * fftHop
                    for (i in 0 until fftN) {
                        val idx = base + i
                        re[i] = (if (idx < samples.size) samples[idx] else 0f) * window[i]
                        im[i] = 0f
                    }
                    fftRadix2(re, im, bitRev, cosTable, sinTable)
                    val offset = frame * melBins
                    for (m in 0 until melBins) {
                        val filter = filters[m]
                        var power = 0f
                        val weights = filter.weights
                        for (j in weights.indices) {
                            val bin = filter.start + j
                            power += (re[bin] * re[bin] + im[bin] * im[bin]) * weights[j]
                        }
                        energies[offset + m] = 10f * log10(power + 1e-12f)
                    }
                }
            }
        }.awaitAll()
    }

    var maxDb = -120f
    for (v in energies) if (v > maxDb) maxDb = v
    val floorDb = maxDb - 68f
    val span = (maxDb - floorDb).coerceAtLeast(1f)
    val palette = melPalette()
    val specTop = WAVE_HEIGHT + WAVE_GAP
    for (col in 0 until VIS_WIDTH) {
        val f0 = ((col.toLong() * frames) / VIS_WIDTH).toInt().coerceIn(0, frames - 1)
        val f1 = (((col + 1).toLong() * frames) / VIS_WIDTH).toInt()
            .coerceAtLeast(f0 + 1)
            .coerceAtMost(frames)
        for (y in 0 until SPEC_HEIGHT) {
            // 纵向在相邻 mel bin 间线性插值，避免 256 band 映射到 400+px 时的阶梯/分档感。
            val pos = (SPEC_HEIGHT - 1 - y).toFloat() * (melBins - 1) /
                (SPEC_HEIGHT - 1).coerceAtLeast(1)
            val b0 = pos.toInt().coerceIn(0, melBins - 1)
            val b1 = (b0 + 1).coerceAtMost(melBins - 1)
            val frac = pos - b0
            var v0 = -120f
            var v1 = -120f
            for (f in f0 until f1) {
                val offset = f * melBins
                val a = energies[offset + b0]
                if (a > v0) v0 = a
                val b = energies[offset + b1]
                if (b > v1) v1 = b
            }
            val value = v0 + (v1 - v0) * frac
            val norm = ((value - floorDb) / span).coerceIn(0f, 1f)
            pixels[col + (specTop + y) * VIS_WIDTH] = palette[(norm * 255f).toInt().coerceIn(0, 255)]
        }
    }
}

private fun buildMelFilters(sampleRate: Int, fftN: Int, melBins: Int): Array<MelFilter> {
    val fftBins = fftN / 2 + 1
    val fmin = 40f
    val fmax = min(sampleRate / 2f, 16_000f).coerceAtLeast(fmin + 100f)
    fun hzToMel(hz: Float): Float = 2595f * log10(1f + hz / 700f)
    fun melToHz(mel: Float): Float = 700f * (10f.pow(mel / 2595f) - 1f)
    val melMin = hzToMel(fmin)
    val melMax = hzToMel(fmax)
    val hzPoints = FloatArray(melBins + 2) { i ->
        melToHz(melMin + (melMax - melMin) * i / (melBins + 1))
    }
    return Array(melBins) { m ->
        // 在 FFT bin 坐标上对三角滤波器做积分采样，并在线性插值后的功率谱上取权重。
        // 这样窄带（低采样率/低频 mel band 比一个 FFT bin 还窄）不会退化成全 0 权重黑线，
        // 权重归一化后各 band 也不会出现亮度忽高忽低的分档条纹。
        val left = hzPoints[m] * fftN / sampleRate
        val center = hzPoints[m + 1] * fftN / sampleRate
        val right = hzPoints[m + 2] * fftN / sampleRate
        val width = (right - left).coerceAtLeast(1e-4f)
        val startBin = floor(left).toInt().coerceIn(0, fftBins - 1)
        val endBin = ceil(right).toInt().coerceIn(startBin, fftBins - 1)
        val acc = FloatArray(endBin - startBin + 1)
        val samples = max(8, ceil(width * 4f).toInt().coerceAtMost(256))
        for (t in 1 until samples) {
            val x = left + width * t / samples
            val tri = if (x <= center) {
                (x - left) / (center - left).coerceAtLeast(1e-4f)
            } else {
                (right - x) / (right - center).coerceAtLeast(1e-4f)
            }
            if (tri <= 0f) continue
            val k0 = floor(x).toInt()
            val frac = (x - k0).toFloat()
            if (k0 in startBin..endBin) acc[k0 - startBin] += tri * (1f - frac)
            if (k0 + 1 in startBin..endBin) acc[k0 + 1 - startBin] += tri * frac
        }
        var sum = 0f
        for (v in acc) sum += v
        if (sum <= 0f) {
            val nearest = center.roundToInt().coerceIn(startBin, endBin)
            acc.fill(0f)
            acc[nearest - startBin] = 1f
            sum = 1f
        }
        for (i in acc.indices) acc[i] /= sum
        MelFilter(startBin, acc)
    }
}

private fun fftRadix2(
    re: FloatArray,
    im: FloatArray,
    bitRev: IntArray,
    cosTable: FloatArray,
    sinTable: FloatArray,
) {
    val n = re.size
    for (i in 0 until n) {
        val j = bitRev[i]
        if (j > i) {
            val tr = re[i]; re[i] = re[j]; re[j] = tr
            val ti = im[i]; im[i] = im[j]; im[j] = ti
        }
    }
    var len = 2
    while (len <= n) {
        val half = len ushr 1
        val step = n / len
        var i = 0
        while (i < n) {
            var k = 0
            var tw = 0
            while (k < half) {
                val wr = cosTable[tw]
                val wi = sinTable[tw]
                val a = i + k
                val b = a + half
                val vr = re[b] * wr - im[b] * wi
                val vi = re[b] * wi + im[b] * wr
                val ur = re[a]
                val ui = im[a]
                re[a] = ur + vr
                im[a] = ui + vi
                re[b] = ur - vr
                im[b] = ui - vi
                k++
                tw += step
            }
            i += len
        }
        len = len shl 1
    }
}

private fun melPalette(): IntArray {
    val stops = arrayOf(
        0.00f to intArrayOf(13, 17, 23),
        0.16f to intArrayOf(35, 32, 92),
        0.34f to intArrayOf(106, 23, 110),
        0.54f to intArrayOf(181, 54, 110),
        0.74f to intArrayOf(232, 115, 42),
        0.90f to intArrayOf(249, 201, 50),
        1.00f to intArrayOf(252, 255, 230),
    )
    return IntArray(256) { i ->
        val t = i / 255f
        var k = 0
        while (k < stops.size - 2 && t > stops[k + 1].first) k++
        val (t0, c0) = stops[k]
        val (t1, c1) = stops[k + 1]
        val f = ((t - t0) / (t1 - t0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        val r = (c0[0] + (c1[0] - c0[0]) * f).toInt().coerceIn(0, 255)
        val g = (c0[1] + (c1[1] - c0[1]) * f).toInt().coerceIn(0, 255)
        val b = (c0[2] + (c1[2] - c0[2]) * f).toInt().coerceIn(0, 255)
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
