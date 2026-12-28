package com.looi.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import com.looi.app.robot.MiniFace
import com.looi.app.robot.RobotStage
import com.looi.app.robot.SpeechBubble

enum class LooiTab(val label: String, val icon: ImageVector) {
    ROBOT("Robô", Icons.Rounded.SmartToy),
    MEMORIES("Memórias", Icons.Rounded.Psychology),
    AGENDA("Agenda", Icons.Rounded.Event),
    SETTINGS("Config", Icons.Rounded.Settings)
}

@Composable
fun LooiTopBar(
    mood: LooiMood,
    behavior: LooiBehavior?,
    muted: Boolean,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = behavior?.label ?: mood.label
    val accent = behavior?.accent ?: mood.accent
    val pulse by rememberInfiniteTransition(label = "logoPulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1D2734), Color(0xFF0A0E14))))
                .border(1.dp, LooiColors.Stroke, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(27.dp)) {
                val w = size.width
                val h = size.height
                val eyeW = w * 0.23f
                val eyeH = h * 0.44f
                for (cx in listOf(w * 0.30f, w * 0.70f)) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(LooiColors.Cyan, LooiColors.CyanDeep),
                            startY = h * 0.24f,
                            endY = h * 0.24f + eyeH
                        ),
                        topLeft = Offset(cx - eyeW / 2f, h * 0.24f),
                        size = Size(eyeW, eyeH),
                        cornerRadius = CornerRadius(eyeW / 2f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = eyeW * 0.16f,
                        center = Offset(cx - eyeW * 0.15f, h * 0.24f + eyeH * 0.22f)
                    )
                }
                drawArc(
                    color = LooiColors.Cyan,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.33f, h * 0.60f),
                    size = Size(w * 0.34f, h * 0.30f),
                    style = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "LOOI",
                    color = LooiColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(LooiColors.Orange)
                )
            }
            Text(
                text = "Robô de companhia",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(LooiColors.Surface1)
                .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.45f + 0.55f * pulse))
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = LooiColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(LooiColors.Surface1)
                .border(1.dp, LooiColors.Stroke, CircleShape)
                .clickable(onClick = onToggleMute),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                contentDescription = if (muted) "Ativar voz" else "Silenciar",
                tint = if (muted) LooiColors.TextMuted else LooiColors.Cyan,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun HomeScreen(
    mood: LooiMood,
    behavior: LooiBehavior?,
    phrase: String,
    thinking: Boolean,
    onSelectMood: (LooiMood) -> Unit,
    onTriggerBehavior: (LooiBehavior) -> Unit,
    onRobotTap: () -> Unit,
    onRobotLongPress: () -> Unit,
    onRobotDoubleTap: () -> Unit,
    onJoke: () -> Unit,
    onCarinho: () -> Unit,
    onWeather: () -> Unit,
    onTalk: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = behavior?.accent ?: mood.accent
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SpeechBubble(
            phrase = phrase,
            accent = accent,
            thinking = thinking,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp)
        )
        RobotStage(
            mood = mood,
            behavior = behavior,
            modifier = Modifier
                .fillMaxWidth()
                .height(292.dp),
            onTap = onRobotTap,
            onLongPress = onRobotLongPress,
            onDoubleTap = onRobotDoubleTap
        )
        Text(
            text = "Toque: carinho  •  Segure: provocar  •  2 toques: susto",
            color = LooiColors.TextMuted,
            fontSize = 10.5.sp,
            letterSpacing = 0.2.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
        )
        SectionHeader(title = "Humor", trailing = "12 humores")
        MoodSection(
            selected = mood,
            behaviorActive = behavior != null,
            onSelect = onSelectMood
        )
        SectionHeader(title = "Comportamentos", trailing = "8 jeitos de ser")
        BehaviorSection(active = behavior, onTrigger = onTriggerBehavior)
        QuickActions(
            onTalk = onTalk,
            onJoke = onJoke,
            onCarinho = onCarinho,
            onWeather = onWeather,
            modifier = Modifier.padding(bottom = 14.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 7.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = LooiColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.weight(1f))
        if (trailing != null) {
            Text(
                text = trailing,
                color = LooiColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun MoodSection(
    selected: LooiMood,
    behaviorActive: Boolean,
    onSelect: (LooiMood) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(LooiMood.entries) { item ->
            MoodCard(
                mood = item,
                selected = item == selected && !behaviorActive,
                onClick = { onSelect(item) }
            )
        }
    }
}

@Composable
private fun MoodCard(
    mood: LooiMood,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .width(74.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(62.dp)
        ) {
            MiniFace(
                style = mood.style,
                eye = mood.eye,
                eyeBase = mood.eyeBase,
                accent = mood.accent,
                effect = mood.effect,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
            )
            if (selected) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(mood.accent.copy(alpha = 0.07f))
                        .border(1.6.dp, mood.accent, shape)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = mood.label,
            color = if (selected) LooiColors.TextPrimary else LooiColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun BehaviorSection(
    active: LooiBehavior?,
    onTrigger: (LooiBehavior) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(LooiBehavior.entries) { item ->
            val isActive = active == item
            val shape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(if (isActive) item.accent.copy(alpha = 0.18f) else LooiColors.Surface1)
                    .border(
                        width = 1.dp,
                        color = if (isActive) item.accent.copy(alpha = 0.85f) else LooiColors.Stroke,
                        shape = shape
                    )
                    .clickable { onTrigger(item) }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) item.accent else LooiColors.TextMuted.copy(alpha = 0.6f)
                        )
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = item.label,
                    color = if (isActive) LooiColors.TextPrimary else LooiColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun QuickActions(
    onTalk: () -> Unit,
    onJoke: () -> Unit,
    onCarinho: () -> Unit,
    onWeather: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val shape = RoundedCornerShape(17.dp)
        Row(
            modifier = Modifier
                .weight(1.35f)
                .height(50.dp)
                .clip(shape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF6FF4FF), Color(0xFF3FA9FF))))
                .clickable(onClick = onTalk)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ChatBubble,
                contentDescription = null,
                tint = LooiColors.Ink,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Falar",
                color = LooiColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
        QuickAction(
            icon = Icons.Rounded.SentimentVerySatisfied,
            label = "Piada",
            tint = LooiColors.Amber,
            onClick = onJoke,
            modifier = Modifier.weight(1f)
        )
        QuickAction(
            icon = Icons.Rounded.Favorite,
            label = "Carinho",
            tint = LooiColors.Pink,
            onClick = onCarinho,
            modifier = Modifier.weight(1f)
        )
        QuickAction(
            icon = Icons.Rounded.WbSunny,
            label = "Clima",
            tint = LooiColors.Cyan,
            onClick = onWeather,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(17.dp)
    Column(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(LooiColors.Surface1)
            .border(1.dp, LooiColors.Stroke, shape)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = LooiColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun LooiBottomBar(
    selected: LooiTab,
    onSelect: (LooiTab) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = Color(0xF20C0F14),
        border = BorderStroke(1.dp, Color(0xFF1D232C))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LooiTab.entries.forEach { tab ->
                val isSelected = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isSelected) LooiColors.Cyan.copy(alpha = 0.14f) else Color.Transparent
                            )
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (isSelected) LooiColors.Cyan else LooiColors.TextMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        color = if (isSelected) LooiColors.TextPrimary else LooiColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
