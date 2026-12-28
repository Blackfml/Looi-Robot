package com.looi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.model.EconomyMode
import com.looi.app.model.LooiSettings
import com.looi.app.model.UsageInfo
import com.looi.app.viewmodel.KeyTestResult
import java.util.Locale

private val SuccessGreen = Color(0xFF5CE08A)

@Composable
fun SettingsScreen(
    settings: LooiSettings,
    usage: UsageInfo,
    testing: Boolean,
    testResult: KeyTestResult?,
    aiError: String?,
    conversationCount: Int,
    onSaveApiKey: (String) -> Unit,
    onTestKey: (String) -> Unit,
    onClearTestResult: () -> Unit,
    onUserNameChange: (String) -> Unit,
    onAiEnabledChange: (Boolean) -> Unit,
    onProactivityChange: (Boolean) -> Unit,
    onCharonChange: (Boolean) -> Unit,
    onEconomyChange: (EconomyMode) -> Unit,
    onResetUsage: () -> Unit,
    onClearAiError: () -> Unit,
    onClearConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    var keyDraft by rememberSaveable(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var justSaved by remember(settings.apiKey) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(LooiColors.Orange.copy(alpha = 0.13f))
                    .border(1.dp, LooiColors.Orange.copy(alpha = 0.30f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = LooiColors.Orange,
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Configurações",
                    color = LooiColors.TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Cérebro, voz e economia de tokens",
                    color = LooiColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        SettingsCard {
            SectionLabel("CÉREBRO GEMINI")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Chave da API Gemini",
                    color = LooiColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                val statusColor = when {
                    settings.hasKey -> SuccessGreen
                    else -> LooiColors.TextMuted
                }
                Text(
                    text = if (settings.hasKey) "configurada" else "sem chave",
                    color = statusColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            val fieldShape = RoundedCornerShape(16.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(fieldShape)
                        .background(LooiColors.Surface2)
                        .border(1.dp, LooiColors.Stroke, fieldShape)
                        .padding(horizontal = 13.dp, vertical = 12.dp)
                ) {
                    if (keyDraft.isEmpty()) {
                        Text(
                            text = "Cole aqui a chave AIza...",
                            color = LooiColors.TextMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = keyDraft,
                        onValueChange = {
                            keyDraft = it
                            justSaved = false
                            onClearTestResult()
                        },
                        textStyle = TextStyle(
                            color = LooiColors.TextPrimary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(LooiColors.Cyan),
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            onSaveApiKey(keyDraft)
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(LooiColors.Surface2)
                        .border(1.dp, LooiColors.Stroke, CircleShape)
                        .clickable { showKey = !showKey },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showKey) "Esconder chave" else "Mostrar chave",
                        tint = if (showKey) LooiColors.Cyan else LooiColors.TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = "Crie sua chave gratuita em aistudio.google.com/apikey. Ela fica salva só neste aparelho.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(11.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val btnShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(btnShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF6FF4FF), Color(0xFF3FA9FF))))
                        .clickable {
                            onSaveApiKey(keyDraft)
                            justSaved = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (justSaved) "Salvo!" else "Salvar",
                        color = LooiColors.Ink,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(btnShape)
                        .background(LooiColors.Surface2)
                        .border(1.dp, LooiColors.Cyan.copy(alpha = 0.45f), btnShape)
                        .clickable(enabled = !testing) { onTestKey(keyDraft) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (testing) "Testando..." else "Testar chave",
                        color = if (testing) LooiColors.TextMuted else LooiColors.Cyan,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            testResult?.let { result ->
                Spacer(Modifier.height(10.dp))
                val tint = if (result.ok) SuccessGreen else Color(0xFFFF6472)
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = result.message,
                        color = tint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            aiError?.let { error ->
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LooiColors.Orange.copy(alpha = 0.10f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = LooiColors.Amber,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Último aviso da IA",
                            color = LooiColors.TextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = error,
                            color = LooiColors.TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "OK",
                        color = LooiColors.Orange,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onClearAiError)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard {
            SectionLabel("PERSONALIDADE E VOZ")
            ToggleRow(
                title = "Cérebro IA ativo",
                subtitle = "Respostas com Gemini, memória automática e conversa de verdade",
                checked = settings.aiEnabled,
                onChange = onAiEnabledChange
            )
            CardDivider()
            ToggleRow(
                title = "Vida própria",
                subtitle = "Falas e pensamentos espontâneos quando você fica um tempo quieto",
                checked = settings.proactivity,
                onChange = onProactivityChange
            )
            CardDivider()
            ToggleRow(
                title = "Voz do Charon (Gemini TTS)",
                subtitle = "Voz mais natural. Frases repetidas ficam em cache e não gastam chamadas",
                checked = settings.charonVoice,
                onChange = onCharonChange
            )
            if (!settings.hasKey) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Sem chave, o LOOI usa as respostas e a voz local do aparelho.",
                    color = LooiColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard {
            SectionLabel("ECONOMIA DE TOKENS")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EconomyMode.entries.forEach { mode ->
                    EconomyOption(
                        mode = mode,
                        selected = settings.economy == mode,
                        onClick = { onEconomyChange(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = settings.economy.description,
                color = LooiColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "Texto e voz dividem o mesmo limite diário. Pensamentos espontâneos só acontecem enquanto há 25% de folga.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard {
            SectionLabel("USO DE HOJE")
            val limit = settings.economy.dailyCallLimit.coerceAtLeast(1)
            val remaining = (limit - usage.calls).coerceAtLeast(0)
            val fraction = (usage.calls.toFloat() / limit).coerceIn(0f, 1f)
            val barColor = when {
                fraction >= 1f -> Color(0xFFFF6472)
                fraction >= 0.75f -> LooiColors.Amber
                else -> LooiColors.Cyan
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${usage.calls} de $limit chamadas",
                    color = LooiColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$remaining restantes",
                    color = barColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(9.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(LooiColors.Surface2)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.7f), barColor)))
                )
            }
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth()) {
                UsageStat(label = "Tokens enviados", value = usage.tokensIn, modifier = Modifier.weight(1f))
                UsageStat(label = "Tokens recebidos", value = usage.tokensOut, modifier = Modifier.weight(1f))
                UsageStat(label = "Total", value = usage.tokensTotal, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Zerar contagem de hoje",
                color = LooiColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(LooiColors.Surface2)
                    .border(1.dp, LooiColors.Stroke, RoundedCornerShape(50))
                    .clickable(onClick = onResetUsage)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard {
            SectionLabel("SOBRE VOCÊ")
            Text(
                text = "Seu nome",
                color = LooiColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(7.dp))
            val nameShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(nameShape)
                    .background(LooiColors.Surface2)
                    .border(1.dp, LooiColors.Stroke, nameShape)
                    .padding(horizontal = 13.dp, vertical = 12.dp)
            ) {
                if (settings.userName.isEmpty()) {
                    Text(
                        text = "Como você quer ser chamado?",
                        color = LooiColors.TextMuted,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = settings.userName,
                    onValueChange = onUserNameChange,
                    textStyle = TextStyle(color = LooiColors.TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(LooiColors.Cyan),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "O LOOI chama você assim e também aprende o nome quando você conta na conversa.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Histórico de conversas",
                        color = LooiColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "$conversationCount mensagens salvas (máx. 400). Os fatos aprendidos continuam guardados.",
                        color = LooiColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Limpar",
                    color = LooiColors.Orange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LooiColors.Orange.copy(alpha = 0.12f))
                        .clickable(enabled = conversationCount > 0, onClick = onClearConversation)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        Spacer(Modifier.height(26.dp))
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LooiColors.Surface1)
            .border(1.dp, LooiColors.Stroke, shape)
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = LooiColors.TextMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(bottom = 9.dp)
    )
}

@Composable
private fun CardDivider() {
    Box(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(LooiColors.Stroke)
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        ) {
            Text(
                text = title,
                color = LooiColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = LooiColors.TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LooiColors.Ink,
                checkedTrackColor = LooiColors.Cyan,
                checkedBorderColor = LooiColors.Cyan,
                uncheckedThumbColor = LooiColors.TextMuted,
                uncheckedTrackColor = LooiColors.Surface2,
                uncheckedBorderColor = LooiColors.Stroke
            )
        )
    }
}

@Composable
private fun EconomyOption(
    mode: EconomyMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) LooiColors.Cyan.copy(alpha = 0.14f) else LooiColors.Surface2)
            .border(1.dp, if (selected) LooiColors.Cyan.copy(alpha = 0.75f) else LooiColors.Stroke, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = mode.label,
            color = if (selected) LooiColors.TextPrimary else LooiColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${mode.dailyCallLimit}/dia",
            color = if (selected) LooiColors.Cyan else LooiColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun UsageStat(
    label: String,
    value: Int,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = String.format(Locale("pt", "BR"), "%,d", value),
            color = LooiColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            color = LooiColors.TextMuted,
            fontSize = 10.5.sp,
            maxLines = 1
        )
    }
}
