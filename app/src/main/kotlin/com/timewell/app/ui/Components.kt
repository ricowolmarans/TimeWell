package com.timewell.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun fmtDur(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m >= 60) "%dh %02dm".format(m / 60, m % 60) else "${m}m"
}

@Composable
fun Panel(modifier: Modifier = Modifier, accent: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth()
            .background(p.card, RoundedCornerShape(16.dp))
            .border(BorderStroke(1.dp, accent?.copy(alpha = 0.55f) ?: p.border), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun Label(text: String, color: Color = LocalPalette.current.muted) =
    Text(text.uppercase(), color = color, fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Medium)

@Composable
fun Body(text: String, color: Color = LocalPalette.current.text, size: TextUnit = 14.sp) = Text(text, color = color, fontSize = size)

@Composable
fun Muted(text: String, size: TextUnit = 12.sp) = Text(text, color = LocalPalette.current.muted, fontSize = size)

@Composable
fun Mono(text: String, size: TextUnit = 28.sp, color: Color = LocalPalette.current.text) =
    Text(text, color = color, fontSize = size, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)

@Composable
fun GlowBar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val p = LocalPalette.current
    Canvas(modifier.fillMaxWidth().height(height + 10.dp)) {
        val h = height.toPx(); val y = size.height / 2
        drawLine(p.border, Offset(h / 2, y), Offset(size.width - h / 2, y), strokeWidth = h, cap = StrokeCap.Round)
        val w = (size.width - h) * progress.coerceIn(0f, 1f)
        if (progress > 0f) {
            drawLine(color.copy(alpha = 0.25f), Offset(h / 2, y), Offset(h / 2 + w, y), strokeWidth = h * 2f, cap = StrokeCap.Round)
            drawLine(color, Offset(h / 2, y), Offset(h / 2 + w, y), strokeWidth = h, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun Ring(progress: Float, color: Color, modifier: Modifier = Modifier, stroke: Dp = 14.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val p = LocalPalette.current
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize().padding(stroke)) {
            val w = stroke.toPx()
            drawArc(p.border, -90f, 360f, false, style = Stroke(w, cap = StrokeCap.Round))
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(color.copy(alpha = 0.22f), -90f, sweep, false, style = Stroke(w * 1.9f, cap = StrokeCap.Round))
                drawArc(color, -90f, sweep, false, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).background(if (selected) p.primary.copy(alpha = 0.18f) else Color.Transparent, shape)
            .border(1.dp, if (selected) p.primary else p.border, shape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(text, color = if (!enabled) p.muted.copy(alpha = 0.5f) else if (selected) p.primary else p.muted, fontSize = 13.sp) }
}
