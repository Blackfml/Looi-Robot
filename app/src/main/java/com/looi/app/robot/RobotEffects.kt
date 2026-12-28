package com.looi.app.robot

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.looi.app.model.EffectStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val paintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    isSubpixelText = true
}

private val typefaceBold: android.graphics.Typeface =
    android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)

private val typefaceNormal: android.graphics.Typeface =
    android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)

internal fun DrawScope.drawPaintText(
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    bold: Boolean = true,
    align: Paint.Align = Paint.Align.CENTER,
    letterSpacing: Float = 0f,
    alpha: Float = 1f
) {
    paintTextPaint.color = color.toArgb()
    paintTextPaint.textSize = size
    paintTextPaint.textAlign = align
    paintTextPaint.typeface = if (bold) typefaceBold else typefaceNormal
    paintTextPaint.letterSpacing = letterSpacing
    paintTextPaint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paintTextPaint)
}

internal fun DrawScope.drawEffects(effect: EffectStyle, accent: Color, phase: Float) {
    when (effect) {
        EffectStyle.HEARTS -> drawHearts(phase)
        EffectStyle.SPARKLES -> drawSparkles(phase)
        EffectStyle.ZZZ -> drawZzz(accent, phase)
        EffectStyle.QUESTION -> drawQuestion(accent, phase)
        EffectStyle.ALERT -> drawAlert(phase)
        EffectStyle.SWEAT -> drawSweat(phase)
        EffectStyle.ANGER -> drawAnger(phase)
        EffectStyle.NOTE -> drawNotes(accent, phase)
        EffectStyle.THOUGHT -> drawThought(accent, phase)
        EffectStyle.BOLT -> drawBolt(phase)
        EffectStyle.TEAR, EffectStyle.NONE -> Unit
    }
}

private fun DrawScope.drawHearts(phase: Float) {
    val cols = listOf(Triple(46f, 98f, 13f), Triple(314f, 88f, 15f), Triple(76f, 62f, 9f))
    cols.forEachIndexed { i, (bx, by, r) ->
        val local = (phase + i * 0.37f) % 1f
        val y = by - local * 64f
        val alpha = (sin(local * PI.toFloat()).coerceAtLeast(0f) * 0.95f).toFloat()
        val sway = sin((local * 2f + i) * PI.toFloat()) * 6f
        val size = r * (0.75f + 0.35f * local)
        val x = bx + sway
        val p = heartPath(x, y, size)
        drawPath(p, color = Color(0xFFFF5C8F).copy(alpha = (alpha * 0.22f).toFloat()), style = Stroke(width = 8f))
        drawPath(
            path = p,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFA3C3), Color(0xFFFF5C8F)),
                startY = y - size,
                endY = y + size
            ),
            alpha = alpha
        )
        drawCircle(
            color = Color.White,
            alpha = alpha * 0.7f,
            radius = size * 0.16f,
            center = Offset(x - size * 0.3f, y - size * 0.25f)
        )
    }
}

private fun DrawScope.drawSparkles(phase: Float) {
    val items = listOf(
        Triple(42f, 62f, 12f),
        Triple(318f, 52f, 14f),
        Triple(334f, 134f, 9f),
        Triple(26f, 142f, 9f),
        Triple(94f, 22f, 8f),
        Triple(286f, 18f, 10f)
    )
    val palette = listOf(Color(0xFFFFD45E), Color(0xFF6FF4FF), Color(0xFFFF8FB5), Color.White, Color(0xFFFFD45E), Color(0xFF6FF4FF))
    items.forEachIndexed { i, (x, y, r) ->
        val local = (phase * 2f + i * 0.23f) % 1f
        val tw = abs(sin(local * PI.toFloat()))
        val size = r * (0.55f + 0.6f * tw)
        val alpha = 0.3f + 0.7f * tw
        val c = palette[i % palette.size]
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c.copy(alpha = 0.35f * alpha), Color.Transparent),
                center = Offset(x, y),
                radius = size * 2.1f
            ),
            radius = size * 2.1f,
            center = Offset(x, y)
        )
        drawPath(sparklePath(x, y, size), color = c, alpha = alpha)
        drawCircle(color = Color.White, alpha = alpha * 0.85f, radius = size * 0.16f, center = Offset(x, y))
    }
}

private fun DrawScope.drawZzz(accent: Color, phase: Float) {
    for (i in 0..2) {
        val local = (phase + i / 3f) % 1f
        val x = 286f + local * 44f + i * 4f
        val y = 94f - local * 58f
        val size = 17f + local * 13f + i * 2f
        val alpha = (sin(local * PI.toFloat()).coerceAtLeast(0f) * 0.95f).toFloat()
        rotate(degrees = -8f + local * 14f, pivot = Offset(x, y - size * 0.4f)) {
            drawPaintText("Z", x, y, size, accent, bold = true, alpha = alpha)
        }
    }
}

private fun DrawScope.drawQuestion(accent: Color, phase: Float) {
    val bob = sin(phase * 2f * PI.toFloat()) * 6f
    val x = 310f
    val y = 78f + bob
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(x, y - 14f),
            radius = 44f
        ),
        radius = 44f,
        center = Offset(x, y - 14f)
    )
    rotate(degrees = -12f + bob, pivot = Offset(x, y - 14f)) {
        drawPaintText("?", x, y, 52f, accent, bold = true, alpha = 0.98f)
    }
}

private fun DrawScope.drawAlert(phase: Float) {
    val bounce = abs(sin(phase * 2f * PI.toFloat())) * 9f
    val x = 312f
    val y = 84f - bounce
    val c = Color(0xFFFFD45E)
    rotate(degrees = -10f, pivot = Offset(x, y - 18f)) {
        drawPaintText("!", x, y, 56f, c, bold = true, alpha = 0.98f)
    }
    drawCircle(color = c.copy(alpha = 0.22f), radius = 3f, center = Offset(338f, 52f))
    drawCircle(color = c.copy(alpha = 0.18f), radius = 2f, center = Offset(286f, 40f))
    drawCircle(color = c.copy(alpha = 0.28f), radius = 2.6f, center = Offset(332f, 32f))
}

private fun DrawScope.drawSweat(phase: Float) {
    val drops = listOf(Triple(318f, 86f, 8f), Triple(40f, 96f, 6f))
    drops.forEachIndexed { i, (x, baseY, r) ->
        val local = (phase + i * 0.45f) % 1f
        val y = baseY + local * 48f
        val alpha = (sin(local * PI.toFloat()).coerceAtLeast(0f) * 0.95f).toFloat()
        val p = dropPath(x, y, r)
        drawPath(p, color = Color(0xFF9BE8FF).copy(alpha = (alpha * 0.25f).toFloat()), style = Stroke(width = 8f))
        drawPath(p, color = Color(0xFF8FE6FF), alpha = alpha)
        drawCircle(color = Color.White, alpha = alpha * 0.75f, radius = r * 0.24f, center = Offset(x - r * 0.3f, y))
    }
}

private fun DrawScope.drawAnger(phase: Float) {
    val cx = 304f
    val cy = 66f
    val pulse = 1f + 0.10f * sin(phase * 2f * PI.toFloat())
    val s = 15f * pulse
    val red = Color(0xFFFF5F6D)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(red.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(cx, cy),
            radius = 34f
        ),
        radius = 34f,
        center = Offset(cx, cy)
    )
    for (q in 0..3) {
        rotate(degrees = q * 90f, pivot = Offset(cx, cy)) {
            val p = Path().apply {
                moveTo(cx + s * 0.25f, cy - s)
                quadraticBezierTo(cx + s * 0.55f, cy - s * 0.55f, cx + s, cy - s * 0.25f)
            }
            drawPath(p, color = red.copy(alpha = 0.25f), style = Stroke(width = 12f, cap = StrokeCap.Round))
            drawPath(p, color = red, style = Stroke(width = 6.5f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawNotes(accent: Color, phase: Float) {
    val items = listOf(Triple(288f, 98f, 1f), Triple(324f, 86f, 0.78f))
    items.forEachIndexed { i, (bx, by, sc) ->
        val local = (phase + i * 0.5f) % 1f
        val x = bx + sin(local * 2f * PI.toFloat()) * 8f
        val y = by - local * 46f
        val alpha = (sin(local * PI.toFloat()).coerceAtLeast(0f) * 0.95f).toFloat()
        drawNoteGlyph(x, y, 20f * sc, accent, alpha)
    }
}

private fun DrawScope.drawNoteGlyph(x: Float, y: Float, s: Float, color: Color, alpha: Float) {
    drawOval(
        color = color,
        alpha = alpha * 0.22f,
        topLeft = Offset(x - s * 0.62f, y - s * 0.46f),
        size = Size(s * 1.24f, s * 0.92f),
        style = Stroke(width = 7f)
    )
    rotate(degrees = -20f, pivot = Offset(x, y)) {
        drawOval(color = color, alpha = alpha, topLeft = Offset(x - s * 0.42f, y - s * 0.28f), size = Size(s * 0.84f, s * 0.56f))
    }
    drawLine(
        color = color,
        alpha = alpha,
        start = Offset(x + s * 0.34f, y - s * 0.05f),
        end = Offset(x + s * 0.34f, y - s * 1.5f),
        strokeWidth = s * 0.14f,
        cap = StrokeCap.Round
    )
    val flag = Path().apply {
        moveTo(x + s * 0.34f, y - s * 1.5f)
        quadraticBezierTo(x + s * 1.05f, y - s * 1.25f, x + s * 0.82f, y - s * 0.7f)
    }
    drawPath(flag, color = color, alpha = alpha, style = Stroke(width = s * 0.14f, cap = StrokeCap.Round))
}

private val thoughtCloudBase: Path by lazy {
    val circles = listOf(Triple(44f, 42f, 15f), Triple(64f, 34f, 19f), Triple(86f, 44f, 14f), Triple(64f, 52f, 17f))
    var cloud = Path().apply {
        val (x, y, r) = circles[0]
        addOval(Rect(Offset(x - r, y - r), Size(r * 2f, r * 2f)))
    }
    for (i in 1 until circles.size) {
        val (x, y, r) = circles[i]
        val other = Path().apply { addOval(Rect(Offset(x - r, y - r), Size(r * 2f, r * 2f))) }
        val merged = Path()
        merged.op(cloud, other, PathOperation.Union)
        cloud = merged
    }
    cloud
}

private fun DrawScope.drawThought(accent: Color, phase: Float) {
    val oy = sin(phase * 2f * PI.toFloat()) * 4f
    withTransform({ translate(left = 0f, top = oy) }) {
        drawPath(thoughtCloudBase, color = Color(0xFF0F1624), alpha = 0.94f)
        drawPath(thoughtCloudBase, color = accent.copy(alpha = 0.80f), style = Stroke(width = 3f))
        drawCircle(color = Color(0xFF0F1624), radius = 5f, center = Offset(102f, 60f))
        drawCircle(color = accent.copy(alpha = 0.80f), radius = 5f, center = Offset(102f, 60f), style = Stroke(width = 2.5f))
        drawCircle(color = Color(0xFF0F1624), radius = 3.2f, center = Offset(112f, 72f))
        drawCircle(color = accent.copy(alpha = 0.70f), radius = 3.2f, center = Offset(112f, 72f), style = Stroke(width = 2f))
        for (i in 0..2) {
            val glow = 0.35f + 0.65f * (0.5f + 0.5f * sin((phase * 1.5f - i * 0.16f) * 2f * PI.toFloat()))
            drawCircle(color = accent, alpha = glow, radius = 3.6f, center = Offset(54f + i * 13f, 44f))
        }
    }
}

private fun DrawScope.drawBolt(phase: Float) {
    val sway = sin(phase * 2f * PI.toFloat()) * 4f
    val x = 304f
    val y = 68f + sway
    val p = Path().apply {
        moveTo(x + 6f, y - 34f)
        lineTo(x - 14f, y + 2f)
        lineTo(x, y + 2f)
        lineTo(x - 8f, y + 34f)
        lineTo(x + 18f, y - 6f)
        lineTo(x + 4f, y - 6f)
        close()
    }
    drawPath(p, color = Color(0xFFFFD45E).copy(alpha = 0.24f), style = Stroke(width = 12f))
    drawPath(
        path = p,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFFE38A), Color(0xFFFFB347)),
            startY = y - 34f,
            endY = y + 34f
        )
    )
    drawPath(p, color = Color.White.copy(alpha = 0.55f), style = Stroke(width = 1.5f))
}
