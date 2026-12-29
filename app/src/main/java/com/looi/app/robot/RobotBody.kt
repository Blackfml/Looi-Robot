package com.looi.app.robot

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.looi.app.model.EffectStyle
import com.looi.app.model.MotionSpec
import kotlin.math.PI
import kotlin.math.sin

internal fun DrawScope.drawRobotScene(
    spec: FaceSpec,
    accent: Color,
    eye: Color,
    eyeBase: Color,
    effect: EffectStyle,
    phase: Float,
    blink: Float,
    tiltDeg: Float,
    lower: Float,
    motion: MotionSpec,
    mouthOpen: Float = -1f,
    lookOverride: Offset? = null,
    winkLeft: Boolean = false,
    winkRight: Boolean = false,
    dizzy: Boolean = false
) {
    val twoPi = (2.0 * PI).toFloat()
    val bob = sin(phase * twoPi) * motion.bobUnits
    val rock = sin(phase * twoPi) * motion.rockDeg
    val shake = if (motion.shakeUnits > 0f) sin(phase * twoPi * 3f) * motion.shakeUnits else 0f

    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.09f), Color.Transparent),
            center = Offset(180f, 350f),
            radius = 144f
        ),
        topLeft = Offset(36f, 330f),
        size = Size(288f, 42f)
    )
    drawOval(color = Color.Black.copy(alpha = 0.55f), topLeft = Offset(64f, 334f), size = Size(232f, 24f))

    withTransform({
        rotate(degrees = rock + tiltDeg * 0.35f, pivot = Offset(180f, 342f))
        translate(left = shake, top = -bob + lower)
    }) {
        drawNeck(accent)
        drawWheels(accent, phase)
        drawBase(accent, phase)
        withTransform({
            rotate(degrees = tiltDeg, pivot = Offset(180f, 228f))
        }) {
            drawHead(accent, eye, eyeBase, spec, phase, blink, effect, mouthOpen, lookOverride, winkLeft, winkRight, dizzy)
        }
    }

    drawEffects(effect, accent, phase)
}

private fun DrawScope.drawNeck(accent: Color) {
    val left = 144f
    val top = 194f
    val w = 72f
    val h = 72f
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF080B0F), Color(0xFF1E242E), Color(0xFF333C48), Color(0xFF1A2029), Color(0xFF090C10)),
            startX = left,
            endX = left + w
        ),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(16f)
    )
    for (y in listOf(238f, 248f)) {
        drawLine(
            color = Color.Black.copy(alpha = 0.50f),
            start = Offset(left + 8f, y),
            end = Offset(left + w - 8f, y),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.07f),
            start = Offset(left + 8f, y + 3f),
            end = Offset(left + w - 8f, y + 3f),
            strokeWidth = 1.5f,
            cap = StrokeCap.Round
        )
    }
    drawRoundRect(color = accent.copy(alpha = 0.16f), topLeft = Offset(left + 2f, 225f), size = Size(w - 4f, 10f), cornerRadius = CornerRadius(5f))
    drawRoundRect(color = accent.copy(alpha = 0.80f), topLeft = Offset(left + 6f, 228f), size = Size(w - 12f, 3.6f), cornerRadius = CornerRadius(2f))
}

private fun DrawScope.drawWheels(accent: Color, phase: Float) {
    drawWheel(58f, accent, phase)
    drawWheel(302f, accent, phase + 0.13f)
}

private fun DrawScope.drawWheel(cx: Float, accent: Color, phase: Float) {
    val top = 272f
    val w = 48f
    val h = 74f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF262D38), Color(0xFF0B0D12)),
            startY = top,
            endY = top + h
        ),
        topLeft = Offset(cx - w / 2f, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(17f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.08f),
        topLeft = Offset(cx - w / 2f + 4f, top + 5f),
        size = Size(w - 8f, 15f),
        cornerRadius = CornerRadius(9f)
    )
    for (i in 0..2) {
        val y = top + 13f + i * 15f
        drawLine(
            color = Color.Black.copy(alpha = 0.38f),
            start = Offset(cx - w / 2f + 7f, y),
            end = Offset(cx + w / 2f - 7f, y),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
        )
    }
    // hub
    val hy = 310f
    drawCircle(color = Color(0xFF06080C), radius = 15f, center = Offset(cx, hy))
    drawCircle(color = Color(0xFF2E3642), radius = 15f, center = Offset(cx, hy), style = Stroke(width = 2.2f))
    drawCircle(color = accent.copy(alpha = 0.85f), radius = 9.5f, center = Offset(cx, hy))
    drawCircle(color = Color(0xFF081018), radius = 6.2f, center = Offset(cx, hy))
    rotate(degrees = phase * 360f, pivot = Offset(cx, hy)) {
        drawLine(
            color = accent.copy(alpha = 0.95f),
            start = Offset(cx - 6f, hy),
            end = Offset(cx + 6f, hy),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accent.copy(alpha = 0.95f),
            start = Offset(cx, hy - 6f),
            end = Offset(cx, hy + 6f),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawBase(accent: Color, phase: Float) {
    val pulse = 0.72f + 0.28f * sin(phase * 2f * PI.toFloat())
    drawOval(color = Color.Black.copy(alpha = 0.42f), topLeft = Offset(60f, 330f), size = Size(240f, 22f))
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF343C48), Color(0xFF1D222B), Color(0xFF0F1319)),
            startY = 252f,
            endY = 340f
        ),
        topLeft = Offset(48f, 252f),
        size = Size(264f, 88f),
        cornerRadius = CornerRadius(27f)
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
            startY = 254f,
            endY = 278f
        ),
        topLeft = Offset(58f, 254f),
        size = Size(244f, 24f),
        cornerRadius = CornerRadius(15f)
    )
    drawRoundRect(
        color = Color(0xFF6A7583).copy(alpha = 0.5f),
        topLeft = Offset(48f, 252f),
        size = Size(264f, 88f),
        cornerRadius = CornerRadius(27f),
        style = Stroke(width = 2f)
    )
    // front glossy panel
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0D1016), Color(0xFF1B212A), Color(0xFF0A0D12)),
            startY = 264f,
            endY = 316f
        ),
        topLeft = Offset(64f, 264f),
        size = Size(232f, 52f),
        cornerRadius = CornerRadius(18f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.07f),
        topLeft = Offset(68f, 266f),
        size = Size(224f, 15f),
        cornerRadius = CornerRadius(10f)
    )
    // speaker dots
    for (i in 0..3) {
        drawCircle(color = Color(0xFF4A5462), alpha = 0.85f, radius = 2.1f, center = Offset(82f + i * 8f, 297f))
        drawCircle(color = Color(0xFF4A5462), alpha = 0.85f, radius = 2.1f, center = Offset(246f + i * 8f, 297f))
    }
    // brand logo
    drawPaintText("LOOI", 180f, 284f, 21f, Color(0xFFFF6B4A), bold = true, letterSpacing = 0.16f)
    // LED strip
    drawRoundRect(color = accent.copy(alpha = 0.20f * pulse), topLeft = Offset(112f, 294f), size = Size(136f, 16f), cornerRadius = CornerRadius(8f))
    drawRoundRect(color = accent.copy(alpha = 0.38f * pulse), topLeft = Offset(120f, 297f), size = Size(120f, 10f), cornerRadius = CornerRadius(5f))
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(accent.copy(alpha = 0.55f), Color.White, accent.copy(alpha = 0.55f)),
            startX = 126f,
            endX = 234f
        ),
        topLeft = Offset(126f, 299f),
        size = Size(108f, 4.5f),
        cornerRadius = CornerRadius(2.2f)
    )
}

private fun DrawScope.drawHead(
    accent: Color,
    eye: Color,
    eyeBase: Color,
    spec: FaceSpec,
    phase: Float,
    blink: Float,
    effect: EffectStyle,
    mouthOpen: Float = -1f,
    lookOverride: Offset? = null,
    winkLeft: Boolean = false,
    winkRight: Boolean = false,
    dizzy: Boolean = false
) {
    // soft halo around head
    drawRoundRect(
        color = accent.copy(alpha = 0.10f),
        topLeft = Offset(16f, 34f),
        size = Size(328f, 196f),
        cornerRadius = CornerRadius(44f),
        style = Stroke(width = 16f)
    )
    // shell
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF2C3441), Color(0xFF141920), Color(0xFF0A0D12)),
            start = Offset(50f, 28f),
            end = Offset(330f, 232f)
        ),
        topLeft = Offset(22f, 40f),
        size = Size(316f, 184f),
        cornerRadius = CornerRadius(36f)
    )
    // top sheen
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.13f), Color.Transparent),
            startY = 42f,
            endY = 88f
        ),
        topLeft = Offset(38f, 43f),
        size = Size(284f, 45f),
        cornerRadius = CornerRadius(28f)
    )
    // shell rim
    drawRoundRect(
        color = Color(0xFF5B6674).copy(alpha = 0.55f),
        topLeft = Offset(22f, 40f),
        size = Size(316f, 184f),
        cornerRadius = CornerRadius(36f),
        style = Stroke(width = 2.2f)
    )
    // bezel line
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.60f),
        topLeft = Offset(28f, 46f),
        size = Size(304f, 172f),
        cornerRadius = CornerRadius(32f),
        style = Stroke(width = 4f)
    )
    // screen fill
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0D1A2F), Color(0xFF071021), Color(0xFF04070C)),
            startY = 50f,
            endY = 214f
        ),
        topLeft = Offset(32f, 50f),
        size = Size(296f, 164f),
        cornerRadius = CornerRadius(29f)
    )
    val screenPath = Path().apply {
        addRoundRect(
            RoundRect(
                left = 32f,
                top = 50f,
                right = 328f,
                bottom = 214f,
                cornerRadius = CornerRadius(29f, 29f)
            )
        )
    }
    clipPath(screenPath) {
        // glass top gloss
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
                startY = 50f,
                endY = 120f
            ),
            topLeft = Offset(32f, 50f),
            size = Size(296f, 70f)
        )
        rotate(degrees = -26f, pivot = Offset(92f, 92f)) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.05f), Color.Transparent),
                    startX = 10f,
                    endX = 170f
                ),
                topLeft = Offset(10f, 10f),
                size = Size(160f, 170f)
            )
        }
        drawFace(
            spec = spec,
            eye = eye,
            eyeBase = eyeBase,
            accent = accent,
            phase = phase,
            blink = blink,
            effect = effect,
            mouthOpen = mouthOpen,
            lookOverride = lookOverride,
            winkLeft = winkLeft,
            winkRight = winkRight,
            dizzy = dizzy
        )
    }
    // screen inner edge glow + outer black rim
    drawRoundRect(
        color = accent.copy(alpha = 0.18f),
        topLeft = Offset(33f, 51f),
        size = Size(294f, 162f),
        cornerRadius = CornerRadius(28f),
        style = Stroke(width = 2f)
    )
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.70f),
        topLeft = Offset(30f, 48f),
        size = Size(300f, 168f),
        cornerRadius = CornerRadius(31f),
        style = Stroke(width = 2.6f)
    )
    // tiny top sensor
    drawCircle(color = Color(0xFF07090D), radius = 3.6f, center = Offset(180f, 45f))
    drawCircle(color = accent.copy(alpha = 0.55f), radius = 1.3f, center = Offset(180f, 45f))
}
