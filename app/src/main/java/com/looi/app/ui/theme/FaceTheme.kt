package com.looi.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.looi.app.robot.LooiFaceState

object LooiFaceTheme {
    val background = Color(0xFF040405)
    val azul = Color(0xFF3FD8FF)
    val rosa = Color(0xFFFF6FA5)
    val coral = Color(0xFFF87171)
    val caption = Color(0xB3FFFFFF)
    val micInactive = Color(0x33FFFFFF)
    val micActive = azul

    data class ExpressionColors(
        val eye: Color,
        val mouth: Color = eye,
        val halo: Color = eye,
        val extra: Color = eye
    )

    fun colorsFor(state: LooiFaceState): ExpressionColors = when (state) {
        LooiFaceState.BRAVO -> ExpressionColors(coral)
        LooiFaceState.AMOR -> ExpressionColors(rosa)
        LooiFaceState.TIMIDO -> ExpressionColors(rosa, extra = rosa)
        else -> ExpressionColors(azul)
    }
}

object LooiFaceMetrics {
    const val width = 620f
    const val height = 340f
    const val eyeRadius = 92f
    const val eyeLeftX = 130f
    const val eyeRightX = 490f
    const val eyeY = 158f
    const val mouthX = 310f
    const val mouthY = 263f
    const val mouthStroke = 6f
    const val haloInnerFactor = 0.85f
    const val haloOuterFactor = 1.62f
    const val smileRadius = 48f
    const val smileCenterYOffset = -34f
    const val smileStartAngle = 39.6f
    const val smileSweepAngle = 100.8f
    const val captionMaxDurationMs = 3000L
    const val captionFontSizeSp = 18f
    const val micDotDp = 8f
    const val maxScale = 1.08f
    const val horizontalMarginDp = 32f
    const val verticalMarginDp = 80f
    const val expressionTransitionMs = 240
    const val gazeTransitionMs = 140
    const val blinkStepMs = 36
    const val blinkMinIntervalMs = 2500L
    const val blinkMaxIntervalMs = 6000L
    const val breathPeriodMs = 3600
}
