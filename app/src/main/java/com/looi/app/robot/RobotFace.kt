package com.looi.app.robot

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import com.looi.app.model.EffectStyle
import com.looi.app.model.ExprStyle
import kotlin.math.PI
import kotlin.math.sin

internal val ScreenTop = Color(0xFF0C1729)
internal val ScreenBottom = Color(0xFF04070C)
internal val MouthPink = Color(0xFFFF7FA6)
internal const val EYE_LEFT_X = 134f
internal const val EYE_RIGHT_X = 226f
internal const val EYE_Y = 130f
internal const val FACE_CX = 180f
internal const val FACE_CY = 146f

internal enum class EyeShape { DOME, WIDE, SMALL, HALF, ARC_UP, ARC_DOWN, HEART, STAR }
internal enum class MouthStyle { SMILE, SMALL_SMILE, OPEN_SMILE, BIG_OPEN, FROWN, POUT, OVAL, WAVY, FLAT, SMIRK, FANGS }
internal enum class BrowStyle { NONE, RAISED, ANGRY, SAD, ONE_UP, LOW, DETERMINED }

internal data class FaceSpec(
    val left: EyeShape,
    val right: EyeShape = left,
    val mouth: MouthStyle,
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val blush: Float = 0f,
    val brows: BrowStyle = BrowStyle.NONE,
    val mouthScale: Float = 1f
)

internal fun faceSpec(style: ExprStyle): FaceSpec = when (style) {
    ExprStyle.HAPPY -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.OPEN_SMILE, blush = 0.35f)
    ExprStyle.ANGRY -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.FROWN, blush = 0.25f, brows = BrowStyle.ANGRY, mouthScale = 0.9f)
    ExprStyle.SAD -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.POUT, lookY = 0.9f, brows = BrowStyle.SAD)
    ExprStyle.SURPRISED -> FaceSpec(EyeShape.WIDE, mouth = MouthStyle.OVAL, brows = BrowStyle.RAISED)
    ExprStyle.CURIOUS -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.OVAL, lookX = 0.9f, lookY = -0.3f, brows = BrowStyle.ONE_UP, mouthScale = 0.8f)
    ExprStyle.SCARED -> FaceSpec(EyeShape.WIDE, mouth = MouthStyle.WAVY, brows = BrowStyle.SAD)
    ExprStyle.SLEEPY -> FaceSpec(EyeShape.HALF, mouth = MouthStyle.SMALL_SMILE, lookY = 0.5f)
    ExprStyle.ASLEEP -> FaceSpec(EyeShape.ARC_DOWN, mouth = MouthStyle.SMALL_SMILE, mouthScale = 0.85f)
    ExprStyle.PLAYFUL -> FaceSpec(EyeShape.ARC_UP, mouth = MouthStyle.FANGS, blush = 0.4f)
    ExprStyle.SHY -> FaceSpec(EyeShape.SMALL, mouth = MouthStyle.SMALL_SMILE, lookX = -0.5f, lookY = 0.8f, blush = 1f)
    ExprStyle.LONELY -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.POUT, lookX = -0.6f, lookY = 0.8f, brows = BrowStyle.SAD)
    ExprStyle.EXCITED -> FaceSpec(EyeShape.STAR, mouth = MouthStyle.BIG_OPEN, blush = 0.45f, brows = BrowStyle.RAISED)
    ExprStyle.ATTENTIVE -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.SMILE)
    ExprStyle.EXPLORER -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.OVAL, lookX = 0.9f, lookY = -0.8f, brows = BrowStyle.ONE_UP, mouthScale = 0.8f)
    ExprStyle.CLINGY -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.POUT, lookY = 0.35f, blush = 0.75f, brows = BrowStyle.SAD)
    ExprStyle.SARCASTIC -> FaceSpec(EyeShape.HALF, EyeShape.DOME, mouth = MouthStyle.SMIRK, lookX = 0.6f, brows = BrowStyle.ONE_UP)
    ExprStyle.SUSPICIOUS -> FaceSpec(EyeShape.HALF, mouth = MouthStyle.FLAT, lookX = -0.8f, brows = BrowStyle.LOW)
    ExprStyle.COMPETITIVE -> FaceSpec(EyeShape.DOME, mouth = MouthStyle.SMIRK, lookX = 0.25f, brows = BrowStyle.DETERMINED)
    ExprStyle.AFFECTIONATE -> FaceSpec(EyeShape.HEART, mouth = MouthStyle.SMILE, blush = 0.85f)
    ExprStyle.MISCHIEVOUS -> FaceSpec(EyeShape.ARC_UP, EyeShape.DOME, mouth = MouthStyle.FANGS, blush = 0.35f, brows = BrowStyle.ONE_UP)
}

internal fun DrawScope.drawFace(
    spec: FaceSpec,
    eye: Color,
    eyeBase: Color,
    accent: Color,
    phase: Float,
    blink: Float,
    effect: EffectStyle = EffectStyle.NONE,
    mouthOpen: Float = -1f,
    lookOverride: Offset? = null,
    winkLeft: Boolean = false,
    winkRight: Boolean = false,
    dizzy: Boolean = false
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(eye.copy(alpha = 0.16f), eye.copy(alpha = 0.05f), Color.Transparent),
            center = Offset(FACE_CX, FACE_CY),
            radius = 136f
        ),
        radius = 136f,
        center = Offset(FACE_CX, FACE_CY)
    )
    if (spec.blush > 0f) {
        drawBlush(102f, 172f, spec.blush)
        drawBlush(258f, 172f, spec.blush)
    }
    val lx = lookOverride?.x ?: spec.lookX
    val ly = lookOverride?.y ?: spec.lookY
    if (dizzy) {
        drawDizzyEye(EYE_LEFT_X, EYE_Y, eye, phase)
        drawDizzyEye(EYE_RIGHT_X, EYE_Y, eye, phase)
    } else {
        drawLooiEye(spec.left, EYE_LEFT_X, EYE_Y, lx, ly, eye, eyeBase, accent, phase, blink, winkLeft)
        drawLooiEye(spec.right, EYE_RIGHT_X, EYE_Y, lx, ly, eye, eyeBase, accent, phase, blink, winkRight)
    }
    drawBrows(spec.brows, eye)
    if (mouthOpen >= 0f) drawOpenMouth(mouthOpen, eye, eyeBase)
    else drawMouth(spec.mouth, spec.mouthScale, eye, eyeBase)
    if (effect == EffectStyle.TEAR) drawTears(phase)
}

private fun DrawScope.drawBlush(x: Float, y: Float, strength: Float) {
    val a = strength.coerceIn(0f, 1f)
    val c = Color(0xFFFF6E9C)
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(c.copy(alpha = 0.46f * a), c.copy(alpha = 0.20f * a), Color.Transparent),
            center = Offset(x, y),
            radius = 36f
        ),
        topLeft = Offset(x - 34f, y - 18f),
        size = Size(68f, 36f)
    )
    drawOval(
        color = c.copy(alpha = 0.34f * a),
        topLeft = Offset(x - 17f, y - 6f),
        size = Size(34f, 12f)
    )
}

private fun DrawScope.drawLooiEye(
    shape: EyeShape,
    cx: Float,
    cy: Float,
    lookX: Float,
    lookY: Float,
    eye: Color,
    eyeBase: Color,
    accent: Color,
    phase: Float,
    blink: Float,
    forcedClosed: Boolean = false
) {
    val lx = cx + lookX * 7f
    val ly = cy + lookY * 6f
    val canBlink = shape == EyeShape.DOME || shape == EyeShape.WIDE || shape == EyeShape.SMALL ||
        shape == EyeShape.HALF || shape == EyeShape.HEART || shape == EyeShape.STAR
    if (forcedClosed || (canBlink && blink > 0.55f)) {
        drawClosedLine(lx, ly, 44f, eye)
        return
    }
    when (shape) {
        EyeShape.DOME -> drawDomeEye(lx, ly, 52f, 62f, eye, eyeBase, accent)
        EyeShape.WIDE -> drawDomeEye(lx, ly, 58f, 74f, eye, eyeBase, accent)
        EyeShape.SMALL -> drawDomeEye(lx, ly, 30f, 34f, eye, eyeBase, accent)
        EyeShape.HALF -> drawHalfEye(lx, ly, 52f, 62f, eye, eyeBase, accent)
        EyeShape.ARC_UP -> drawHappyArc(lx, ly, eye)
        EyeShape.ARC_DOWN -> drawSleepArc(lx, ly, eye)
        EyeShape.HEART -> drawHeartEye(lx, ly, eye, eyeBase, accent, phase)
        EyeShape.STAR -> drawStarEye(lx, ly, eye, eyeBase, accent, phase)
    }
}

private fun DrawScope.drawPill(center: Offset, w: Float, h: Float, color: Color, alpha: Float) {
    drawRoundRect(
        color = color,
        alpha = alpha,
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f)
    )
}

private fun DrawScope.drawDomeEye(cx: Float, cy: Float, w: Float, h: Float, eye: Color, eyeBase: Color, accent: Color) {
    val top = cy - h / 2f
    drawPill(Offset(cx, cy + 2f), w + 20f, h + 20f, eye, 0.07f)
    drawPill(Offset(cx, cy + 2f), w + 10f, h + 10f, eye, 0.12f)
    drawRoundRect(
        brush = Brush.verticalGradient(colors = listOf(eye, eyeBase), startY = top, endY = top + h),
        topLeft = Offset(cx - w / 2f, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f)
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.34f), Color.Transparent),
            startY = top + h * 0.08f,
            endY = top + h * 0.52f
        ),
        topLeft = Offset(cx - w * 0.30f, top + h * 0.09f),
        size = Size(w * 0.60f, h * 0.44f),
        cornerRadius = CornerRadius(w * 0.30f, w * 0.30f)
    )
    drawOval(
        color = Color.White.copy(alpha = 0.92f),
        topLeft = Offset(cx - w * 0.29f, top + h * 0.13f),
        size = Size(w * 0.36f, h * 0.26f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.45f),
        radius = w * 0.07f,
        center = Offset(cx + w * 0.17f, top + h * 0.42f)
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.32f),
        topLeft = Offset(cx - w / 2f, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f),
        style = Stroke(width = 1.6f)
    )
}

private fun DrawScope.drawHalfEye(cx: Float, cy: Float, w: Float, h: Float, eye: Color, eyeBase: Color, accent: Color) {
    clipRect(left = cx - w, top = cy - h * 0.08f, right = cx + w, bottom = cy + h) {
        drawDomeEye(cx, cy, w, h, eye, eyeBase, accent)
    }
    val lidY = cy - h * 0.08f
    val lid = Path().apply {
        moveTo(cx - w * 0.54f, lidY - 2f)
        quadraticBezierTo(cx, lidY + 12f, cx + w * 0.54f, lidY - 2f)
    }
    drawPath(lid, color = eyeBase.copy(alpha = 0.9f), style = Stroke(width = 9f, cap = StrokeCap.Round))
    drawPath(lid, color = eye.copy(alpha = 0.95f), style = Stroke(width = 6f, cap = StrokeCap.Round))
}

private fun DrawScope.drawClosedLine(cx: Float, cy: Float, w: Float, eye: Color) {
    val p = Path().apply {
        moveTo(cx - w / 2f, cy + 2f)
        quadraticBezierTo(cx, cy + 15f, cx + w / 2f, cy + 2f)
    }
    drawPath(p, color = eye.copy(alpha = 0.22f), style = Stroke(width = 16f, cap = StrokeCap.Round))
    drawPath(p, color = eye.copy(alpha = 0.25f), style = Stroke(width = 14f, cap = StrokeCap.Round))
    drawPath(p, color = eye.copy(alpha = 0.96f), style = Stroke(width = 8.5f, cap = StrokeCap.Round))
}

private fun DrawScope.drawHappyArc(cx: Float, cy: Float, eye: Color) {
    val p = Path().apply {
        moveTo(cx - 25f, cy + 13f)
        quadraticBezierTo(cx, cy - 31f, cx + 25f, cy + 13f)
    }
    drawPath(p, color = eye.copy(alpha = 0.22f), style = Stroke(width = 20f, cap = StrokeCap.Round))
    drawPath(p, color = eye, style = Stroke(width = 10.5f, cap = StrokeCap.Round))
    drawPath(p, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
}

private fun DrawScope.drawSleepArc(cx: Float, cy: Float, eye: Color) {
    val p = Path().apply {
        moveTo(cx - 23f, cy - 3f)
        quadraticBezierTo(cx, cy + 18f, cx + 23f, cy - 3f)
    }
    drawPath(p, color = eye.copy(alpha = 0.22f), style = Stroke(width = 18f, cap = StrokeCap.Round))
    drawPath(p, color = eye, style = Stroke(width = 9.5f, cap = StrokeCap.Round))
    drawPath(p, color = Color.White.copy(alpha = 0.30f), style = Stroke(width = 3f, cap = StrokeCap.Round))
}

private fun DrawScope.drawHeartEye(cx: Float, cy: Float, eye: Color, eyeBase: Color, accent: Color, phase: Float) {
    val pulse = 1f + 0.06f * sin(phase * 2f * PI.toFloat())
    val r = 26f * pulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(eye.copy(alpha = 0.24f), Color.Transparent),
            center = Offset(cx, cy),
            radius = r * 2f
        ),
        radius = r * 2f,
        center = Offset(cx, cy)
    )
    val p = heartPath(cx, cy + 1f, r)
    drawPath(
        path = p,
        brush = Brush.verticalGradient(
            colors = listOf(eye, Color(0xFFFF5A90), eyeBase),
            startY = cy - r,
            endY = cy + r
        )
    )
    drawPath(p, color = accent.copy(alpha = 0.5f), style = Stroke(width = 1.6f))
    drawOval(
        color = Color.White.copy(alpha = 0.85f),
        topLeft = Offset(cx - r * 0.52f, cy - r * 0.45f),
        size = Size(r * 0.44f, r * 0.28f)
    )
}

private fun DrawScope.drawStarEye(cx: Float, cy: Float, eye: Color, eyeBase: Color, accent: Color, phase: Float) {
    val tw = 0.92f + 0.10f * sin(phase * 2f * PI.toFloat())
    val r = 34f * tw
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(eye.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(cx, cy),
            radius = r * 1.9f
        ),
        radius = r * 1.9f,
        center = Offset(cx, cy)
    )
    val p = sparklePath(cx, cy, r)
    drawPath(
        path = p,
        brush = Brush.verticalGradient(
            colors = listOf(Color.White, eye, eyeBase),
            startY = cy - r,
            endY = cy + r
        )
    )
    drawPath(p, color = accent.copy(alpha = 0.55f), style = Stroke(width = 1.5f))
    drawCircle(color = Color.White.copy(alpha = 0.92f), radius = 4f, center = Offset(cx - 3f, cy - 4f))
}

private fun DrawScope.drawBrows(style: BrowStyle, eye: Color) {
    if (style == BrowStyle.NONE) return
    val c = eye.copy(alpha = 0.95f)
    val baseY = EYE_Y - 46f
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(c.copy(alpha = 0.20f), Offset(x1, y1), Offset(x2, y2), strokeWidth = 15f, cap = StrokeCap.Round)
        drawLine(c, Offset(x1, y1), Offset(x2, y2), strokeWidth = 7f, cap = StrokeCap.Round)
    }
    fun arcBrow(cx: Float, y: Float, lift: Float) {
        val p = Path().apply {
            moveTo(cx - 21f, y)
            quadraticBezierTo(cx, y - lift, cx + 21f, y)
        }
        drawPath(p, color = c.copy(alpha = 0.20f), style = Stroke(width = 15f, cap = StrokeCap.Round))
        drawPath(p, color = c, style = Stroke(width = 7f, cap = StrokeCap.Round))
    }
    when (style) {
        BrowStyle.RAISED -> {
            arcBrow(EYE_LEFT_X, baseY - 2f, 16f)
            arcBrow(EYE_RIGHT_X, baseY - 2f, 16f)
        }
        BrowStyle.ANGRY -> {
            line(EYE_LEFT_X - 25f, baseY - 2f, EYE_LEFT_X + 17f, baseY + 18f)
            line(EYE_RIGHT_X + 25f, baseY - 2f, EYE_RIGHT_X - 17f, baseY + 18f)
        }
        BrowStyle.SAD -> {
            line(EYE_LEFT_X - 23f, baseY + 17f, EYE_LEFT_X + 18f, baseY + 2f)
            line(EYE_RIGHT_X + 23f, baseY + 17f, EYE_RIGHT_X - 18f, baseY + 2f)
        }
        BrowStyle.ONE_UP -> {
            arcBrow(EYE_LEFT_X, baseY + 2f, 18f)
            line(EYE_RIGHT_X - 20f, baseY + 9f, EYE_RIGHT_X + 20f, baseY + 9f)
        }
        BrowStyle.LOW -> {
            line(EYE_LEFT_X - 25f, baseY + 17f, EYE_LEFT_X + 17f, baseY + 12f)
            line(EYE_RIGHT_X + 25f, baseY + 17f, EYE_RIGHT_X - 17f, baseY + 12f)
        }
        BrowStyle.DETERMINED -> {
            line(EYE_LEFT_X - 23f, baseY + 4f, EYE_LEFT_X + 16f, baseY + 15f)
            line(EYE_RIGHT_X + 23f, baseY + 4f, EYE_RIGHT_X - 16f, baseY + 15f)
        }
        BrowStyle.NONE -> Unit
    }
}

private fun DrawScope.strokeMouth(path: Path, eye: Color, width: Float) {
    drawPath(path, color = eye.copy(alpha = 0.20f), style = Stroke(width = width + 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, color = eye, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, color = Color.White.copy(alpha = 0.30f), style = Stroke(width = width * 0.32f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.filledMouth(path: Path, eye: Color, eyeBase: Color, tongue: Boolean) {
    drawPath(path, color = eye.copy(alpha = 0.20f), style = Stroke(width = 13f, join = StrokeJoin.Round))
    drawPath(
        path = path,
        brush = Brush.verticalGradient(colors = listOf(eye, eyeBase), startY = 160f, endY = 204f)
    )
    drawPath(path, color = eye.copy(alpha = 0.92f), style = Stroke(width = 4.5f, join = StrokeJoin.Round, cap = StrokeCap.Round))
    if (tongue) {
        clipPath(path) {
            drawOval(color = MouthPink, topLeft = Offset(159f, 169f), size = Size(42f, 44f))
            drawOval(color = Color.White.copy(alpha = 0.35f), topLeft = Offset(168f, 176f), size = Size(12f, 5f))
        }
    }
}

private fun DrawScope.drawMouth(style: MouthStyle, scale: Float, eye: Color, eyeBase: Color) {
    val m = scale
    when (style) {
        MouthStyle.SMILE -> {
            val p = Path().apply {
                moveTo(180f - 26f * m, 167f)
                quadraticBezierTo(180f, 167f + 29f * m, 180f + 26f * m, 167f)
            }
            strokeMouth(p, eye, 8f)
        }
        MouthStyle.SMALL_SMILE -> {
            val p = Path().apply {
                moveTo(180f - 17f * m, 171f)
                quadraticBezierTo(180f, 171f + 20f * m, 180f + 17f * m, 171f)
            }
            strokeMouth(p, eye, 7.5f)
        }
        MouthStyle.POUT -> {
            val p = Path().apply {
                moveTo(180f - 15f * m, 185f)
                quadraticBezierTo(180f, 185f - 18f * m, 180f + 15f * m, 185f)
            }
            strokeMouth(p, eye, 7.5f)
        }
        MouthStyle.FROWN -> {
            val p = Path().apply {
                moveTo(180f - 24f * m, 187f)
                quadraticBezierTo(180f, 187f - 30f * m, 180f + 24f * m, 187f)
            }
            strokeMouth(p, eye, 8f)
        }
        MouthStyle.FLAT -> {
            val p = Path().apply {
                moveTo(180f - 20f * m, 177f)
                quadraticBezierTo(180f, 180f, 180f + 20f * m, 177f)
            }
            strokeMouth(p, eye, 8f)
        }
        MouthStyle.WAVY -> {
            val p = Path().apply {
                moveTo(180f - 27f * m, 176f)
                quadraticBezierTo(180f - 18f * m, 163f, 180f - 8f * m, 176f)
                quadraticBezierTo(180f + 2f * m, 189f, 180f + 12f * m, 176f)
                quadraticBezierTo(180f + 19f * m, 167f, 180f + 27f * m, 176f)
            }
            strokeMouth(p, eye, 7.5f)
        }
        MouthStyle.SMIRK -> {
            val p = Path().apply {
                moveTo(180f - 19f * m, 175f)
                quadraticBezierTo(180f + 7f * m, 196f, 180f + 25f * m, 170f)
                quadraticBezierTo(180f + 29f * m, 166f, 180f + 30f * m, 160f)
            }
            strokeMouth(p, eye, 8.5f)
        }
        MouthStyle.OVAL -> {
            val w = 27f * m
            val h = 34f * m
            val top = 164f
            drawOval(
                color = eye.copy(alpha = 0.20f),
                topLeft = Offset(180f - w / 2f, top),
                size = Size(w, h),
                style = Stroke(width = 12f)
            )
            drawOval(
                brush = Brush.verticalGradient(listOf(eye, eyeBase), startY = top, endY = top + h),
                topLeft = Offset(180f - w / 2f, top),
                size = Size(w, h)
            )
            drawOval(
                color = eye.copy(alpha = 0.9f),
                topLeft = Offset(180f - w / 2f, top),
                size = Size(w, h),
                style = Stroke(width = 4.5f)
            )
            drawOval(
                color = Color.White.copy(alpha = 0.6f),
                topLeft = Offset(180f - w * 0.22f, top + h * 0.16f),
                size = Size(w * 0.30f, h * 0.16f)
            )
        }
        MouthStyle.OPEN_SMILE -> {
            val p = Path().apply {
                moveTo(180f - 27f * m, 166f)
                quadraticBezierTo(180f, 166f + 42f * m, 180f + 27f * m, 166f)
                close()
            }
            filledMouth(p, eye, eyeBase, tongue = true)
        }
        MouthStyle.BIG_OPEN -> {
            val p = Path().apply {
                moveTo(180f - 32f * m, 164f)
                quadraticBezierTo(180f, 164f + 56f * m, 180f + 32f * m, 164f)
                close()
            }
            filledMouth(p, eye, eyeBase, tongue = true)
        }
        MouthStyle.FANGS -> {
            val p = Path().apply {
                moveTo(180f - 28f * m, 166f)
                quadraticBezierTo(180f, 166f + 38f * m, 180f + 28f * m, 166f)
                close()
            }
            filledMouth(p, eye, eyeBase, tongue = false)
            val fang = Color(0xFFF2FBFF)
            val lf = Path().apply {
                moveTo(180f - 21f * m, 168f)
                lineTo(180f - 11f * m, 168f)
                lineTo(180f - 16.5f * m, 181f)
                close()
            }
            val rf = Path().apply {
                moveTo(180f + 21f * m, 168f)
                lineTo(180f + 11f * m, 168f)
                lineTo(180f + 16.5f * m, 181f)
                close()
            }
            drawPath(lf, color = fang)
            drawPath(rf, color = fang)
        }
    }
}

private fun DrawScope.drawTears(phase: Float) {
    val cxList = listOf(EYE_LEFT_X, EYE_RIGHT_X)
    cxList.forEachIndexed { i, cx ->
        val local = (phase + i * 0.35f) % 1f
        val y = 152f + local * 50f
        val alpha = (sin(local * PI.toFloat()).coerceAtLeast(0f) * 0.95f).toFloat()
        val p = dropPath(cx, y, 8f)
        drawPath(p, color = Color(0xFF9BE8FF).copy(alpha = alpha * 0.25f), style = Stroke(width = 9f))
        drawPath(p, color = Color(0xFFB8F1FF), alpha = alpha)
        drawCircle(color = Color.White, alpha = alpha * 0.8f, radius = 2.2f, center = Offset(cx - 2.5f, y - 1f))
    }
}

internal fun heartPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy + r * 0.80f)
    cubicTo(cx - r * 1.15f, cy + r * 0.05f, cx - r * 0.72f, cy - r * 0.95f, cx, cy - r * 0.32f)
    cubicTo(cx + r * 0.72f, cy - r * 0.95f, cx + r * 1.15f, cy + r * 0.05f, cx, cy + r * 0.80f)
    close()
}

internal fun sparklePath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    val k = r * 0.12f
    moveTo(cx, cy - r)
    quadraticBezierTo(cx + k, cy - k, cx + r, cy)
    quadraticBezierTo(cx + k, cy + k, cx, cy + r)
    quadraticBezierTo(cx - k, cy + k, cx - r, cy)
    quadraticBezierTo(cx - k, cy - k, cx, cy - r)
    close()
}

internal fun dropPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy - r * 1.7f)
    cubicTo(cx + r * 0.9f, cy - r * 0.4f, cx + r, cy + r * 0.2f, cx, cy + r)
    cubicTo(cx - r, cy + r * 0.2f, cx - r * 0.9f, cy - r * 0.4f, cx, cy - r * 1.7f)
    close()
}


private fun DrawScope.drawOpenMouth(open: Float, eye: Color, eyeBase: Color) {
    val o = open.coerceIn(0f, 1f)
    val w = 30f + 12f * o
    val h = 6f + 38f * o
    val top = 168f
    val p = Path().apply {
        moveTo(180f - w, top)
        quadraticBezierTo(180f, top + 8f, 180f + w, top)
        quadraticBezierTo(180f, top + h * 1.35f, 180f - w, top)
        close()
    }
    drawPath(p, color = Color(0xFF081018), alpha = 0.85f)
    drawPath(p, brush = Brush.verticalGradient(listOf(eye, eyeBase), startY = top, endY = top + h), alpha = 0.95f)
    drawPath(p, color = eye, style = Stroke(width = 3.5f, join = StrokeJoin.Round))
    if (o > 0.35f) drawOval(color = MouthPink, topLeft = Offset(166f, top + h * 0.42f), size = Size(28f, h * 0.42f), alpha = 0.9f)
}

private fun DrawScope.drawDizzyEye(cx: Float, cy: Float, eye: Color, phase: Float) {
    val turns = 2.4f
    val p = Path()
    val steps = 48
    val rot = phase * 2f * PI.toFloat()
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val r = 5f + 24f * t
        val a = rot + t * turns * 2f * PI.toFloat()
        val x = cx + r * kotlin.math.cos(a).toFloat()
        val y = cy + r * kotlin.math.sin(a).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    drawPath(p, color = eye.copy(alpha = 0.22f), style = Stroke(width = 11f, cap = StrokeCap.Round))
    drawPath(p, color = eye, style = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
