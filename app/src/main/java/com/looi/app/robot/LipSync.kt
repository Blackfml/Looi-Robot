package com.looi.app.robot

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

@Composable
internal fun rememberLipSyncMouthOpen(speaking: Boolean, amplitude: Float): Float {
    var talkPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(speaking) {
        if (!speaking) {
            talkPhase = 0f
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { now ->
                val dtMs = ((now - last) / 1_000_000f).coerceAtLeast(0f)
                last = now
                talkPhase = (talkPhase + dtMs / 1000f * 7.2f) % 1f
            }
        }
    }
    val synth = 0.30f + 0.58f * abs(sin(talkPhase * 2f * PI.toFloat())).toFloat()
    val target = if (speaking) max(synth, amplitude.coerceIn(0f, 1f)) else -1f
    val open by animateFloatAsState(target, tween(60), label = "lipSyncMouth")
    return open
}
