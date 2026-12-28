package com.looi.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LooiColors {
    val Bg = Color(0xFF08090B)
    val Surface1 = Color(0xFF12151A)
    val Surface2 = Color(0xFF191D24)
    val Stroke = Color(0xFF262B33)
    val TextPrimary = Color(0xFFF3F6F9)
    val TextSecondary = Color(0xFF98A2AF)
    val TextMuted = Color(0xFF69727E)
    val Cyan = Color(0xFF55ECFF)
    val CyanDeep = Color(0xFF2B7BFF)
    val Orange = Color(0xFFFF6B4A)
    val Pink = Color(0xFFFF6E9C)
    val Amber = Color(0xFFFFD45E)
    val Ink = Color(0xFF041018)
}

private val LooiScheme = darkColorScheme(
    primary = LooiColors.Cyan,
    onPrimary = LooiColors.Ink,
    secondary = LooiColors.Pink,
    onSecondary = LooiColors.Ink,
    tertiary = LooiColors.Amber,
    onTertiary = LooiColors.Ink,
    background = LooiColors.Bg,
    onBackground = LooiColors.TextPrimary,
    surface = LooiColors.Surface1,
    onSurface = LooiColors.TextPrimary,
    surfaceVariant = LooiColors.Surface2,
    onSurfaceVariant = LooiColors.TextSecondary,
    outline = LooiColors.Stroke,
    error = Color(0xFFFF6472),
    onError = LooiColors.Ink
)

private val LooiTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
        color = LooiColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = LooiColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = LooiColors.TextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = LooiColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = LooiColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        color = LooiColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        color = LooiColors.TextMuted
    )
)

@Composable
fun LooiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LooiScheme,
        typography = LooiTypography,
        content = content
    )
}

@Composable
fun LooiBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color(0xFF0B0F17),
                        0.45f to Color(0xFF080A0E),
                        1f to Color(0xFF050607)
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x382B7BFF), Color(0x122B7BFF), Color.Transparent),
                        center = Offset(w * 0.92f, h * 0.05f),
                        radius = w * 0.95f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2255ECFF), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.36f),
                        radius = w * 0.85f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x24FF6B4A), Color.Transparent),
                        center = Offset(w * 0.04f, h * 0.82f),
                        radius = w * 0.75f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x1E7B5CFF), Color.Transparent),
                        center = Offset(w * 0.96f, h * 0.92f),
                        radius = w * 0.7f
                    )
                )
                val bokeh = listOf(
                    Triple(0.12f, 0.18f, 0.014f),
                    Triple(0.82f, 0.14f, 0.010f),
                    Triple(0.90f, 0.42f, 0.006f),
                    Triple(0.08f, 0.55f, 0.008f),
                    Triple(0.72f, 0.74f, 0.012f),
                    Triple(0.24f, 0.88f, 0.009f),
                    Triple(0.52f, 0.08f, 0.005f)
                )
                bokeh.forEachIndexed { index, (fx, fy, fr) ->
                    drawCircle(
                        color = Color(0xFF7FD8FF).copy(alpha = if (index % 2 == 0) 0.07f else 0.05f),
                        radius = w * fr,
                        center = Offset(w * fx, h * fy)
                    )
                }
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color(0x66000000)),
                        center = Offset(w * 0.5f, h * 0.5f),
                        radius = h * 0.72f
                    )
                )
            },
        content = content
    )
}
