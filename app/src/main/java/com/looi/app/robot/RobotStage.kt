package com.looi.app.robot

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.model.EffectStyle
import com.looi.app.model.ExprStyle
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import com.looi.app.ui.LooiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.random.Random

@Composable
fun RobotStage(
    mood: LooiMood,
    behavior: LooiBehavior?,
    modifier: Modifier = Modifier,
    speaking: Boolean = false,
    amplitude: Float = 0f,
    onTap: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onDoubleTap: () -> Unit = {}
) {
    val style = behavior?.style ?: mood.style
    val targetAccent = behavior?.accent ?: mood.accent
    val targetEye = behavior?.eye ?: mood.eye
    val targetEyeBase = behavior?.eyeBase ?: mood.eyeBase
    val effect = behavior?.effect ?: mood.effect
    val motion = behavior?.motion ?: mood.motion
    val spec = remember(style) { faceSpec(style) }

    val accent by animateColorAsState(targetAccent, tween(380), label = "accent")
    val eye by animateColorAsState(targetEye, tween(300), label = "eye")
    val eyeBase by animateColorAsState(targetEyeBase, tween(300), label = "eyeBase")
    val tilt by animateFloatAsState(motion.tiltDeg, spring(dampingRatio = 0.45f, stiffness = 180f), label = "tilt")
    val lower by animateFloatAsState(motion.lowerUnits, tween(520), label = "lower")
    val lipSyncMouth = rememberLipSyncMouthOpen(speaking, amplitude)

    val durationMsState by rememberUpdatedState(motion.durationMs.coerceAtLeast(180).toFloat())
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                val dtMs = ((now - last) / 1_000_000f).coerceAtLeast(0f)
                last = now
                val duration = durationMsState.coerceAtLeast(180f)
                phase = (phase + dtMs / duration) % 1f
            }
        }
    }

    var blink by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion.blinkEnabled) {
        blink = 0f
        if (!motion.blinkEnabled) return@LaunchedEffect
        while (isActive) {
            delay(Random.nextLong(2300, 5200))
            animate(initialValue = 0f, targetValue = 1f, animationSpec = tween(70)) { value, _ -> blink = value }
            animate(initialValue = 1f, targetValue = 0f, animationSpec = tween(110)) { value, _ -> blink = value }
        }
    }

    val haptics = LocalHapticFeedback.current
    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { onTap() },
                onDoubleTap = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDoubleTap()
                },
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = minOf(size.width / 360f, size.height / 380f)
            val dx = (size.width - 360f * s) / 2f
            val dy = (size.height - 380f * s) / 2f
            withTransform({
                translate(dx, dy)
                scale(s, s, Offset.Zero)
            }) {
                drawRobotScene(
                    spec = spec,
                    accent = accent,
                    eye = eye,
                    eyeBase = eyeBase,
                    effect = effect,
                    phase = phase,
                    blink = blink,
                    tiltDeg = tilt,
                    lower = lower,
                    motion = motion,
                    mouthOpen = lipSyncMouth
                )
            }
        }
    }
}

@Composable
fun SpeechBubble(
    phrase: String,
    accent: Color,
    modifier: Modifier = Modifier,
    thinking: Boolean = false
) {
    Surface(
        modifier = modifier.animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xE612151A),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(10.dp))
            Crossfade(
                targetState = if (thinking) "thinking" else phrase,
                animationSpec = tween(220),
                label = "phrase"
            ) { state ->
                if (thinking) {
                    Text(
                        text = "LOOI está pensando...",
                        color = accent,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    Text(
                        text = state,
                        color = LooiColors.TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun MiniFace(
    style: ExprStyle,
    eye: Color,
    eyeBase: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    effect: EffectStyle = EffectStyle.NONE
) {
    val spec = remember(style) { faceSpec(style) }
    val faceEffect = if (style == ExprStyle.SAD) EffectStyle.TEAR else effect
    Canvas(modifier) {
        val radius = CornerRadius(16.dp.toPx())
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF12233D), Color(0xFF070D18)),
                startY = 0f,
                endY = size.height
            ),
            size = size,
            cornerRadius = radius
        )
        val path = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius))
        }
        clipPath(path) {
            val s = minOf(size.width / 196f, size.height / 146f)
            val cx = size.width / 2f
            val cy = size.height / 2f
            withTransform({
                translate(cx - 180f * s, cy - 138f * s)
                scale(s, s, Offset.Zero)
            }) {
                drawFace(
                    spec = spec,
                    eye = eye,
                    eyeBase = eyeBase,
                    accent = accent,
                    phase = 0f,
                    blink = 0f,
                    effect = faceEffect
                )
            }
        }
        drawRoundRect(
            color = accent.copy(alpha = 0.22f),
            size = size,
            cornerRadius = radius,
            style = Stroke(width = 1.2.dp.toPx())
        )
    }
}
