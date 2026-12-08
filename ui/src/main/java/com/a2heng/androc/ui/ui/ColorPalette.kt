package com.a2heng.androc.ui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * HSV 网格调色盘：上亮低饱和 → 下暗高饱和，右侧可选灰度列，
 * 底部是透明度滑条。交互与 Miuix 的 ColorPalette 一致，外观走 COUI 主题。
 */
@Composable
fun CouiColorPalette(
    color: Color,
    onColorChanged: (Color) -> Unit,
    modifier: Modifier = Modifier,
    rows: Int = 7,
    hueColumns: Int = 12,
    includeGrayColumn: Boolean = true,
    showPreview: Boolean = true,
    cornerRadius: Dp = 16.dp,
    indicatorRadius: Dp = 12.dp,
) {
    val columns = hueColumns + if (includeGrayColumn) 1 else 0
    val current by rememberUpdatedState(color)
    val notify by rememberUpdatedState(onColorChanged)
    val selected = remember(color, rows, hueColumns, includeGrayColumn) {
        nearestPaletteCell(color, rows, hueColumns, includeGrayColumn)
    }

    Column(modifier.fillMaxWidth()) {
        if (showPreview) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Spacer(Modifier.width(10.dp))
                CouiText(
                    color.hex(),
                    style = CouiTheme.type.label,
                    color = CouiTheme.colors.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                CouiText(
                    "不透明度 ${(color.alpha * 100).toInt()}%",
                    style = CouiTheme.type.labelSmall,
                    color = Coui.label(),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(columns / rows.toFloat())
                .clip(RoundedCornerShape(cornerRadius))
                .pointerInput(rows, hueColumns, includeGrayColumn) {
                    detectTapGestures { offset ->
                        val cw = size.width / columns
                        val ch = size.height / rows
                        val col = (offset.x / cw).toInt().coerceIn(0, columns - 1)
                        val row = (offset.y / ch).toInt().coerceIn(0, rows - 1)
                        val picked = paletteCellColor(col, row, rows, hueColumns, includeGrayColumn)
                        notify(picked.copy(alpha = current.alpha))
                    }
                },
        ) {
            val cw = size.width / columns
            val ch = size.height / rows
            for (row in 0 until rows) {
                for (col in 0 until columns) {
                    drawRect(
                        paletteCellColor(col, row, rows, hueColumns, includeGrayColumn),
                        topLeft = Offset(col * cw, row * ch),
                        size = Size(cw + 0.5f, ch + 0.5f),
                    )
                }
            }
            val (selCol, selRow) = selected
            val center = Offset((selCol + 0.5f) * cw, (selRow + 0.5f) * ch)
            drawCircle(
                Color.Black.copy(alpha = 0.35f),
                radius = indicatorRadius.toPx() + 1.5.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                Color.White,
                radius = indicatorRadius.toPx(),
                center = center,
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }

        Spacer(Modifier.height(12.dp))
        AlphaSlider(color) { alpha -> notify(color.copy(alpha = alpha)) }
    }
}

/** 透明度滑条：棋盘格底 + 当前色渐变 + 圆形手柄。 */
@Composable
private fun AlphaSlider(color: Color, onAlpha: (Float) -> Unit) {
    val notify by rememberUpdatedState(onAlpha)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { off ->
                    notify((off.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    notify((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
    ) {
        val trackH = 12.dp.toPx()
        val top = (size.height - trackH) / 2f
        val corner = androidx.compose.ui.geometry.CornerRadius(trackH / 2f)
        val left = 10.dp.toPx()
        val right = size.width - 10.dp.toPx()
        val w = right - left

        // 棋盘格（两档灰）只在轨道范围内画
        val cell = trackH / 2f
        var y = top
        var row = 0
        while (y < top + trackH) {
            var x = left
            var col = 0
            while (x < right) {
                drawRect(
                    if ((row + col) % 2 == 0) Color(0xFFD9D9DE) else Color(0xFFF2F2F5),
                    topLeft = Offset(x, y),
                    size = Size(minOf(cell, right - x), minOf(cell, top + trackH - y)),
                )
                x += cell
                col++
            }
            y += cell
            row++
        }
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(color.copy(alpha = 0f), color.copy(alpha = 1f)),
                startX = left,
                endX = right,
            ),
            topLeft = Offset(left, top),
            size = Size(w, trackH),
            cornerRadius = corner,
        )
        val thumbX = left + w * color.alpha.coerceIn(0f, 1f)
        drawCircle(Color.White, radius = 11.dp.toPx(), center = Offset(thumbX, center.y))
        drawCircle(
            Color.Black.copy(alpha = 0.35f),
            radius = 11.dp.toPx(),
            center = Offset(thumbX, center.y),
            style = Stroke(width = 1.dp.toPx()),
        )
        drawCircle(
            color.copy(alpha = 1f),
            radius = 7.dp.toPx(),
            center = Offset(thumbX, center.y),
        )
    }
}

private fun paletteCellColor(
    col: Int,
    row: Int,
    rows: Int,
    hueColumns: Int,
    grayColumn: Boolean,
): Color {
    val t = if (rows <= 1) 0f else row / (rows - 1f)
    if (grayColumn && col == hueColumns) {
        val g = 1f - t
        return Color(g, g, g)
    }
    val hue = col / hueColumns.toFloat() * 360f
    val saturation = 0.10f + 0.90f * t
    val value = 1f - 0.55f * t
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))
}

private fun nearestPaletteCell(
    color: Color,
    rows: Int,
    hueColumns: Int,
    grayColumn: Boolean,
): Pair<Int, Int> {
    val columns = hueColumns + if (grayColumn) 1 else 0
    var best = 0 to 0
    var bestDistance = Float.MAX_VALUE
    for (row in 0 until rows) {
        for (col in 0 until columns) {
            val cell = paletteCellColor(col, row, rows, hueColumns, grayColumn)
            val dr = cell.red - color.red
            val dg = cell.green - color.green
            val db = cell.blue - color.blue
            val distance = dr * dr + dg * dg + db * db
            if (distance < bestDistance) {
                bestDistance = distance
                best = col to row
            }
        }
    }
    return best
}

fun Color.hex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)
