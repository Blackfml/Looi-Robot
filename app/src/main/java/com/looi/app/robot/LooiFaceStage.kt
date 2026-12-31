package com.looi.app.robot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.ui.isUpwardSwipe
import com.looi.app.ui.theme.LooiFaceMetrics
import com.looi.app.ui.theme.LooiFaceTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private data class FaceFit(val scale: Float, val dx: Float, val dy: Float)

private fun fitFace(width: Float, height: Float, density: Float): FaceFit {
    val widthDp = width / density
    val heightDp = height / density
    val scaleDp = min(
        LooiFaceMetrics.maxScale,
        min(
            (widthDp - LooiFaceMetrics.horizontalMarginDp) / LooiFaceMetrics.width,
            (heightDp - LooiFaceMetrics.verticalMarginDp) / LooiFaceMetrics.height
        )
    ).coerceAtLeast(0.05f)
    val scale = scaleDp * density
    return FaceFit(
        scale = scale,
        dx = (width - LooiFaceMetrics.width * scale) / 2f,
        dy = (height - LooiFaceMetrics.height * scale) / 2f
    )
}

@Composable
fun LooiFaceStage(
    state: LooiFaceState,
    modifier: Modifier = Modifier,
    amplitude: Float = 0f,
    gaze: Offset = Offset.Zero,
    subtitle: String? = null,
    micActive: Boolean = false,
    onTap: () -> Unit = {},
    onTapEye: (Int) -> Unit = {},
    onLongPress: () -> Unit = {},
    onPetTop: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    onDragGaze: (Offset) -> Unit = {},
    onSwipeUp: () -> Unit = {}
) {
    val density = LocalDensity.current.density
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnTapEye by rememberUpdatedState(onTapEye)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnPetTop by rememberUpdatedState(onPetTop)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnDragGaze by rememberUpdatedState(onDragGaze)
    val currentOnSwipeUp by rememberUpdatedState(onSwipeUp)

    var dragGaze by remember { mutableStateOf(Offset.Zero) }
    val gazeNow = Offset(
        (gaze.x + dragGaze.x).coerceIn(-1f, 1f),
        (gaze.y + dragGaze.y).coerceIn(-1f, 1f)
    )
    val lookX by animateFloatAsState(
        gazeNow.x,
        tween(LooiFaceMetrics.gazeTransitionMs, easing = FastOutSlowInEasing),
        label = "faceGazeX"
    )
    val lookY by animateFloatAsState(
        gazeNow.y,
        tween(LooiFaceMetrics.gazeTransitionMs, easing = FastOutSlowInEasing),
        label = "faceGazeY"
    )

    val phase by rememberInfiniteTransition(label = "faceBreath").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(LooiFaceMetrics.breathPeriodMs, easing = LinearEasing)
        ),
        label = "faceBreathValue"
    )

    val blink = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(Random.nextLong(LooiFaceMetrics.blinkMinIntervalMs, LooiFaceMetrics.blinkMaxIntervalMs + 1L))
            blinkOnce(blink)
            if (Random.nextFloat() < 0.25f) {
                delay(100L)
                blinkOnce(blink)
            }
        }
    }

    var shownSubtitle by remember { mutableStateOf("") }
    var subtitleVisible by remember { mutableStateOf(false) }
    val currentSubtitle by rememberUpdatedState(subtitle)
    LaunchedEffect(subtitle) {
        if (!subtitle.isNullOrBlank()) {
            shownSubtitle = subtitle
            subtitleVisible = true
            delay(LooiFaceMetrics.captionMaxDurationMs)
            if (currentSubtitle == subtitle) subtitleVisible = false
        } else {
            subtitleVisible = false
        }
    }

    val faceEase = remember { CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f) }

    Box(
        modifier = modifier
            .background(LooiFaceTheme.background)
            .pointerInput(density) {
                detectTapGestures(
                    onTap = { pos ->
                        val fit = fitFace(size.width.toFloat(), size.height.toFloat(), density)
                        val vx = (pos.x - fit.dx) / fit.scale
                        val vy = (pos.y - fit.dy) / fit.scale
                        val radius = LooiFaceMetrics.eyeRadius * 1.15f
                        val left = hypot(vx - LooiFaceMetrics.eyeLeftX, vy - LooiFaceMetrics.eyeY) <= radius
                        val right = hypot(vx - LooiFaceMetrics.eyeRightX, vy - LooiFaceMetrics.eyeY) <= radius
                        when {
                            left -> currentOnTapEye(-1)
                            right -> currentOnTapEye(1)
                            else -> currentOnTap()
                        }
                    },
                    onLongPress = { pos ->
                        val fit = fitFace(size.width.toFloat(), size.height.toFloat(), density)
                        val vy = (pos.y - fit.dy) / fit.scale
                        if (vy < 105f) currentOnPetTop() else currentOnLongPress()
                    },
                    onDoubleTap = { currentOnDoubleTap() }
                )
            }
            .pointerInput(density) {
                var totalDx = 0f
                var totalDy = 0f
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        totalDx += amount.x
                        totalDy += amount.y
                        val fit = fitFace(size.width.toFloat(), size.height.toFloat(), density)
                        dragGaze = Offset(
                            (dragGaze.x + amount.x / (fit.scale * 140f)).coerceIn(-1f, 1f),
                            (dragGaze.y + amount.y / (fit.scale * 140f)).coerceIn(-1f, 1f)
                        )
                        currentOnDragGaze(dragGaze)
                    },
                    onDragEnd = {
                        if (isUpwardSwipe(totalDx, totalDy, 72f * density)) currentOnSwipeUp()
                        dragGaze = Offset.Zero
                    },
                    onDragCancel = {
                        totalDx = 0f
                        totalDy = 0f
                        dragGaze = Offset.Zero
                    }
                )
            }
    ) {
        Crossfade(
            targetState = state,
            modifier = Modifier.fillMaxSize(),
            animationSpec = tween(LooiFaceMetrics.expressionTransitionMs, easing = faceEase),
            label = "faceState"
        ) { target ->
            Canvas(Modifier.fillMaxSize()) {
                val fit = fitFace(size.width, size.height, density)
                withTransform({
                    translate(left = fit.dx, top = fit.dy)
                    scale(scaleX = fit.scale, scaleY = fit.scale, pivot = Offset.Zero)
                }) {
                    drawFace(
                        state = target,
                        phase = phase,
                        amplitude = amplitude.coerceIn(0f, 1f),
                        gaze = Offset(lookX, lookY),
                        blink = blink.value
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = subtitleVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(250)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Text(
                text = shownSubtitle,
                color = LooiFaceTheme.caption,
                fontSize = LooiFaceMetrics.captionFontSizeSp.sp,
                lineHeight = 23.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(LooiFaceMetrics.micDotDp.dp)
                .clip(CircleShape)
                .background(if (micActive) LooiFaceTheme.micActive else LooiFaceTheme.micInactive)
        )
    }
}

private suspend fun blinkOnce(blink: Animatable<Float, AnimationVector1D>) {
    val steps = 4
    for (i in 1..steps) {
        blink.animateTo(i / steps.toFloat(), tween(LooiFaceMetrics.blinkStepMs, easing = LinearEasing))
    }
    for (i in steps - 1 downTo 0) {
        blink.animateTo(i / steps.toFloat(), tween(LooiFaceMetrics.blinkStepMs, easing = LinearEasing))
    }
}

private fun DrawScope.drawFace(
    state: LooiFaceState,
    phase: Float,
    amplitude: Float,
    gaze: Offset,
    blink: Float
) {
    val colors = LooiFaceTheme.colorsFor(state)
    val eye = colors.eye
    val mouth = colors.mouth
    val halo = colors.halo
    val extra = colors.extra
    val breath = 1f + 0.01f * (1f + sin(phase * 2f * PI.toFloat()))
    val sway = if (state == LooiFaceState.MUSICA) sin(phase * 2f * PI.toFloat()) * 3f else 0f

    val stateGazeY = when (state) {
        LooiFaceState.PENSANDO -> 0.85f
        LooiFaceState.TRISTE -> -0.35f
        LooiFaceState.SONOLENTO -> -0.2f
        else -> 0f
    }
    val look = Offset(gaze.x, (gaze.y + stateGazeY).coerceIn(-1.3f, 1.3f))
    val eyeDx = look.x * 10f
    val eyeDy = -look.y * 9f
    val mouthShift = Offset(look.x * 4f, -look.y * 3f)
    val centerY = LooiFaceMetrics.eyeY + eyeDy
    val leftCenter = Offset(LooiFaceMetrics.eyeLeftX + eyeDx, centerY)
    val rightCenter = Offset(LooiFaceMetrics.eyeRightX + eyeDx, centerY)
    val radius = LooiFaceMetrics.eyeRadius

    withTransform({
        scale(scaleX = breath, scaleY = breath, pivot = Offset(LooiFaceMetrics.mouthX, 170f))
        rotate(degrees = sway, pivot = Offset(LooiFaceMetrics.mouthX, 170f))
    }) {
        when (state) {
            LooiFaceState.NEUTRO -> {
                drawHalo(leftCenter, radius, halo, phase, 1f)
                drawHalo(rightCenter, radius, halo, phase, 1f)
                drawOpenEye(leftCenter, radius, eye, 1f, 1f, blink)
                drawOpenEye(rightCenter, radius, eye, 1f, 1f, blink)
                drawMouthLine(mouth, 44f, mouthShift)
            }
            LooiFaceState.OUVINDO -> {
                drawHalo(leftCenter - Offset(0f, 4f), radius, halo, phase, 1.35f)
                drawHalo(rightCenter - Offset(0f, 4f), radius, halo, phase, 1.35f)
                drawOpenEye(leftCenter - Offset(0f, 4f), radius * 1.06f, eye, 1f, 1f, blink)
                drawOpenEye(rightCenter - Offset(0f, 4f), radius * 1.06f, eye, 1f, 1f, blink)
                drawMouthLine(mouth, 26f, mouthShift)
            }
            LooiFaceState.PENSANDO -> {
                drawHalo(leftCenter, radius, halo, phase, 0.9f)
                drawHalo(rightCenter, radius, halo, phase, 0.9f)
                drawOpenEye(leftCenter - Offset(0f, 2f), radius, eye, 0.92f, 1f, blink)
                drawOpenEye(rightCenter - Offset(0f, 2f), radius, eye, 1f, 1f, blink)
                drawMouthLine(mouth, 18f, mouthShift)
            }
            LooiFaceState.FALANDO -> {
                drawHalo(leftCenter, radius, halo, phase, 1.2f)
                drawHalo(rightCenter, radius, halo, phase, 1.2f)
                drawOpenEye(leftCenter, radius, eye, 1f, 1f, blink)
                drawOpenEye(rightCenter, radius, eye, 1f, 1f, blink)
                drawMouthOval(mouth, 28f, 10f + amplitude * 38f, true, mouthShift)
            }
            LooiFaceState.FELIZ -> {
                drawHalo(leftCenter - Offset(0f, 4f), radius, halo, phase, 1.2f)
                drawHalo(rightCenter - Offset(0f, 4f), radius, halo, phase, 1.2f)
                drawHappyArc(leftCenter - Offset(0f, 4f), radius, eye)
                drawHappyArc(rightCenter - Offset(0f, 4f), radius, eye)
                drawMouthSmile(mouth, mouthShift)
            }
            LooiFaceState.TRISTE -> {
                val sadLeft = leftCenter + Offset(0f, 6f)
                val sadRight = rightCenter + Offset(0f, 6f)
                drawHalo(sadLeft, radius, halo, phase, 0.75f)
                drawHalo(sadRight, radius, halo, phase, 0.75f)
                drawOpenEye(sadLeft, radius, eye, 0.94f, 0.72f, blink * 0.5f)
                drawOpenEye(sadRight, radius, eye, 0.94f, 0.72f, blink * 0.5f)
                drawMouthFrown(mouth, mouthShift)
            }
            LooiFaceState.BRAVO -> {
                drawHalo(leftCenter, radius, halo, phase, 1.15f)
                drawHalo(rightCenter, radius, halo, phase, 1.15f)
                drawOpenEye(leftCenter, radius, eye, 0.96f, 0.94f, blink)
                drawOpenEye(rightCenter, radius, eye, 0.96f, 0.94f, blink)
                drawLine(
                    color = eye,
                    start = Offset(leftCenter.x - 64f, leftCenter.y - 116f),
                    end = Offset(leftCenter.x + 50f, leftCenter.y - 82f),
                    strokeWidth = 13f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = eye,
                    start = Offset(rightCenter.x + 64f, rightCenter.y - 116f),
                    end = Offset(rightCenter.x - 50f, rightCenter.y - 82f),
                    strokeWidth = 13f,
                    cap = StrokeCap.Round
                )
                drawMouthOval(mouth, 24f, 26f, false, mouthShift)
            }
            LooiFaceState.SURPRESO -> {
                drawHalo(leftCenter, radius, halo, phase, 1.4f)
                drawHalo(rightCenter, radius, halo, phase, 1.4f)
                drawOpenEye(leftCenter, radius * 1.2f, eye, 1f, 1f, blink)
                drawOpenEye(rightCenter, radius * 1.2f, eye, 1f, 1f, blink)
                drawMouthOval(mouth, 30f, 40f, true, mouthShift)
            }
            LooiFaceState.CURIOSO -> {
                drawHalo(leftCenter, radius, halo, phase, 1f)
                drawHalo(rightCenter, radius, halo, phase, 1f)
                drawOpenEye(leftCenter + Offset(0f, 3f), radius, eye, 0.92f, 1f, blink)
                drawOpenEye(rightCenter - Offset(0f, 4f), radius, eye, 1.08f, 1f, blink)
                drawMouthLine(mouth, 22f, mouthShift)
            }
            LooiFaceState.AMOR -> {
                drawHalo(leftCenter, radius, halo, phase, 1.35f)
                drawHalo(rightCenter, radius, halo, phase, 1.35f)
                drawHeart(leftCenter, radius * 0.8f, eye)
                drawHeart(rightCenter, radius * 0.8f, eye)
                drawMouthSmile(mouth, mouthShift)
            }
            LooiFaceState.TIMIDO -> {
                drawHalo(leftCenter, radius, halo, phase, 0.8f)
                drawHalo(rightCenter, radius, halo, phase, 0.8f)
                drawOpenEye(leftCenter + Offset(0f, 8f), radius, eye, 0.78f, 0.78f, blink)
                drawOpenEye(rightCenter + Offset(0f, 8f), radius, eye, 0.78f, 0.78f, blink)
                drawOval(extra.copy(alpha = 0.28f), Offset(58f, 248f), Size(56f, 22f))
                drawOval(extra.copy(alpha = 0.28f), Offset(506f, 248f), Size(56f, 22f))
                drawMouthWavy(mouth, mouthShift)
            }
            LooiFaceState.SONOLENTO -> {
                val sleepyLeft = leftCenter + Offset(0f, 8f)
                val sleepyRight = rightCenter + Offset(0f, 8f)
                drawHalo(sleepyLeft, radius, halo, phase, 0.65f)
                drawHalo(sleepyRight, radius, halo, phase, 0.65f)
                drawOpenEye(sleepyLeft, radius, eye, 0.96f, 0.55f, 0f)
                drawOpenEye(sleepyRight, radius, eye, 0.96f, 0.55f, 0f)
                drawMouthOval(mouth, 22f, 32f, true, mouthShift)
            }
            LooiFaceState.DORMINDO -> {
                drawHalo(leftCenter, radius, halo, phase, 0.45f)
                drawHalo(rightCenter, radius, halo, phase, 0.45f)
                drawClosedArc(leftCenter, radius, eye)
                drawClosedArc(rightCenter, radius, eye)
                drawMouthLine(mouth, 20f, mouthShift)
                drawZzz(extra, phase)
            }
            LooiFaceState.TONTO -> {
                drawHalo(leftCenter, radius, halo, phase, 1f)
                drawHalo(rightCenter, radius, halo, phase, 1f)
                drawSpiral(leftCenter, radius, eye, phase)
                drawSpiral(rightCenter, radius, eye, phase)
                drawMouthOval(mouth, 22f, 22f, false, mouthShift)
            }
            LooiFaceState.PISCADINHA -> {
                drawHalo(leftCenter, radius, halo, phase, 1.1f)
                drawHalo(rightCenter, radius, halo, phase, 1.1f)
                drawOpenEye(leftCenter, radius, eye, 1f, 1f, blink)
                drawClosedArc(rightCenter, radius, eye)
                drawMouthSmile(mouth, mouthShift)
            }
            LooiFaceState.MUSICA -> {
                drawHalo(leftCenter, radius, halo, phase, 1.3f)
                drawHalo(rightCenter, radius, halo, phase, 1.3f)
                drawHappyArc(leftCenter, radius, eye)
                drawHappyArc(rightCenter, radius, eye)
                drawMouthSmile(mouth, mouthShift)
                drawNotes(extra, phase)
            }
        }
    }
}

private fun DrawScope.drawHalo(center: Offset, radius: Float, color: Color, phase: Float, strength: Float) {
    val pulse = 0.88f + 0.12f * sin(phase * 2f * PI.toFloat())
    val outer = radius * LooiFaceMetrics.haloOuterFactor
    val innerStop = (LooiFaceMetrics.haloInnerFactor / LooiFaceMetrics.haloOuterFactor).toFloat()
    val brush = Brush.radialGradient(
        colorStops = arrayOf(
            0f to Color.Transparent,
            innerStop to color.copy(alpha = (0.10f * strength * pulse).coerceIn(0f, 0.30f)),
            0.72f to color.copy(alpha = (0.055f * strength * pulse).coerceIn(0f, 0.20f)),
            1f to Color.Transparent
        ),
        center = center,
        radius = outer
    )
    drawCircle(brush = brush, radius = outer, center = center)
}

private fun DrawScope.drawOpenEye(
    center: Offset,
    radius: Float,
    color: Color,
    scaleX: Float,
    scaleY: Float,
    blink: Float
) {
    val rx = radius * scaleX
    val ry = radius * scaleY * (1f - 0.94f * blink.coerceIn(0f, 1f))
    if (ry < 3f) {
        drawLine(
            color = color,
            start = Offset(center.x - rx, center.y),
            end = Offset(center.x + rx, center.y),
            strokeWidth = 9f,
            cap = StrokeCap.Round
        )
        return
    }
    drawOval(
        color = color,
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f)
    )
}

private fun DrawScope.drawHappyArc(center: Offset, radius: Float, color: Color) {
    val rx = radius * 0.95f
    val ry = radius * 0.82f
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - rx, center.y - ry * 0.55f),
        size = Size(rx * 2f, ry * 1.1f),
        style = Stroke(width = 11f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawClosedArc(center: Offset, radius: Float, color: Color) {
    val rx = radius * 0.95f
    val ry = radius * 0.74f
    drawArc(
        color = color,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - rx, center.y - ry * 0.55f),
        size = Size(rx * 2f, ry * 1.1f),
        style = Stroke(width = 10f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
    val p = Path()
    p.moveTo(center.x, center.y + size * 0.55f)
    p.cubicTo(
        center.x - size * 1.2f, center.y - size * 0.05f,
        center.x - size * 0.62f, center.y - size * 0.85f,
        center.x, center.y - size * 0.3f
    )
    p.cubicTo(
        center.x + size * 0.62f, center.y - size * 0.85f,
        center.x + size * 1.2f, center.y - size * 0.05f,
        center.x, center.y + size * 0.55f
    )
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawSpiral(center: Offset, radius: Float, color: Color, phase: Float) {
    val p = Path()
    val turns = 2.6f
    val steps = 72
    val angleOffset = phase * 2f * PI.toFloat() * 2f
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val angle = t * turns * 2f * PI.toFloat() + angleOffset
        val r = radius * 0.9f * t
        val x = center.x + cos(angle) * r
        val y = center.y + sin(angle) * r
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    drawPath(p, color, style = Stroke(width = 10f, cap = StrokeCap.Round))
}

private fun DrawScope.mouthCenter(shift: Offset): Offset =
    Offset(LooiFaceMetrics.mouthX + shift.x, LooiFaceMetrics.mouthY + shift.y)

private fun DrawScope.drawMouthLine(color: Color, width: Float, shift: Offset) {
    val c = mouthCenter(shift)
    drawLine(
        color = color,
        start = Offset(c.x - width / 2f, c.y),
        end = Offset(c.x + width / 2f, c.y),
        strokeWidth = LooiFaceMetrics.mouthStroke,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawMouthSmile(color: Color, shift: Offset) {
    val c = mouthCenter(shift)
    val r = LooiFaceMetrics.smileRadius
    drawArc(
        color = color,
        startAngle = LooiFaceMetrics.smileStartAngle,
        sweepAngle = LooiFaceMetrics.smileSweepAngle,
        useCenter = false,
        topLeft = Offset(c.x - r, c.y + LooiFaceMetrics.smileCenterYOffset - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = LooiFaceMetrics.mouthStroke, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawMouthFrown(color: Color, shift: Offset) {
    val c = mouthCenter(shift)
    val p = Path()
    p.moveTo(c.x - 30f, c.y + 12f)
    p.quadraticTo(c.x, c.y - 20f, c.x + 30f, c.y + 12f)
    drawPath(p, color, style = Stroke(width = LooiFaceMetrics.mouthStroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawMouthWavy(color: Color, shift: Offset) {
    val c = mouthCenter(shift)
    val p = Path()
    p.moveTo(c.x - 30f, c.y)
    p.quadraticTo(c.x - 22f, c.y - 8f, c.x - 15f, c.y)
    p.quadraticTo(c.x - 8f, c.y + 8f, c.x, c.y)
    p.quadraticTo(c.x + 8f, c.y - 8f, c.x + 15f, c.y)
    p.quadraticTo(c.x + 22f, c.y + 8f, c.x + 30f, c.y)
    drawPath(p, color, style = Stroke(width = LooiFaceMetrics.mouthStroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawMouthOval(
    color: Color,
    width: Float,
    height: Float,
    filled: Boolean,
    shift: Offset
) {
    val c = mouthCenter(shift)
    val topLeft = Offset(c.x - width / 2f, c.y - height / 2f)
    val size = Size(width, height)
    if (filled) {
        drawOval(color = color, topLeft = topLeft, size = size)
    } else {
        drawOval(
            color = color,
            topLeft = topLeft,
            size = size,
            style = Stroke(width = LooiFaceMetrics.mouthStroke, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawZzz(color: Color, phase: Float) {
    val pulse = 0.75f + 0.25f * sin(phase * 2f * PI.toFloat())
    val drift = sin(phase * 2f * PI.toFloat()) * 4f
    drawZ(
        color = color.copy(alpha = (0.55f * pulse).coerceIn(0f, 1f)),
        x = 438f,
        y = 112f + drift,
        size = 22f
    )
    drawZ(
        color = color.copy(alpha = (0.72f * pulse).coerceIn(0f, 1f)),
        x = 486f,
        y = 72f - drift,
        size = 30f
    )
    drawZ(
        color = color.copy(alpha = (0.92f * pulse).coerceIn(0f, 1f)),
        x = 536f,
        y = 26f + drift,
        size = 40f
    )
}

private fun DrawScope.drawZ(color: Color, x: Float, y: Float, size: Float) {
    val stroke = size * 0.16f
    drawLine(color, Offset(x, y), Offset(x + size, y), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(x + size, y), Offset(x, y + size), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(x, y + size), Offset(x + size, y + size), strokeWidth = stroke, cap = StrokeCap.Round)
}

private fun DrawScope.drawNotes(color: Color, phase: Float) {
    val angle = phase * 2f * PI.toFloat()
    val drift = sin(angle) * 8f
    drawNote(color.copy(alpha = 0.70f), Offset(86f, 112f - drift), 0.9f, -8f + drift * 0.4f)
    drawNote(color.copy(alpha = 0.85f), Offset(526f, 92f + drift), 1.1f, 9f - drift * 0.4f)
    drawNote(color.copy(alpha = 0.65f), Offset(462f, 42f - drift), 0.8f, -5f + drift * 0.3f)
}

private fun DrawScope.drawNote(color: Color, center: Offset, scale: Float, rotationDeg: Float) {
    rotate(degrees = rotationDeg, pivot = center) {
        val headRadius = 7f * scale
        drawCircle(color, radius = headRadius, center = center)
        val stemTop = Offset(center.x + headRadius * 0.9f, center.y - 30f * scale)
        drawLine(
            color = color,
            start = Offset(center.x + headRadius * 0.9f, center.y),
            end = stemTop,
            strokeWidth = 3.5f * scale,
            cap = StrokeCap.Round
        )
        val p = Path()
        p.moveTo(stemTop.x, stemTop.y)
        p.quadraticTo(
            stemTop.x + 14f * scale, stemTop.y + 5f * scale,
            stemTop.x + 10f * scale, stemTop.y + 19f * scale
        )
        drawPath(p, color, style = Stroke(width = 3.5f * scale, cap = StrokeCap.Round))
    }
}
