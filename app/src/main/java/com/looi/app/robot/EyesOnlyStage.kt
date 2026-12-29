package com.looi.app.robot

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.model.EffectStyle
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import com.looi.app.model.SeasonalTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

data class EyeIndicators(
    val cameraActive: Boolean = false,
    val listening: Boolean = false,
    val nightMode: Boolean = false,
    val discreetMode: Boolean = false,
    val pcConnected: Boolean = false,
    val pcReading: Boolean = false,
    val liveActive: Boolean = false,
    val lowBattery: Boolean = false
)

@Composable
fun EyesOnlyStage(
    mood: LooiMood,
    behavior: LooiBehavior?,
    modifier: Modifier = Modifier,
    speaking: Boolean = false,
    amplitude: Float = 0f,
    visionGaze: Offset? = null,
    wink: Boolean = false,
    winkLeft: Boolean = false,
    winkRight: Boolean = false,
    dizzy: Boolean = false,
    subtitle: String? = null,
    standbyClock: String? = null,
    standbyNote: String? = null,
    indicators: EyeIndicators = EyeIndicators(),
    seasonal: SeasonalTheme = SeasonalTheme.NONE,
    showBody: Boolean = false,
    lying: Boolean = false,
    onTap: () -> Unit = {},
    onTapEye: (Int) -> Unit = {},
    onLongPress: () -> Unit = {},
    onPetTop: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    onDragGaze: (Offset) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val style = behavior?.style ?: mood.style
    val targetAccent = behavior?.accent ?: mood.accent
    val targetEye = behavior?.eye ?: mood.eye
    val targetEyeBase = behavior?.eyeBase ?: mood.eyeBase
    val spec = remember(style) { faceSpec(style) }
    val motion = behavior?.motion ?: mood.motion
    val tilt by animateFloatAsState(motion.tiltDeg, spring(dampingRatio = 0.45f, stiffness = 180f), label = "fsTilt")
    val lower by animateFloatAsState(motion.lowerUnits, tween(520), label = "fsLower")
    val accent by androidx.compose.animation.animateColorAsState(targetAccent, tween(380), label = "eyeAccent")
    val eye by androidx.compose.animation.animateColorAsState(targetEye, tween(300), label = "eyeColor")
    val eyeBase by androidx.compose.animation.animateColorAsState(targetEyeBase, tween(300), label = "eyeBase")
    val open = rememberLipSyncMouthOpen(speaking, amplitude)
    val nightDim by animateFloatAsState(if (indicators.nightMode) 0.72f else 1f, tween(800), label = "nightDim")

    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1_000_000f).coerceAtLeast(0f)
                last = now
                phase = (phase + dt / 4200f) % 1f
            }
        }
    }
    var blink by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(Random.nextLong(2400, 5600))
            animateTo(1f, 70) { blink = it }
            animateTo(0f, 110) { blink = it }
        }
    }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val gaze = Offset(
        (dragX + (visionGaze?.x ?: 0f)).coerceIn(-1f, 1f),
        (dragY + (visionGaze?.y ?: 0f)).coerceIn(-1f, 1f)
    )
    var burn by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(90_000)
            val rx = Random.nextInt(-6, 7).toFloat()
            val ry = Random.nextInt(-6, 7).toFloat()
            burn = Offset(rx, ry)
        }
    }
    var subtitleVisible by remember { mutableStateOf(false) }
    val currentSubtitle by rememberUpdatedState(subtitle)
    LaunchedEffect(subtitle) {
        if (!subtitle.isNullOrBlank()) {
            subtitleVisible = true
            delay(5200)
            if (currentSubtitle == subtitle) subtitleVisible = false
        } else subtitleVisible = false
    }
    val winkClosed = wink || indicators.liveActive && (phase * 10f % 1f > 0.92f)
    val blinkValue by animateFloatAsState(if (winkClosed) 1f else blink, tween(60), label = "wink")

    Box(modifier = modifier.background(Color.Black)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(showBody) {
                    detectDragGestures(
                        onDrag = { change, amount ->
                            change.consume()
                            dragX = (dragX + amount.x / 140f).coerceIn(-1f, 1f)
                            dragY = (dragY + amount.y / 140f).coerceIn(-1f, 1f)
                            onDragGaze(Offset(dragX, dragY))
                        },
                        onDragEnd = {
                            scope.launch {
                                val sx = dragX; val sy = dragY
                                val steps = 18
                                for (i in 1..steps) {
                                    val k = 1f - i / steps.toFloat()
                                    dragX = sx * k; dragY = sy * k
                                    delay(16)
                                }
                                dragX = 0f; dragY = 0f
                            }
                        }
                    )
                }
                .pointerInput(showBody) {
                    detectTapGestures(
                        onTap = { pos ->
                            if (!showBody) {
                                val s = minOf(size.width / 360f, size.height / 380f)
                                val dx = (size.width - 360f * s) / 2f
                                val dy = (size.height - 380f * s) / 2f
                                val sx = (pos.x - dx) / s
                                val sy = (pos.y - dy) / s
                                val leftEye = (sx - EYE_LEFT_X) * (sx - EYE_LEFT_X) + (sy - EYE_Y) * (sy - EYE_Y) < 74f * 74f
                                val rightEye = (sx - EYE_RIGHT_X) * (sx - EYE_RIGHT_X) + (sy - EYE_Y) * (sy - EYE_Y) < 74f * 74f
                                if (leftEye) onTapEye(-1) else if (rightEye) onTapEye(1)
                            }
                            onTap()
                        },
                        onLongPress = { pos ->
                            if (showBody) {
                                onLongPress()
                            } else {
                                val s = minOf(size.width / 360f, size.height / 380f)
                                val dy = (size.height - 380f * s) / 2f
                                val sy = (pos.y - dy) / s
                                if (sy < 105f) onPetTop() else onLongPress()
                            }
                        },
                        onDoubleTap = { onDoubleTap() }
                    )
                }
        ) {
            drawRect(Color.Black)
            val eyeNow = eye.copy(alpha = (0.38f * nightDim + 0.58f * (0.85f + 0.15f * kotlin.math.sin(phase * 2f * Math.PI.toFloat()).toFloat())).coerceIn(0f, 1f))
            val eyeBaseNow = eyeBase.copy(alpha = 0.75f * nightDim + 0.2f)
            if (showBody) {
                if (lying) {
                    val sc = minOf(size.width / 380f, size.height / 360f) * 0.96f
                    withTransform({
                        translate(left = size.width / 2f, top = size.height / 2f)
                        rotate(degrees = 90f, pivot = Offset.Zero)
                        scale(scaleX = sc, scaleY = sc, pivot = Offset.Zero)
                        translate(left = -180f, top = -190f)
                    }) {
                        drawRobotScene(
                            spec = spec,
                            accent = accent,
                            eye = eye,
                            eyeBase = eyeBase,
                            effect = EffectStyle.NONE,
                            phase = phase,
                            blink = blinkValue,
                            tiltDeg = tilt,
                            lower = lower,
                            motion = motion,
                            mouthOpen = open,
                            lookOverride = gaze,
                            winkLeft = winkLeft,
                            winkRight = winkRight,
                            dizzy = dizzy
                        )
                        drawSeasonal(seasonal, accent, phase)
                    }
                } else {
                    val sc = minOf(size.width / 360f, size.height / 380f) * 1.02f
                    val dx = (size.width - 360f * sc) / 2f
                    val dy = (size.height - 380f * sc) / 2f
                    withTransform({
                        translate(dx, dy)
                        scale(sc, sc, Offset.Zero)
                    }) {
                        drawRobotScene(
                            spec = spec,
                            accent = accent,
                            eye = eye,
                            eyeBase = eyeBase,
                            effect = EffectStyle.NONE,
                            phase = phase,
                            blink = blinkValue,
                            tiltDeg = tilt,
                            lower = lower,
                            motion = motion,
                            mouthOpen = open,
                            lookOverride = gaze,
                            winkLeft = winkLeft,
                            winkRight = winkRight,
                            dizzy = dizzy
                        )
                        drawSeasonal(seasonal, accent, phase)
                    }
                }
            } else {
                val s = minOf(size.width / 360f, size.height / 380f) * 1.08f
                val dx = (size.width - 360f * s) / 2f + burn.x
                val dy = (size.height - 380f * s) / 2f + burn.y
                withTransform({
                    translate(dx, dy)
                    scale(s, s, Offset.Zero)
                }) {
                    drawFace(
                        spec = spec,
                        eye = eyeNow,
                        eyeBase = eyeBaseNow,
                        accent = accent,
                        phase = phase,
                        blink = blinkValue,
                        winkLeft = winkLeft,
                        winkRight = winkRight,
                        effect = EffectStyle.NONE,
                        mouthOpen = open,
                        lookOverride = gaze,
                        dizzy = dizzy
                    )
                    drawSeasonal(seasonal, accent, phase)
                }
            }
            if (dizzy) {
                drawCircle(
                    color = Color(0xFF2A4A66).copy(alpha = 0.25f),
                    radius = size.minDimension * 0.42f,
                    center = center
                )
            }
        }
        if (standbyClock != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 36.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = standbyClock,
                    color = Color(0xCC6E93B8),
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Thin,
                    letterSpacing = 2.sp
                )
                if (!standbyNote.isNullOrBlank()) {
                    Text(
                        text = standbyNote,
                        color = Color(0xAA5E7F9E),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (indicators.nightMode) IndicatorChip("NOITE", Color(0xFF6EA8FF))
                if (indicators.discreetMode) IndicatorChip("SILENCIOSO", Color(0xFF8A9BAE))
                if (indicators.lowBattery) IndicatorChip("BATERIA BAIXA", Color(0xFFFF7A6E))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (indicators.liveActive) IndicatorChip("LIVE", Color(0xFFFF5C8F))
                if (indicators.pcReading) IndicatorChip("LENDO PC", Color(0xFF5FF2FF))
                else if (indicators.pcConnected) IndicatorChip("PC", Color(0xFF4FD6E8))
                if (indicators.cameraActive) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF35E66B))
                    )
                }
            }
        }
        if (indicators.listening) {
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(top = 22.dp, start = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF5FF2FF).copy(alpha = 0.55f + 0.45f * kotlin.math.sin(phase * 6f * Math.PI.toFloat()).toFloat()))
                )
                Spacer(Modifier.size(6.dp))
                Text("OUVINDO", color = Color(0xFF5FF2FF), fontSize = 10.sp, letterSpacing = 1.6.sp)
            }
        }
        Crossfade(targetState = subtitleVisible && !subtitle.isNullOrBlank(), animationSpec = tween(200), label = "subtitle", modifier = Modifier.align(Alignment.BottomCenter)) { show ->
            if (show && !subtitle.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 26.dp, vertical = 34.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xCC0A111A))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = subtitle,
                        color = Color(0xFFE6F2FF),
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun IndicatorChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
    }
}

private suspend fun animateTo(target: Float, ms: Int, set: (Float) -> Unit) {
    val start = 0f
    val steps = (ms / 16).coerceAtLeast(1)
    for (i in 1..steps) { set(start + (target - start) * i / steps.toFloat()); delay(16) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSeasonal(theme: SeasonalTheme, accent: Color, phase: Float) {
    if (theme == SeasonalTheme.NONE) return
    val n = 14
    for (i in 0 until n) {
        val seed = i * 0.137f
        val p = (phase * 1.3f + seed) % 1f
        val xBase = 20f + ((i * 97) % 320)
        val x = xBase + kotlin.math.sin((p + seed) * 2f * Math.PI.toFloat()).toFloat() * 14f
        val y = -20f + p * 420f
        val alpha = (kotlin.math.sin(p * Math.PI.toFloat()).coerceAtLeast(0f) * 0.65f).toFloat()
        when (theme) {
            SeasonalTheme.NATAL -> {
                drawCircle(color = Color.White.copy(alpha = alpha), radius = 2.6f, center = Offset(x, y))
                if (i % 4 == 0) drawSparkle(x, y, 6f, Color(0xFFFF6B6B).copy(alpha = alpha))
            }
            SeasonalTheme.ANO_NOVO -> drawSparkle(x, y, 5f + (i % 3) * 2f, Color(0xFFFFD45E).copy(alpha = alpha))
            SeasonalTheme.CARNAVAL -> {
                val c = listOf(Color(0xFFFF5C8F), Color(0xFFFFD45E), Color(0xFF5FF2FF), Color(0xFF8BFF7A))[i % 4]
                drawCircle(color = c.copy(alpha = alpha), radius = 3.2f, center = Offset(x, y))
            }
            SeasonalTheme.PASCOA -> drawOval(color = Color(0xFFFF9EC4).copy(alpha = alpha), topLeft = Offset(x - 3f, y - 4f), size = androidx.compose.ui.geometry.Size(6f, 8f))
            SeasonalTheme.DIA_MAES -> drawHeart(x, y, 5f, Color(0xFFFF7FA6).copy(alpha = alpha))
            SeasonalTheme.DIA_PAIS -> drawRoundRect(color = Color(0xFF5FA8FF).copy(alpha = alpha), topLeft = Offset(x - 3f, y - 4f), size = androidx.compose.ui.geometry.Size(6f, 8f))
            SeasonalTheme.FESTA_JUNINA -> {
                if (i % 2 == 0) drawCircle(color = Color(0xFFFFD45E).copy(alpha = alpha), radius = 2.4f, center = Offset(x, y))
                else drawLine(Color(0xFFFF8A5C).copy(alpha = alpha), Offset(x, y), Offset(x + 2f, y + 5f), strokeWidth = 2f)
            }
            SeasonalTheme.ANIVERSARIO -> {
                val c = listOf(Color(0xFFFFD45E), Color(0xFFFF7FA6), Color(0xFF5FF2FF))[i % 3]
                drawCircle(color = c.copy(alpha = alpha), radius = 2.8f, center = Offset(x, y))
            }
            SeasonalTheme.FERIAS -> drawCircle(color = Color(0xFFFFD45E).copy(alpha = alpha * 0.6f), radius = 2f, center = Offset(x, y))
            SeasonalTheme.NONE -> Unit
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparkle(x: Float, y: Float, r: Float, color: Color) {
    drawLine(color, Offset(x - r, y), Offset(x + r, y), strokeWidth = 2f)
    drawLine(color, Offset(x, y - r), Offset(x, y + r), strokeWidth = 2f)
    drawCircle(color = Color.White.copy(alpha = color.alpha), radius = r * 0.25f, center = Offset(x, y))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeart(x: Float, y: Float, r: Float, color: Color) {
    val p = heartPath(x, y, r)
    drawPath(p, color = color)
}
