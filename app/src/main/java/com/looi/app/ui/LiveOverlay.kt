package com.looi.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

@Composable
internal fun LiveOverlay(
    status: String,
    elapsedSec: Int,
    amplitude: Float,
    userText: String,
    aiText: String,
    onStop: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "liveWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    BackHandler(onBack = onStop)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50A0712)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(LooiColors.Pink))
                Spacer(Modifier.width(8.dp))
                Text("MODO AO VIVO", color = LooiColors.Pink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                Spacer(Modifier.weight(1f))
                Text(String.format(java.util.Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60), color = LooiColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(status.ifBlank { "Conectando..." }, color = LooiColors.TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            Spacer(Modifier.weight(0.6f))
            Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                val bars = 25
                val gap = size.width / (bars * 1.7f)
                val barWidth = gap * 0.7f
                for (i in 0 until bars) {
                    val wave = abs(sin(phase + i * 0.62f)).toFloat()
                    val center = 1f - abs(i - (bars - 1) / 2f) / ((bars - 1) / 2f)
                    val h = size.height * (0.10f + 0.62f * amplitude.coerceIn(0f, 1f) * (0.35f + 0.65f * wave) * (0.45f + 0.55f * center))
                    val x = i * (barWidth + gap) + gap
                    drawRoundRect(
                        color = Color(0xFFFF6E9C).copy(alpha = 0.55f + 0.4f * wave),
                        topLeft = Offset(x, (size.height - h) / 2f),
                        size = androidx.compose.ui.geometry.Size(barWidth, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                    )
                }
            }
            Spacer(Modifier.weight(0.6f))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (userText.isNotBlank()) {
                    Text("VOCÊ", color = LooiColors.TextMuted, fontSize = 10.sp, letterSpacing = 1.4.sp, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text(userText, color = LooiColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                }
                Text("LOOI", color = LooiColors.Pink, fontSize = 10.sp, letterSpacing = 1.4.sp, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(
                    aiText.ifBlank { if (userText.isBlank()) "Pode falar que eu escuto. Estou aqui do seu lado." else "..." },
                    color = LooiColors.TextPrimary,
                    fontSize = 18.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.weight(0.5f))
            V3PrimaryButton("Encerrar", modifier = Modifier.fillMaxWidth(), accent = LooiColors.Pink) { onStop() }
            Spacer(Modifier.height(6.dp))
            Text("Toque para encerrar ou use o botão voltar. O LOOI para de escutar quando você encerra.", color = LooiColors.TextMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }
}
