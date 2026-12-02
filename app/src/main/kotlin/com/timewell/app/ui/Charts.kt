package com.timewell.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tap a bar to select it. Bars with available=false are drawn as a dim stub: "no data", not "zero".
 * [limit] draws a dashed reference line (for example the daily budget).
 */
@Composable
fun BarChart(
    values: List<Float>, labels: List<String>, available: List<Boolean>, selected: Int?,
    onSelect: (Int) -> Unit, modifier: Modifier = Modifier, color: Color = LocalPalette.current.primary,
    limit: Float? = null, labelEvery: Int = 1, height: androidx.compose.ui.unit.Dp = 150.dp,
) {
    val p = LocalPalette.current
    val n = values.size.coerceAtLeast(1)
    val max = maxOf(values.maxOrNull() ?: 0f, limit ?: 0f, 1f)
    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(values.size) {
                detectTapGestures { o -> onSelect(((o.x / size.width) * n).toInt().coerceIn(0, n - 1)) }
            },
        ) {
            val slot = size.width / n; val bw = slot * 0.62f
            values.forEachIndexed { i, v ->
                val x = slot * i + (slot - bw) / 2
                if (!available.getOrElse(i) { true }) {
                    drawRoundRect(p.muted.copy(alpha = 0.25f), Offset(x, size.height - 6.dp.toPx()), Size(bw, 6.dp.toPx()), CornerRadius(3.dp.toPx()))
                } else {
                    val bh = (v / max) * (size.height - 4.dp.toPx())
                    val c = if (i == selected) p.secondary else color
                    if (bh > 0f) {
                        drawRoundRect(c.copy(alpha = 0.22f), Offset(x - 2.dp.toPx(), size.height - bh - 2.dp.toPx()), Size(bw + 4.dp.toPx(), bh + 2.dp.toPx()), CornerRadius(5.dp.toPx()))
                        drawRoundRect(c, Offset(x, size.height - bh), Size(bw, bh), CornerRadius(4.dp.toPx()))
                    }
                }
            }
            limit?.let {
                val y = size.height - (it / max) * (size.height - 4.dp.toPx())
                drawLine(p.warn.copy(alpha = 0.8f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(if (i % labelEvery == 0) l else "", Modifier.weight(1f), color = p.muted, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** Trend line. Null points are gaps (no data), never plotted as zero. */
@Composable
fun LineChart(
    values: List<Float?>, selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
    average: Float? = null, height: androidx.compose.ui.unit.Dp = 150.dp,
) {
    val p = LocalPalette.current
    val n = values.size.coerceAtLeast(2)
    val max = maxOf(values.filterNotNull().maxOrNull() ?: 0f, average ?: 0f, 1f)
    Canvas(
        modifier.fillMaxWidth().height(height).pointerInput(values.size) {
            detectTapGestures { o -> onSelect(((o.x / size.width) * (n - 1) + 0.5f).toInt().coerceIn(0, n - 1)) }
        },
    ) {
        fun pt(i: Int, v: Float) = Offset(size.width * i / (n - 1), size.height - 6.dp.toPx() - (v / max) * (size.height - 12.dp.toPx()))
        average?.let {
            val y = pt(0, it).y
            drawLine(p.warn.copy(alpha = 0.7f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        }
        var path: Path? = null
        values.forEachIndexed { i, v ->
            if (v == null) { path?.let { drawPath(it, p.primary, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)) }; path = null }
            else { val o = pt(i, v); if (path == null) path = Path().apply { moveTo(o.x, o.y) } else path!!.lineTo(o.x, o.y) }
        }
        path?.let { drawPath(it, p.primary, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)) }
        values.forEachIndexed { i, v ->
            if (v == null) drawCircle(p.muted.copy(alpha = 0.35f), 2.5.dp.toPx(), Offset(size.width * i / (n - 1), size.height - 6.dp.toPx()))
            else drawCircle(if (i == selected) p.secondary else p.primary, if (i == selected) 6.dp.toPx() else 3.dp.toPx(), pt(i, v))
        }
    }
}

/** Horizontal ranked bars (app breakdown). */
@Composable
fun HBars(items: List<Triple<String, Float, String>>, color: Color = LocalPalette.current.primary) {
    val p = LocalPalette.current
    val max = (items.maxOfOrNull { it.second } ?: 1f).coerceAtLeast(1f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, v, right) ->
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, color = p.text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(right, color = p.muted, fontSize = 12.sp)
                }
                GlowBar(v / max, color, height = 6.dp)
            }
        }
    }
}
