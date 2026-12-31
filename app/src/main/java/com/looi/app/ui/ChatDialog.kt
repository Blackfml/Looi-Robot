package com.looi.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.looi.app.mic.MicCoordinator
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import com.looi.app.robot.RobotStage
import com.looi.app.robot.SpeechBubble
import com.looi.app.model.ChatMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val chatSuggestions = listOf(
    "Conte uma piada",
    "O que você lembra sobre mim?",
    "Estou triste",
    "Como está o clima?",
    "Vamos brincar?",
    "Boa noite"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatDialog(
    messages: List<ChatMessage>,
    mood: LooiMood,
    behavior: LooiBehavior?,
    phrase: String,
    thinking: Boolean,
    voiceNotice: String? = null,
    speaking: Boolean = false,
    preparingSpeech: Boolean = false,
    autoListenKey: Long = 0L,
    continuousConversation: Boolean = false,
    bargeIn: Boolean = true,
    onListeningChange: (Boolean) -> Unit = {},
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
    onRobotTap: () -> Unit = {},
    onRobotLongPress: () -> Unit = {},
    onRobotDoubleTap: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var voiceHint by remember { mutableStateOf<String?>(null) }
    var listenGeneration by remember { mutableIntStateOf(0) }
    var pendingVoiceReply by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val currentOnSend by rememberUpdatedState(onSend)
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    val recognizer = remember {
        runCatching {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                SpeechRecognizer.createSpeechRecognizer(context)
            } else {
                null
            }
        }.getOrNull()
    }

    val listenIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
    }

    fun sendText(raw: String, fromVoice: Boolean = false) {
        val text = raw.trim()
        if (text.isEmpty()) return
        if (listening) {
            listening = false
            listenGeneration++
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
        }
        input = ""
        partial = ""
        voiceHint = null
        if (fromVoice) pendingVoiceReply = true
        currentOnSend(text)
    }

    fun beginListening() {
        if ((speaking || preparingSpeech) && !bargeIn) {
            voiceHint = "Deixe o LOOI terminar de falar."
            return
        }
        val r = recognizer
        if (r == null) {
            Toast.makeText(
                context,
                "Reconhecimento de voz indisponível neste aparelho",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        listenGeneration++
        val gen = listenGeneration
        voiceHint = null
        partial = ""
        listening = true
        onListeningChange(true)
        scope.launch {
            val deadline = SystemClock.uptimeMillis() + 900L
            while (MicCoordinator.wakeMicHeld && SystemClock.uptimeMillis() < deadline) {
                delay(20L)
            }
            if (gen != listenGeneration || !listening) return@launch
            if (MicCoordinator.wakeMicHeld) {
                listening = false
                partial = ""
                voiceHint = "Microfone ainda ocupado. Tente de novo em instantes."
                return@launch
            }
            try {
                r.cancel()
            } catch (_: Exception) {
            }
            try {
                r.startListening(listenIntent)
            } catch (_: Exception) {
                if (gen == listenGeneration) {
                    listening = false
                    voiceHint = "Não consegui abrir o microfone."
                }
            }
        }
    }

    fun stopListening() {
        listenGeneration++
        listening = false
        partial = ""
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginListening()
        } else {
            voiceHint = "Preciso da permissão do microfone para te ouvir."
        }
    }

    fun toggleVoice() {
        if (listening) {
            stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun close() {
        listenGeneration++
        listening = false
        partial = ""
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
        onDismiss()
    }

    BackHandler(onBack = { close() })

    LaunchedEffect(listening) {
        onListeningChange(listening)
    }

    LaunchedEffect(autoListenKey) {
        if (autoListenKey > 0L && !listening) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) beginListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(messages.size, thinking, speaking, preparingSpeech) {
        if (pendingVoiceReply && !thinking && !speaking && !preparingSpeech) {
            val last = messages.lastOrNull()
            if (last != null && !last.fromUser) {
                pendingVoiceReply = false
                if (continuousConversation) {
                    delay(350L)
                    if (!listening) {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) beginListening()
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { onListeningChange(false) }
    }

    DisposableEffect(recognizer) {
        if (recognizer != null) {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!listening) return
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (text.isNotBlank()) partial = text
                }

                override fun onResults(results: Bundle?) {
                    if (!listening) {
                        partial = ""
                        return
                    }
                    listenGeneration++
                    listening = false
                    partial = ""
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    if (spoken.isNotEmpty()) {
                        sendText(spoken, fromVoice = true)
                    } else {
                        voiceHint = "Não entendi direitinho. Pode falar de novo?"
                    }
                }

                override fun onError(error: Int) {
                    if (error == SpeechRecognizer.ERROR_CLIENT) return
                    if (!listening) return
                    listenGeneration++
                    listening = false
                    partial = ""
                    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        try {
                            recognizer.cancel()
                        } catch (_: Exception) {
                        }
                    }
                    voiceHint = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Sem permissão do microfone."
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "Não entendi. Fala mais pertinho de mim?"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Sem conexão para reconhecer a voz. Tente digitar."
                        SpeechRecognizer.ERROR_AUDIO -> "Deu um probleminha no microfone."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "Microfone ocupado. Espere um instante e tente de novo."
                        else -> "Não consegui te ouvir agora. Tente de novo ou digite."
                    }
                }
            })
        }
        onDispose {
            try {
                recognizer?.cancel()
                recognizer?.destroy()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(messages.size, thinking, listening) {
        val extra = (if (thinking) 1 else 0) + (if (listening) 1 else 0)
        val count = messages.size + extra
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    val displayMood = if (listening || thinking) LooiMood.CURIOSO else mood
    val displayBehavior = if (listening) LooiBehavior.ATENTO else behavior
    val accent = if (listening) {
        LooiBehavior.ATENTO.accent
    } else {
        behavior?.accent ?: mood.accent
    }
    val displayPhrase = when {
        listening -> if (partial.isNotBlank()) partial else "Estou ouvindo... pode falar!"
        else -> phrase
    }
    val hint = when {
        listening -> "Toque no botão vermelho para parar"
        else -> voiceHint
    }

    val micPulse by rememberInfiniteTransition(label = "micPulse").animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseValue"
    )
    val micTint = if (listening) Color(0xFFFF7A90) else LooiColors.Cyan

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Conversar com o LOOI",
                        color = LooiColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            listening -> "Ouvindo você..."
                            thinking -> "Pensando..."
                            else -> "Humor: ${displayBehavior?.label ?: displayMood.label}"
                        },
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(LooiColors.Surface2)
                        .clickable { close() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar",
                        tint = LooiColors.TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (imeVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RobotStage(
                        mood = displayMood,
                        behavior = displayBehavior,
                        modifier = Modifier.size(width = 120.dp, height = 96.dp),
                        speaking = speaking,
                        onTap = onRobotTap,
                        onLongPress = onRobotLongPress,
                        onDoubleTap = onRobotDoubleTap
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        SpeechBubble(
                            phrase = displayPhrase,
                            accent = accent,
                            thinking = thinking && !listening,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (hint != null) {
                            Text(
                                text = hint,
                                color = if (listening) accent else LooiColors.TextMuted,
                                fontSize = 10.5.sp,
                                textAlign = TextAlign.Start,
                                maxLines = 2,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.9f)
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SpeechBubble(
                        phrase = displayPhrase,
                        accent = accent,
                        thinking = thinking && !listening,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RobotStage(
                        mood = displayMood,
                        behavior = displayBehavior,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        speaking = speaking,
                        onTap = onRobotTap,
                        onLongPress = onRobotLongPress,
                        onDoubleTap = onRobotDoubleTap
                    )
                    if (hint != null) {
                        Text(
                            text = hint,
                            color = if (listening) accent else LooiColors.TextMuted,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (imeVisible) 1f else 1.15f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = Color(0xFF0D1117),
                border = BorderStroke(1.dp, Color(0xFF1F2630))
            ) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .padding(top = 9.dp)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF2C3440))
                            .align(Alignment.CenterHorizontally)
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(messages, key = { it.id }) { message ->
                            MessageBubble(message = message, accent = accent)
                        }
                        if (thinking && !listening) {
                            item(key = "typing") {
                                ThinkingBubble(accent = accent, text = "LOOI está pensando...")
                            }
                        }
                        if (listening) {
                            item(key = "listening") {
                                ThinkingBubble(
                                    accent = accent,
                                    text = if (partial.isNotBlank()) "Ouvindo: $partial" else "LOOI está ouvindo..."
                                )
                            }
                        }
                    }
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 9.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(chatSuggestions) { suggestion ->
                            Surface(
                                onClick = { sendText(suggestion) },
                                shape = RoundedCornerShape(50),
                                color = LooiColors.Surface2,
                                border = BorderStroke(1.dp, LooiColors.Stroke)
                            ) {
                                Text(
                                    text = suggestion,
                                    color = LooiColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    if (voiceNotice != null) {
                        Text(
                            text = voiceNotice,
                            color = LooiColors.Amber,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (listening) {
                                        micTint.copy(alpha = 0.16f + 0.24f * micPulse)
                                    } else {
                                        LooiColors.Surface2
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (listening) {
                                        micTint.copy(alpha = 0.55f + 0.45f * micPulse)
                                    } else {
                                        LooiColors.Stroke
                                    },
                                    shape = CircleShape
                                )
                                .clickable { toggleVoice() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (listening) "Parar de ouvir" else "Falar por voz",
                                tint = micTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text(
                                    text = "Digite ou fale...",
                                    color = LooiColors.TextMuted,
                                    fontSize = 14.sp
                                )
                            },
                            textStyle = TextStyle(color = LooiColors.TextPrimary, fontSize = 14.sp),
                            shape = RoundedCornerShape(22.dp),
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LooiColors.TextPrimary,
                                unfocusedTextColor = LooiColors.TextPrimary,
                                cursorColor = LooiColors.Cyan,
                                focusedContainerColor = LooiColors.Surface1,
                                unfocusedContainerColor = LooiColors.Surface1,
                                focusedBorderColor = LooiColors.Cyan.copy(alpha = 0.75f),
                                unfocusedBorderColor = LooiColors.Stroke,
                                focusedPlaceholderColor = LooiColors.TextMuted,
                                unfocusedPlaceholderColor = LooiColors.TextMuted
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendText(input) })
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (input.isNotBlank()) {
                                        Brush.linearGradient(listOf(Color(0xFF6FF4FF), Color(0xFF3FA9FF)))
                                    } else {
                                        androidx.compose.ui.graphics.SolidColor(LooiColors.Surface2)
                                    }
                                )
                                .clickable(enabled = input.isNotBlank()) { sendText(input) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
                                contentDescription = "Enviar",
                                tint = if (input.isNotBlank()) LooiColors.Ink else LooiColors.TextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingBubble(
    accent: Color,
    text: String = "LOOI está pensando..."
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(LooiColors.Surface2)
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        Spacer(Modifier.width(8.dp))
        val shape = RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomEnd = 18.dp,
            bottomStart = 6.dp
        )
        Box(
            modifier = Modifier
                .clip(shape)
                .background(LooiColors.Surface2)
                .border(1.dp, LooiColors.Stroke, shape)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = text,
                color = accent,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    accent: Color
) {
    if (message.fromUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            val shape = RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
            Box(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(Color(0xFF6FF4FF), Color(0xFF3FA9FF))))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.text,
                    color = LooiColors.Ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(LooiColors.Surface2)
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Spacer(Modifier.width(8.dp))
            val shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomEnd = 18.dp,
                bottomStart = 6.dp
            )
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(shape)
                    .background(LooiColors.Surface2)
                    .border(1.dp, LooiColors.Stroke, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.text,
                    color = LooiColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}
