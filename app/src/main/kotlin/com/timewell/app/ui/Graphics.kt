package com.timewell.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun DrawScope.polygon(sides: Int, radius: Float, rotation: Float = -90f): Path {
    val path = Path(); val c = Offset(size.width / 2, size.height / 2)
    for (i in 0 until sides) {
        val a = (rotation + 360f / sides * i) * PI / 180
        val pt = Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close(); return path
}

/** Geometric avatars (no cartoons). [frameId] draws a ring around it. Both are shop cosmetics. */
@Composable
fun Avatar(avatarId: String, frameId: String, size: Dp = 56.dp) {
    val p = LocalPalette.current
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = center
        val ringW = this.size.minDimension * 0.035f
        when (frameId) {
            "frame_double" -> { drawCircle(p.primary, r - ringW, style = Stroke(ringW)); drawCircle(p.secondary, r - ringW * 3.2f, style = Stroke(ringW)) }
            "frame_glow" -> { drawCircle(p.primary.copy(alpha = 0.18f), r - ringW, style = Stroke(ringW * 5)); drawCircle(p.primary, r - ringW * 2.5f, style = Stroke(ringW * 1.3f)) }
            else -> drawCircle(p.primary.copy(alpha = 0.8f), r - ringW, style = Stroke(ringW))
        }
        val inner = r * 0.52f
        when (avatarId) {
            "avatar_triangle" -> drawPath(polygon(3, inner * 1.15f), p.primary, style = Fill)
            "avatar_ring" -> { drawCircle(p.primary, inner, style = Stroke(ringW * 2.2f)); drawCircle(p.secondary, inner * 0.35f) }
            "avatar_grid" -> for (x in -1..1) for (y in -1..1)
                drawCircle(if ((x + y) % 2 == 0) p.primary else p.secondary, ringW * 1.6f, Offset(c.x + x * inner * 0.62f, c.y + y * inner * 0.62f))
            "avatar_bolt" -> {
                val b = Path().apply {
                    moveTo(c.x + inner * 0.2f, c.y - inner); lineTo(c.x - inner * 0.5f, c.y + inner * 0.1f); lineTo(c.x, c.y + inner * 0.1f)
                    lineTo(c.x - inner * 0.2f, c.y + inner); lineTo(c.x + inner * 0.5f, c.y - inner * 0.2f); lineTo(c.x, c.y - inner * 0.2f); close()
                }
                drawPath(b, p.primary)
            }
            "avatar_orbit" -> {
                drawOval(p.secondary, Offset(c.x - inner, c.y - inner * 0.45f), Size(inner * 2, inner * 0.9f), style = Stroke(ringW * 1.4f))
                drawCircle(p.primary, inner * 0.38f)
            }
            else -> { drawPath(polygon(6, inner), p.primary.copy(alpha = 0.25f)); drawPath(polygon(6, inner), p.primary, style = Stroke(ringW * 1.6f)) }
        }
    }
}

/** Collectible badge for an achievement. [styleId] is the shop's badge cosmetic. */
@Composable
fun BadgeIcon(styleId: String, unlocked: Boolean, size: Dp = 52.dp) {
    val p = LocalPalette.current
    val col = if (unlocked) p.success else p.muted.copy(alpha = 0.45f)
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension * 0.42f
        val hex = polygon(6, r)
        if (unlocked && styleId == "badge_glow") drawPath(polygon(6, r * 1.18f), col.copy(alpha = 0.2f))
        if (unlocked && styleId != "badge_outline") drawPath(hex, col.copy(alpha = if (styleId == "badge_solid") 0.9f else 0.35f))
        drawPath(hex, col, style = Stroke(this.size.minDimension * 0.05f))
        if (unlocked) drawCircle(if (styleId == "badge_solid") p.bg else col, r * 0.22f)
    }
}

enum class NavGlyph { HOME, STATS, BADGE, LOCK, SLIDERS }

@Composable
fun NavIcon(glyph: NavGlyph, color: Color, size: Dp = 24.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height; val st = w * 0.09f
        when (glyph) {
            NavGlyph.HOME -> drawPath(Path().apply {
                moveTo(w * 0.1f, h * 0.48f); lineTo(w * 0.5f, h * 0.12f); lineTo(w * 0.9f, h * 0.48f)
                moveTo(w * 0.22f, h * 0.42f); lineTo(w * 0.22f, h * 0.88f); lineTo(w * 0.78f, h * 0.88f); lineTo(w * 0.78f, h * 0.42f)
            }, color, style = Stroke(st, cap = StrokeCap.Round))
            NavGlyph.STATS -> listOf(0.2f to 0.55f, 0.5f to 0.25f, 0.8f to 0.7f).forEach { (x, top) ->
                drawLine(color, Offset(w * x, h * 0.88f), Offset(w * x, h * top), strokeWidth = st * 1.6f, cap = StrokeCap.Round)
            }
            NavGlyph.BADGE -> { drawPath(polygon(6, w * 0.42f), color, style = Stroke(st)); drawCircle(color, w * 0.1f) }
            NavGlyph.LOCK -> {
                drawRoundRect(color, Offset(w * 0.2f, h * 0.45f), Size(w * 0.6f, h * 0.43f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = Stroke(st))
                drawArc(color, 180f, 180f, false, Offset(w * 0.3f, h * 0.12f), Size(w * 0.4f, h * 0.5f), style = Stroke(st, cap = StrokeCap.Round))
            }
            NavGlyph.SLIDERS -> listOf(0.25f to 0.35f, 0.5f to 0.7f, 0.75f to 0.45f).forEach { (y, x) ->
                drawLine(color.copy(alpha = 0.5f), Offset(w * 0.12f, h * y), Offset(w * 0.88f, h * y), strokeWidth = st * 0.8f, cap = StrokeCap.Round)
                drawCircle(color, w * 0.1f, Offset(w * x, h * y))
            }
        }
    }
}
