package com.looi.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.R
import com.looi.app.model.PcConnectionState
import com.looi.app.robot.LooiFaceStage
import com.looi.app.robot.faceStateFor
import com.looi.app.screen.PhoneScreenCapture
import com.looi.app.sensors.SensorBridge
import com.looi.app.viewmodel.LooiViewModel
import com.looi.app.wake.WakeConversationStage
import kotlinx.coroutines.delay

@Composable
fun LooiApp(
    vm: LooiViewModel,
    openTabRequest: String? = null,
    onOpenTabHandled: () -> Unit = {},
    reminderRequest: String? = null,
    onReminderHandled: () -> Unit = {},
    openChatRequest: Boolean = false,
    onOpenChatHandled: () -> Unit = {}
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    if (!settings.onboardingDone) {
        OnboardingScreen(vm)
        return
    }

    val mood by vm.mood.collectAsStateWithLifecycle()
    val behavior by vm.behavior.collectAsStateWithLifecycle()
    val phrase by vm.phrase.collectAsStateWithLifecycle()
    val speaking by vm.speaking.collectAsStateWithLifecycle()
    val speakingAmplitude by vm.speakingAmplitude.collectAsStateWithLifecycle()
    val thinking by vm.thinking.collectAsStateWithLifecycle()
    val liveActive by vm.liveActive.collectAsStateWithLifecycle()
    val liveAmplitude by vm.liveAmplitude.collectAsStateWithLifecycle()
    val liveStatus by vm.liveStatus.collectAsStateWithLifecycle()
    val liveUserText by vm.liveUserText.collectAsStateWithLifecycle()
    val liveAiText by vm.liveAiText.collectAsStateWithLifecycle()
    val liveError by vm.liveError.collectAsStateWithLifecycle()
    val liveElapsed by vm.liveElapsed.collectAsStateWithLifecycle()
    val visionGaze by vm.visionGaze.collectAsStateWithLifecycle()
    val sensorGaze by vm.sensorGaze.collectAsStateWithLifecycle()
    val wink by vm.wink.collectAsStateWithLifecycle()
    val winkLeft by vm.winkLeft.collectAsStateWithLifecycle()
    val winkRight by vm.winkRight.collectAsStateWithLifecycle()
    val dizzy by vm.dizzy.collectAsStateWithLifecycle()
    val autoNight by vm.autoNight.collectAsStateWithLifecycle()
    val muted by vm.muted.collectAsStateWithLifecycle()
    val batteryPercent by vm.batteryPercent.collectAsStateWithLifecycle()
    val photoCountdown by vm.photoCountdown.collectAsStateWithLifecycle()
    val chatListening by vm.chatListening.collectAsStateWithLifecycle()
    val wakeStage by vm.wakeConversationStage.collectAsStateWithLifecycle()
    val wakePartial by vm.wakeConversationPartial.collectAsStateWithLifecycle()
    val ttsGenerating by vm.ttsGenerating.collectAsStateWithLifecycle()
    val musicPlaying by vm.music.playing.collectAsStateWithLifecycle()
    val pcState by vm.pcBridge.state.collectAsStateWithLifecycle()
    val aiError by vm.aiError.collectAsStateWithLifecycle()
    val voiceNotice by vm.voiceNotice.collectAsStateWithLifecycle()
    val wakeNotice by vm.wakeNotice.collectAsStateWithLifecycle()
    val activeChallenge by vm.activeChallenge.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var section by rememberSaveable { mutableStateOf<LooiSectionV3?>(null) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var boxTab by rememberSaveable { mutableIntStateOf(BOX_TAB_MEMORIES) }
    var configTab by rememberSaveable { mutableIntStateOf(CONFIG_TAB_SETTINGS) }
    var chatOpen by rememberSaveable { mutableStateOf(false) }
    var autoListenKey by remember { mutableLongStateOf(0L) }
    var hintVisible by remember { mutableStateOf(true) }
    var permTick by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    fun requestAppPermissions() {
        val list = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        runCatching { permissionLauncher.launch(list.toTypedArray()) }
    }
    val hasCamera = remember(permTick, settings.cameraEnabled) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val hasMic = remember(permTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    val musicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            vm.setMusicUris(uris)
        }
    }
    val screenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            vm.startPhoneScreenObservation(result.resultCode, data)
        } else {
            Toast.makeText(context, "Compartilhamento de tela cancelado.", Toast.LENGTH_SHORT).show()
        }
    }

    fun lookAtPhoneScreen() {
        if (PhoneScreenCapture.isActive()) {
            vm.lookAtPhoneScreen()
            return
        }
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            Toast.makeText(context, "Este aparelho não oferece captura de tela.", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching { screenLauncher.launch(manager.createScreenCaptureIntent()) }
            .onFailure { Toast.makeText(context, "Não consegui abrir a autorização de tela.", Toast.LENGTH_SHORT).show() }
    }

    fun closeOverlays() {
        menuOpen = false
        section = null
    }
    fun openChatWithAudio() {
        if (wakeStage != WakeConversationStage.IDLE) vm.cancelWakeConversation()
        closeOverlays()
        chatOpen = true
        autoListenKey = System.currentTimeMillis()
    }
    fun openChatTyped() {
        if (wakeStage != WakeConversationStage.IDLE) vm.cancelWakeConversation()
        closeOverlays()
        chatOpen = true
        autoListenKey = 0L
    }
    fun openSection(target: LooiSectionV3, tab: Int = 0) {
        section = target
        menuOpen = false
        when (target) {
            LooiSectionV3.BOX -> boxTab = tab.coerceIn(BOX_TAB_MEMORIES, BOX_TAB_MUSIC)
            LooiSectionV3.CONFIG -> configTab = if (tab == CONFIG_TAB_PC) CONFIG_TAB_PC else CONFIG_TAB_SETTINGS
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        delay(7000)
        hintVisible = false
    }
    LaunchedEffect(openTabRequest) {
        if (!openTabRequest.isNullOrBlank()) {
            val target = resolveOpenTabSection(openTabRequest)
            if (target != null) {
                openSection(target.section, target.tab)
            } else {
                closeOverlays()
            }
            onOpenTabHandled()
        }
    }
    LaunchedEffect(reminderRequest) {
        if (!reminderRequest.isNullOrBlank()) {
            Toast.makeText(context, "Lembrete: $reminderRequest", Toast.LENGTH_LONG).show()
            onReminderHandled()
        }
    }
    LaunchedEffect(openChatRequest) {
        if (openChatRequest) {
            openChatTyped()
            onOpenChatHandled()
        }
    }
    LaunchedEffect(wakeStage) {
        if (wakeStage != WakeConversationStage.IDLE && !chatOpen) {
            closeOverlays()
        }
    }
    LaunchedEffect(liveActive) {
        if (liveActive) {
            chatOpen = false
            closeOverlays()
        }
    }
    LaunchedEffect(chatOpen) {
        vm.setChatActive(chatOpen)
    }
    LaunchedEffect(section, configTab) {
        if (section == LooiSectionV3.CONFIG && configTab == CONFIG_TAB_SETTINGS) vm.refreshUsage()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.onAppForeground(true)
                Lifecycle.Event.ON_STOP -> vm.onAppForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        vm.onAppForeground(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.onAppForeground(false)
        }
    }

    BackHandler(enabled = !chatOpen && !liveActive && (section != null || menuOpen)) {
        if (section != null) {
            section = null
            menuOpen = true
        } else {
            menuOpen = false
        }
    }

    SensorBridge(
        onDarkChanged = vm::onSensorDark,
        onProximityNear = vm::onSensorProximityNear,
        onShake = vm::onSensorShake,
        onTilt = vm::onSensorTilt,
        onPowerConnected = vm::onPowerConnected,
        onBatteryLevel = vm::onBatteryLevel
    )

    val nightIndicators = settings.nightMode || autoNight
    val wakeActive = wakeStage != WakeConversationStage.IDLE
    val wakeListening = wakeStage == WakeConversationStage.LISTENING || wakeStage == WakeConversationStage.FOLLOW_UP
    val faceState = faceStateFor(
        mood = mood,
        behavior = behavior,
        speaking = speaking,
        listening = chatListening || wakeListening,
        thinking = thinking,
        ttsGenerating = ttsGenerating,
        liveActive = liveActive,
        liveAmplitude = liveAmplitude,
        wink = wink,
        winkLeft = winkLeft,
        winkRight = winkRight,
        dizzy = dizzy,
        musicPlaying = musicPlaying
    )
    val faceGaze = visionGaze?.let { Offset(it.x, -it.y) } ?: Offset(sensorGaze.x, -sensorGaze.y)
    val faceSubtitle = when {
        liveActive && liveAiText.isNotBlank() -> liveAiText
        wakeActive && wakeListening -> when {
            wakePartial.isNotBlank() -> wakePartial
            wakeStage == WakeConversationStage.FOLLOW_UP -> "Pode continuar falando..."
            else -> "Estou te ouvindo..."
        }
        speaking || behavior != null -> phrase.takeIf { it.isNotBlank() }
        else -> null
    }
    val currentSection = section
    val statusLine = buildString {
        append(behavior?.label ?: mood.label)
        if (thinking) append(" • pensando...")
        if (liveActive) append(" • ao vivo")
        if (settings.discreetMode) append(" • discreto")
        if (wakeActive) append(" • voz")
        if (nightIndicators) append(" • noite")
        if (pcState == PcConnectionState.CONNECTED) append(" • PC conectado")
        if (muted) append(" • mudo")
        batteryPercent?.let { append(" • $it%") }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (settings.cameraEnabled && hasCamera) {
            CameraHost(vm.cameraController, Modifier.fillMaxSize())
        }
        LooiFaceStage(
            state = faceState,
            modifier = Modifier.fillMaxSize(),
            amplitude = if (liveActive) liveAmplitude else speakingAmplitude,
            gaze = faceGaze,
            subtitle = faceSubtitle,
            micActive = chatListening || wakeActive || thinking || liveActive || speaking || ttsGenerating,
            onTap = {
                if (!wakeActive) {
                    vm.wakeFromStandby()
                    section = null
                    menuOpen = true
                }
            },
            onTapEye = vm::onTapEye,
            onLongPress = vm::onRobotLongPress,
            onPetTop = vm::onRobotTap,
            onDoubleTap = vm::onRobotDoubleTap,
            onSwipeUp = { openChatWithAudio() }
        )

        if (hintVisible && !menuOpen && currentSection == null && !liveActive && !wakeActive && photoCountdown == null) {
            Text(
                text = stringResource(R.string.home_hint),
                color = Color(0xFF3A556E),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            )
        }

        if (activeChallenge != null && !liveActive && !menuOpen && currentSection == null) {
            val label = if (activeChallenge == "SORRISO") "DESAFIO: mostre um sorrisão!" else "DESAFIO: não pisque!"
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC2B1C0A))
                    .border(1.dp, LooiColors.Amber.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(label, color = LooiColors.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
        }

        if (currentSection != null) {
            LooiSectionChrome(
                onBack = {
                    section = null
                    menuOpen = true
                }
            ) {
                when (currentSection) {
                    LooiSectionV3.CONFIG -> ConfigHubScreen(vm, configTab, Modifier.fillMaxSize())
                    LooiSectionV3.CAMERA -> CameraV3Screen(
                        vm = vm,
                        hasCamera = hasCamera,
                        onPermissions = { requestAppPermissions() },
                        onLookScreen = { lookAtPhoneScreen() },
                        modifier = Modifier.fillMaxSize()
                    )
                    LooiSectionV3.GAMES -> GamesV3Screen(vm, hasCamera, Modifier.fillMaxSize())
                    LooiSectionV3.CLOCK -> AgendaV3Screen(vm, Modifier.fillMaxSize())
                    LooiSectionV3.BOX -> BoxV3Screen(
                        vm = vm,
                        initialTab = boxTab,
                        onPickMusic = {
                            runCatching { musicLauncher.launch(arrayOf("audio/*")) }
                                .onFailure { Toast.makeText(context, "Não consegui abrir o seletor de músicas.", Toast.LENGTH_SHORT).show() }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    LooiSectionV3.PERSONALIZATION -> PersonalizationV3Screen(vm, Modifier.fillMaxSize())
                }
            }
        } else if (menuOpen) {
            LooiHomeMenu(
                looiName = settings.looiName,
                statusLine = statusLine,
                liveEnabled = settings.aiReady && hasMic && !liveActive,
                onClose = { menuOpen = false },
                onChat = { openChatTyped() },
                onLive = { vm.startLive() },
                onSelect = { openSection(it) }
            )
        }

        if (photoCountdown != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(photoCountdown.toString(), color = LooiColors.Pink, fontSize = 96.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Sorria! Preparando a foto...", color = LooiColors.TextPrimary, fontSize = 14.sp)
                }
            }
        }

        val banner: Triple<String, Color, () -> Unit>? = when {
            !liveError.isNullOrBlank() && !liveActive -> Triple(liveError ?: "", LooiColors.Orange, vm::clearLiveError)
            !aiError.isNullOrBlank() -> Triple(aiError ?: "", LooiColors.Orange, vm::clearAiError)
            !voiceNotice.isNullOrBlank() -> Triple(voiceNotice ?: "", LooiColors.Amber, vm::clearVoiceNotice)
            !wakeNotice.isNullOrBlank() -> Triple(wakeNotice ?: "", LooiColors.Amber, vm::clearWakeNotice)
            else -> null
        }
        if (banner != null && !liveActive && !chatOpen && !menuOpen && currentSection == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE17120A))
                    .border(1.dp, banner.second.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(banner.first, color = LooiColors.TextPrimary, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = banner.third) { Text("OK", color = banner.second, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (wakeActive && !chatOpen && !liveActive) {
            val wakeDetail = when {
                wakeListening && wakePartial.isNotBlank() -> "Ouvindo: $wakePartial"
                wakeStage == WakeConversationStage.FOLLOW_UP -> "Conversa contínua por alguns segundos"
                wakeStage == WakeConversationStage.LISTENING -> "Diga o que você quer, sem repetir a palavra-chave"
                wakeStage == WakeConversationStage.BUSY && settings.bargeIn -> "Toque em Falar agora para interromper"
                else -> null
            }
            val wakeTitle = when (wakeStage) {
                WakeConversationStage.LISTENING -> "Estou te ouvindo..."
                WakeConversationStage.FOLLOW_UP -> "Pode continuar falando..."
                WakeConversationStage.BUSY -> when {
                    thinking -> "Pensando..."
                    ttsGenerating -> "Preparando a voz..."
                    speaking -> "LOOI está falando..."
                    else -> "Preparando resposta..."
                }
                WakeConversationStage.IDLE -> ""
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .widthIn(max = 520.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xEE0D1620),
                border = BorderStroke(1.dp, LooiColors.Cyan.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = wakeTitle,
                            color = LooiColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (wakeDetail != null) {
                            Text(
                                text = wakeDetail,
                                color = LooiColors.TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                maxLines = 2
                            )
                        }
                    }
                    if (wakeStage == WakeConversationStage.BUSY && settings.bargeIn) {
                        TextButton(onClick = { vm.interruptWakeSpeaking() }) {
                            Text("Falar agora", color = LooiColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = { vm.cancelWakeConversation() }) {
                        Text("Cancelar", color = LooiColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        if (liveActive) {
            LiveOverlay(
                status = liveStatus,
                elapsedSec = liveElapsed,
                amplitude = liveAmplitude,
                userText = liveUserText,
                aiText = liveAiText,
                onStop = { vm.stopLive() }
            )
        }

        if (chatOpen) {
            ChatDialog(
                messages = messages,
                mood = mood,
                behavior = behavior,
                phrase = phrase,
                thinking = thinking,
                voiceNotice = voiceNotice,
                speaking = speaking,
                preparingSpeech = ttsGenerating,
                autoListenKey = autoListenKey,
                continuousConversation = settings.continuousConversation,
                bargeIn = settings.bargeIn,
                onListeningChange = { listening ->
                    vm.setChatListening(listening)
                    if (listening && settings.bargeIn) vm.interruptSpeaking()
                },
                onSend = vm::sendMessage,
                onDismiss = {
                    chatOpen = false
                    autoListenKey = 0L
                },
                onRobotTap = vm::onRobotTap,
                onRobotLongPress = vm::onRobotLongPress,
                onRobotDoubleTap = vm::onRobotDoubleTap
            )
        }
    }
}
