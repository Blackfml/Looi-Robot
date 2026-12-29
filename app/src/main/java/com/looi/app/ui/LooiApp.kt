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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.model.LooiMood
import com.looi.app.model.PcConnectionState
import com.looi.app.model.PhotoFilter
import com.looi.app.robot.EyeIndicators
import com.looi.app.robot.EyesOnlyStage
import com.looi.app.screen.PhoneScreenCapture
import com.looi.app.sensors.SensorBridge
import com.looi.app.viewmodel.LooiViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

enum class LooiTabV3(val label: String, val icon: ImageVector) {
    ROBOT("Robô", Icons.Rounded.SmartToy),
    PEOPLE("Pessoas", Icons.Rounded.Favorite),
    MEMORIES("Memórias", Icons.Rounded.Psychology),
    AGENDA("Agenda", Icons.Rounded.Event),
    DIARY("Diário", Icons.Rounded.MenuBook),
    PC("PC", Icons.Rounded.Computer),
    SETTINGS("Config", Icons.Rounded.Settings)
}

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
    val standbyClock by vm.standbyClock.collectAsStateWithLifecycle()
    val standbyNote by vm.standbyNote.collectAsStateWithLifecycle()
    val seasonal by vm.seasonal.collectAsStateWithLifecycle()
    val autoNight by vm.autoNight.collectAsStateWithLifecycle()
    val batteryLow by vm.batteryLow.collectAsStateWithLifecycle()
    val muted by vm.muted.collectAsStateWithLifecycle()
    val photoCountdown by vm.photoCountdown.collectAsStateWithLifecycle()
    val openChatSignal by vm.openChatSignal.collectAsStateWithLifecycle()
    val chatListening by vm.chatListening.collectAsStateWithLifecycle()
    val pcState by vm.pcBridge.state.collectAsStateWithLifecycle()
    val pcReading by vm.pcReading.collectAsStateWithLifecycle()
    val cameraActive by vm.cameraController.cameraActive.collectAsStateWithLifecycle()
    val aiError by vm.aiError.collectAsStateWithLifecycle()
    val voiceNotice by vm.voiceNotice.collectAsStateWithLifecycle()
    val wakeNotice by vm.wakeNotice.collectAsStateWithLifecycle()
    val activeChallenge by vm.activeChallenge.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(LooiTabV3.ROBOT) }
    var hudVisible by rememberSaveable { mutableStateOf(false) }
    var chatOpen by rememberSaveable { mutableStateOf(false) }
    var autoListenKey by remember { mutableLongStateOf(0L) }
    var handledOpenSignal by rememberSaveable { mutableLongStateOf(0L) }
    var hudActivity by remember { mutableIntStateOf(0) }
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
    val hasNotif = remember(permTick) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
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

    fun openChatWithAudio() {
        tab = LooiTabV3.ROBOT
        hudVisible = false
        chatOpen = true
        autoListenKey = System.currentTimeMillis()
    }
    fun openChatTyped() {
        tab = LooiTabV3.ROBOT
        hudVisible = false
        chatOpen = true
        autoListenKey = 0L
    }

    LaunchedEffect(Unit) {
        delay(6000)
        hintVisible = false
    }
    LaunchedEffect(openTabRequest) {
        if (!openTabRequest.isNullOrBlank()) {
            val target = LooiTabV3.entries.firstOrNull { it.name == openTabRequest.uppercase() }
            if (target != null) {
                tab = target
                hudVisible = true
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
    LaunchedEffect(openChatSignal) {
        if (openChatSignal > handledOpenSignal) {
            handledOpenSignal = openChatSignal
            if (openChatSignal > 0L) {
                tab = LooiTabV3.ROBOT
                hudVisible = false
                chatOpen = true
                autoListenKey = openChatSignal
            }
        }
    }
    LaunchedEffect(liveActive) {
        if (liveActive) {
            chatOpen = false
            hudVisible = false
        }
    }
    LaunchedEffect(tab) {
        if (tab == LooiTabV3.SETTINGS) vm.refreshUsage()
    }
    LaunchedEffect(hudVisible, tab, hudActivity) {
        if (hudVisible && tab == LooiTabV3.ROBOT && !chatOpen && !liveActive) {
            delay(4000)
            hudVisible = false
        }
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

    BackHandler(enabled = !chatOpen && !liveActive && (tab != LooiTabV3.ROBOT || hudVisible)) {
        if (tab != LooiTabV3.ROBOT) {
            tab = LooiTabV3.ROBOT
        } else {
            hudVisible = false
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

    val indicatorListening = chatListening || (chatOpen && thinking)
    val nightIndicators = settings.nightMode || autoNight

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (settings.cameraEnabled && hasCamera) {
            CameraHost(vm.cameraController, Modifier.fillMaxSize())
        }
        EyesOnlyStage(
            mood = mood,
            behavior = behavior,
            modifier = Modifier.fillMaxSize(),
            showBody = true,
            lying = true,
            speaking = speaking || liveActive,
            amplitude = if (liveActive) liveAmplitude else speakingAmplitude,
            visionGaze = visionGaze ?: sensorGaze,
            wink = wink,
            winkLeft = winkLeft,
            winkRight = winkRight,
            dizzy = dizzy,
            subtitle = when {
                liveActive && liveAiText.isNotBlank() -> liveAiText
                speaking || behavior != null -> phrase.takeIf { it.isNotBlank() }
                else -> null
            },
            standbyClock = standbyClock,
            standbyNote = standbyNote,
            indicators = EyeIndicators(
                cameraActive = settings.cameraEnabled && cameraActive,
                listening = indicatorListening,
                nightMode = nightIndicators,
                discreetMode = settings.discreetMode,
                pcConnected = pcState == PcConnectionState.CONNECTED,
                pcReading = pcReading,
                liveActive = liveActive,
                lowBattery = batteryLow
            ),
            seasonal = seasonal,
            onTap = {
                vm.wakeFromStandby()
                tab = LooiTabV3.ROBOT
                hudVisible = true
            },
            onTapEye = vm::onTapEye,
            onLongPress = vm::onRobotLongPress,
            onPetTop = vm::onRobotTap,
            onDoubleTap = vm::onRobotDoubleTap
        )

        if (hintVisible && !hudVisible && tab == LooiTabV3.ROBOT && !liveActive && photoCountdown == null) {
            Text(
                text = "Toque na tela para abrir o painel",
                color = Color(0xFF3A556E),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            )
        }

        if (activeChallenge != null && !liveActive) {
            val label = if (activeChallenge == "SORRISO") "DESAFIO: mostre um sorrisão!" else "DESAFIO: não pisque!"
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 46.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC2B1C0A))
                    .border(1.dp, LooiColors.Amber.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(label, color = LooiColors.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
        }

        if (hudVisible || tab != LooiTabV3.ROBOT) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF2070B10))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Press) hudActivity++
                            }
                        }
                    }
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(settings.looiName.ifBlank { "LOOI" }, color = LooiColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
                            Text(
                                text = buildString {
                                    append(behavior?.label ?: mood.label)
                                    if (thinking) append(" • pensando...")
                                    if (liveActive) append(" • ao vivo")
                                    if (settings.discreetMode) append(" • discreto")
                                    if (nightIndicators) append(" • noite")
                                    if (pcState == PcConnectionState.CONNECTED) append(" • PC conectado")
                                },
                                color = LooiColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { vm.setCameraEnabled(!settings.cameraEnabled) }) {
                            Icon(
                                if (settings.cameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = if (settings.cameraEnabled) "Desligar câmera" else "Ligar câmera",
                                tint = if (settings.cameraEnabled) LooiColors.Cyan else LooiColors.TextMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(onClick = vm::toggleMute) {
                            Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, contentDescription = if (muted) "Ativar som" else "Silenciar", tint = if (muted) LooiColors.Orange else LooiColors.TextSecondary, modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = { openChatTyped() }) {
                            Icon(Icons.Rounded.Chat, contentDescription = "Abrir chat", tint = LooiColors.Cyan, modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = { tab = LooiTabV3.ROBOT; hudVisible = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Fechar painel", tint = LooiColors.TextSecondary, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when (tab) {
                            LooiTabV3.ROBOT -> RobotPanel(
                                vm = vm,
                                hasCamera = hasCamera,
                                hasMic = hasMic,
                                hasNotif = hasNotif,
                                onPermissions = { requestAppPermissions() },
                                onTalkAuto = { openChatWithAudio() },
                                onTalkTyped = { openChatTyped() },
                                onPickMusic = {
                                    runCatching { musicLauncher.launch(arrayOf("audio/*")) }
                                        .onFailure { Toast.makeText(context, "Não consegui abrir o seletor de músicas.", Toast.LENGTH_SHORT).show() }
                                },
                                onLookScreen = { lookAtPhoneScreen() },
                                onNavigate = { tab = it }
                            )
                            LooiTabV3.PEOPLE -> PeopleV3Screen(vm, Modifier.fillMaxSize())
                            LooiTabV3.MEMORIES -> MemoriesScreen(
                                facts = vm.facts.collectAsStateWithLifecycle().value,
                                conversation = messages,
                                userName = settings.userName,
                                onAddFact = vm::addMemory,
                                onRemoveFact = vm::removeFact,
                                onClearConversation = vm::clearConversation,
                                modifier = Modifier.fillMaxSize()
                            )
                            LooiTabV3.AGENDA -> AgendaV3Screen(vm, Modifier.fillMaxSize())
                            LooiTabV3.DIARY -> DiaryV3Screen(vm, Modifier.fillMaxSize())
                            LooiTabV3.PC -> PcV3Screen(vm, Modifier.fillMaxSize())
                            LooiTabV3.SETTINGS -> CompanionSettingsScreen(vm, Modifier.fillMaxSize())
                        }
                    }
                    LooiBottomNav(selected = tab, onSelect = { tab = it })
                }
            }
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
        if (banner != null && !liveActive && !chatOpen) {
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
                autoListenKey = autoListenKey,
                continuousConversation = settings.continuousConversation,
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

@Composable
private fun LooiBottomNav(selected: LooiTabV3, onSelect: (LooiTabV3) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF080D13))
            .navigationBarsPadding()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LooiTabV3.entries.forEach { item ->
            val active = item == selected
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) LooiColors.Cyan.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(item.icon, contentDescription = item.label, tint = if (active) LooiColors.Cyan else LooiColors.TextMuted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(2.dp))
                Text(item.label, color = if (active) LooiColors.Cyan else LooiColors.TextMuted, fontSize = 9.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RobotPanel(
    vm: LooiViewModel,
    hasCamera: Boolean,
    hasMic: Boolean,
    hasNotif: Boolean,
    onPermissions: () -> Unit,
    onTalkAuto: () -> Unit,
    onTalkTyped: () -> Unit,
    onPickMusic: () -> Unit,
    onLookScreen: () -> Unit,
    onNavigate: (LooiTabV3) -> Unit
) {
    val mood by vm.mood.collectAsStateWithLifecycle()
    val behavior by vm.behavior.collectAsStateWithLifecycle()
    val phrase by vm.phrase.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val batteryPercent by vm.batteryPercent.collectAsStateWithLifecycle()
    val autoNight by vm.autoNight.collectAsStateWithLifecycle()
    val muted by vm.muted.collectAsStateWithLifecycle()
    val pcState by vm.pcBridge.state.collectAsStateWithLifecycle()
    val liveActive by vm.liveActive.collectAsStateWithLifecycle()
    val liveError by vm.liveError.collectAsStateWithLifecycle()
    val challenge by vm.activeChallenge.collectAsStateWithLifecycle()
    val standbyClock by vm.standbyClock.collectAsStateWithLifecycle()
    val musicPlaying by vm.music.playing.collectAsStateWithLifecycle()
    val musicTitle by vm.music.title.collectAsStateWithLifecycle()
    val musicError by vm.music.error.collectAsStateWithLifecycle()
    val screenActive by PhoneScreenCapture.active.collectAsStateWithLifecycle()
    var photoFilter by rememberSaveable { mutableStateOf(PhotoFilter.NATURAL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        if (!hasCamera || !hasMic || (settings.notificationAlerts && !hasNotif)) {
            V3Card(Modifier.padding(top = 6.dp)) {
                Text("Permissões pendentes", color = LooiColors.Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        append("Câmera: ${if (hasCamera) "ok" else "bloqueada"} • Microfone: ${if (hasMic) "ok" else "bloqueado"}")
                        if (settings.notificationAlerts && !hasNotif) append(" • Notificações: bloqueadas")
                        append(". Sem câmera eu fico sem os olhos; sem microfone você digita no chat.")
                    },
                    color = LooiColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(8.dp))
                V3OutlinedButton("Liberar permissões do Android", accent = LooiColors.Amber, modifier = Modifier.fillMaxWidth()) { onPermissions() }
            }
        }

        V3SectionTitle("Agora", LooiColors.Cyan)
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Humor: ${behavior?.label ?: mood.label}", color = LooiColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (standbyClock != null) V3Chip("Modo espera", accent = LooiColors.Cyan)
                else V3Chip("${batteryPercent?.let { "$it%" } ?: "Bateria --"}", accent = if (batteryPercent != null && batteryPercent!! <= 15) LooiColors.Orange else LooiColors.Cyan)
            }
            if (phrase.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("“${phrase.take(180)}”", color = LooiColors.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                V3Chip(if (settings.cameraEnabled) (if (hasCamera) "Câmera ligada" else "Câmera sem permissão") else "Câmera desligada", selected = settings.cameraEnabled && hasCamera, accent = LooiColors.Cyan)
                V3Chip("PC: ${pcState.label}", selected = pcState == PcConnectionState.CONNECTED, accent = LooiColors.Cyan)
                if (autoNight) V3Chip("Noite automática", accent = LooiColors.Amber)
                if (challenge != null) V3Chip("Desafio ativo", accent = LooiColors.Amber)
                if (settings.discreetMode) V3Chip("Discreto", accent = LooiColors.Amber)
                if (muted) V3Chip("Mudo", accent = LooiColors.Orange)
            }
            Spacer(Modifier.height(8.dp))
            Text("Hoje: ${usage.calls} textos • ${usage.ttsCalls} vozes • ${usage.visionCalls} olhadas • ${usage.liveCalls} ao vivo", color = LooiColors.TextMuted, fontSize = 11.sp)
        }

        V3SectionTitle("Conversar", LooiColors.Cyan)
        V3Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton("Falar com o LOOI", modifier = Modifier.weight(1.3f)) { onTalkAuto() }
                V3OutlinedButton("Digitar", modifier = Modifier.weight(1f)) { onTalkTyped() }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (settings.continuousConversation) "Conversa contínua ligada: depois da resposta eu volto a ouvir. Se você falar por cima, eu paro e escuto (barge-in ${if (settings.bargeIn) "ligado" else "desligado"})."
                else "Conversa contínua desligada: depois da resposta aperte o microfone para falar de novo.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            if (!liveActive) {
                V3PrimaryButton(
                    if (settings.aiReady) "Iniciar Modo Ao Vivo" else "Modo Ao Vivo (precisa de chave Gemini)",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = settings.aiReady && hasMic,
                    accent = LooiColors.Pink
                ) { vm.startLive() }
                if (!settings.aiReady) {
                    Text("Salve sua chave Gemini em Configurações para conversar por voz em tempo real.", color = LooiColors.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                } else if (!hasMic) {
                    Text("Libere o microfone para o Modo Ao Vivo.", color = LooiColors.Amber, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                }
            } else {
                V3OutlinedButton("Encerrar Modo Ao Vivo", modifier = Modifier.fillMaxWidth(), accent = LooiColors.Pink) { vm.stopLive() }
            }
            liveError?.takeIf { it.isNotBlank() && !liveActive }?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }

        V3SectionTitle("Música", LooiColors.Pink)
        V3Card {
            Text(
                when {
                    musicTitle.isBlank() -> "Nenhuma música escolhida ainda."
                    musicPlaying -> "Tocando: $musicTitle"
                    else -> "Pausada: $musicTitle"
                },
                color = if (musicPlaying) LooiColors.Pink else LooiColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            musicError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton(
                    if (musicPlaying) "Pausar" else "Tocar",
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Pink,
                    enabled = musicTitle.isNotBlank()
                ) { vm.toggleMusic() }
                V3OutlinedButton("Escolher música", modifier = Modifier.weight(1f), accent = LooiColors.Pink) { onPickMusic() }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Anterior", modifier = Modifier.weight(1f), enabled = musicTitle.isNotBlank()) { vm.previousMusic() }
                V3OutlinedButton("Próxima", modifier = Modifier.weight(1f), enabled = musicTitle.isNotBlank()) { vm.nextMusic() }
                V3OutlinedButton("Parar", modifier = Modifier.weight(1f), enabled = musicTitle.isNotBlank(), accent = LooiColors.Orange) { vm.stopMusic() }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "O player toca arquivos de áudio do celular dentro do próprio ${settings.looiName}. Nada é enviado para a nuvem.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        V3SectionTitle("Olhos, voz e brincadeira", LooiColors.Pink)
        V3Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Carinho", modifier = Modifier.weight(1f), accent = LooiColors.Pink) { vm.onRobotTap() }
                V3OutlinedButton("Piada", modifier = Modifier.weight(1f), accent = LooiColors.Pink) { vm.triggerJoke() }
                V3OutlinedButton("Clima", modifier = Modifier.weight(1f), accent = LooiColors.Pink) { vm.checkWeather() }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Notícias", modifier = Modifier.weight(1f), accent = LooiColors.Amber) { vm.checkNews() }
                V3OutlinedButton("Olhar câmera", modifier = Modifier.weight(1f), accent = LooiColors.Cyan) { vm.lookAtCamera() }
                V3OutlinedButton("Ler texto", modifier = Modifier.weight(1f), accent = LooiColors.Cyan) { vm.readTextFromCamera() }
            }
            Spacer(Modifier.height(8.dp))
            V3OutlinedButton(
                if (screenActive) "Olhar minha tela agora" else "Olhar tela do celular",
                modifier = Modifier.fillMaxWidth(),
                accent = LooiColors.Cyan
            ) { onLookScreen() }
            Text(
                if (screenActive) "${settings.looiName} já pode ver sua tela quando você pedir. Desligue no aviso ou fechando o app."
                else "Autorize uma vez para ${settings.looiName} olhar a tela do celular quando você pedir. A captura fica num aviso permanente enquanto estiver ativa.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(10.dp))
            V3Label("Foto com filtro")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                PhotoFilter.entries.forEach { filter ->
                    V3Chip(filter.label, selected = photoFilter == filter, accent = LooiColors.Pink) { photoFilter = filter }
                }
                V3OutlinedButton("Tirar foto", accent = LooiColors.Pink) { vm.takePhoto(photoFilter) }
            }
            Spacer(Modifier.height(10.dp))
            V3Label("Jokenpô")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Pedra", modifier = Modifier.weight(1f), accent = LooiColors.Cyan) { vm.playJokenpo("pedra") }
                V3OutlinedButton("Papel", modifier = Modifier.weight(1f), accent = LooiColors.Cyan) { vm.playJokenpo("papel") }
                V3OutlinedButton("Tesoura", modifier = Modifier.weight(1f), accent = LooiColors.Cyan) { vm.playJokenpo("tesoura") }
            }
            Spacer(Modifier.height(10.dp))
            V3Label("Desafio de câmera (25 segundos)")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Desafio do sorriso", modifier = Modifier.weight(1f), accent = LooiColors.Amber, enabled = hasCamera && settings.cameraEnabled) { vm.startGame("SORRISO") }
                V3OutlinedButton("Quem pisca perde", modifier = Modifier.weight(1f), accent = LooiColors.Amber, enabled = hasCamera && settings.cameraEnabled) { vm.startGame("PISCA") }
            }
            Spacer(Modifier.height(10.dp))
            V3Label("Modos rápidos")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                V3Chip("Noturno", selected = settings.nightMode, accent = LooiColors.Amber) { vm.setNightMode(!settings.nightMode) }
                V3Chip("Discreto", selected = settings.discreetMode, accent = LooiColors.Amber) { vm.setDiscreetMode(!settings.discreetMode) }
                V3Chip("Silenciar", selected = muted, accent = LooiColors.Orange) { vm.toggleMute() }
                V3Chip("Vídeo ao vivo", selected = settings.liveVideo, accent = LooiColors.Pink) { vm.setLiveVideo(!settings.liveVideo) }
            }
        }

        V3SectionTitle("Humor do LOOI", LooiColors.Cyan)
        V3Card {
            val moods = listOf(LooiMood.FELIZ, LooiMood.CURIOSO, LooiMood.BRINCALHAO, LooiMood.EMPOLGADO, LooiMood.TRISTE, LooiMood.IRRITADO, LooiMood.SONOLENTO, LooiMood.SONOLENTO)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                moods.distinct().forEach { item ->
                    V3Chip(item.label, selected = (behavior == null && mood == item), accent = item.accent) { vm.selectMood(item) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("O humor muda com o tempo, com o toque, com a luz e com o que acontece ao redor. Você pode ajustar a personalidade em Configurações.", color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
        }

        V3SectionTitle("Atalhos", LooiColors.Cyan)
        V3Card {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Pessoas", accent = LooiColors.Pink) { onNavigate(LooiTabV3.PEOPLE) }
                V3OutlinedButton("Memórias", accent = LooiColors.Cyan) { onNavigate(LooiTabV3.MEMORIES) }
                V3OutlinedButton("Agenda", accent = LooiColors.Cyan) { onNavigate(LooiTabV3.AGENDA) }
                V3OutlinedButton("Diário", accent = LooiColors.Amber) { onNavigate(LooiTabV3.DIARY) }
                V3OutlinedButton("PC", accent = LooiColors.Cyan) { onNavigate(LooiTabV3.PC) }
                V3OutlinedButton("Configurações", accent = LooiColors.Cyan) { onNavigate(LooiTabV3.SETTINGS) }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun LiveOverlay(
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
