package com.looi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LooiColors {
    val Bg = Color(0xFF000000)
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
            .background(Color.Black),
        content = content
    )
}
