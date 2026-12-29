package com.looi.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.alerts.LooiNotificationListener
import com.looi.app.alarm.ReminderScheduler
import com.looi.app.engine.GeminiVoices
import com.looi.app.model.EconomyMode
import com.looi.app.model.LiveModel
import com.looi.app.model.LooiSettings
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun CompanionSettingsScreen(vm: LooiViewModel, modifier: Modifier = Modifier) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val aiError by vm.aiError.collectAsStateWithLifecycle()
    val voiceNotice by vm.voiceNotice.collectAsStateWithLifecycle()
    val testingVoice by vm.testingVoice.collectAsStateWithLifecycle()
    val voiceTestResult by vm.voiceTestResult.collectAsStateWithLifecycle()
    val skillsNotice by vm.skillsNotice.collectAsStateWithLifecycle()
    val wakeNotice by vm.wakeNotice.collectAsStateWithLifecycle()
    val alarmStatus by vm.alarmStatus.collectAsStateWithLifecycle()
    val faceModel by vm.cameraController.faceModelLoaded.collectAsStateWithLifecycle()
    val gestureModel by vm.cameraController.gestureModelLoaded.collectAsStateWithLifecycle()
    val objectModel by vm.cameraController.objectModelLoaded.collectAsStateWithLifecycle()
    val cameraError by vm.cameraController.error.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var keyDraft by rememberSaveable(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var nameDraft by rememberSaveable(settings.userName) { mutableStateOf(settings.userName) }
    var looiNameDraft by rememberSaveable(settings.looiName) { mutableStateOf(settings.looiName) }
    var cityDraft by rememberSaveable(settings.city) { mutableStateOf(settings.city) }
    var birthdayDraft by rememberSaveable(settings.birthday) { mutableStateOf(settings.birthday) }
    var bedtimeDraft by rememberSaveable(settings.bedtime) { mutableStateOf(settings.bedtime) }
    var briefingTimeDraft by rememberSaveable(settings.briefingTime) { mutableStateOf(settings.briefingTime) }
    var backstoryDraft by rememberSaveable(settings.backstory) { mutableStateOf(settings.backstory) }
    var skillsOn by rememberSaveable(settings.remoteSkillsEnabled) { mutableStateOf(settings.remoteSkillsEnabled) }
    var skillsUrlDraft by rememberSaveable(settings.skillsUrl) { mutableStateOf(settings.skillsUrl) }
    var profileMsg by remember { mutableStateOf<String?>(null) }
    var briefingMsg by remember { mutableStateOf<String?>(null) }
    var backupMsg by remember { mutableStateOf<String?>(null) }
    var cityMsg by remember { mutableStateOf<String?>(null) }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.detectCityFromLocation { msg ->
                cityMsg = msg
                cityDraft = vm.settings.value.city
            }
        } else {
            cityMsg = "Permissão de localização negada. Você pode digitar a cidade manualmente."
        }
    }

    val overlayLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (AndroidSettings.canDrawOverlays(context)) {
            vm.setFloatingButton(true)
        } else {
            Toast.makeText(context, "Permita \"Sobrepor outros apps\" para usar o botão flutuante.", Toast.LENGTH_LONG).show()
            vm.setFloatingButton(false)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val res = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out -> out.write(vm.exportBackupJson().toByteArray(Charsets.UTF_8)) }
                    ?: throw IllegalStateException("Sem acesso ao arquivo")
            }
            backupMsg = if (res.isSuccess) "Backup exportado com sucesso (sem chaves secretas)." else "Falha ao exportar: ${res.exceptionOrNull()?.message}"
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val res = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Não consegui ler o arquivo")
            }
            backupMsg = res.fold(
                onSuccess = { vm.importBackupJson(it) },
                onFailure = { "Falha ao ler o arquivo: ${it.message}" }
            )
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Configurações", color = LooiColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("Voz, IA, câmera, privacidade e backup", color = LooiColors.TextMuted, fontSize = 12.sp)
            }
        }

        V3SectionTitle("IA e chave Gemini", LooiColors.Cyan)
        V3Card {
            V3TextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                placeholder = "Cole sua chave da API Gemini",
                label = "Chave da API",
                accent = LooiColors.Cyan
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton(if (showKey) "Ocultar" else "Mostrar", accent = LooiColors.Cyan) { showKey = !showKey }
                V3OutlinedButton("Salvar", enabled = keyDraft.isNotBlank() && !testing, accent = LooiColors.Cyan) {
                    vm.saveApiKey(keyDraft.trim())
                }
                V3PrimaryButton(if (testing) "Testando..." else "Testar e salvar", modifier = Modifier.weight(1f), enabled = keyDraft.isNotBlank() && !testing) {
                    vm.testKey(keyDraft.trim())
                }
            }
            // Campo mascarado auxiliar: o valor real fica em keyDraft; o texto acima já aparece no campo.
            Text(
                text = if (settings.hasKey) "Chave salva e criptografada no aparelho." else "Nenhuma chave salva. A IA fica desligada até você salvar uma chave válida.",
                color = if (settings.hasKey) LooiColors.Cyan else LooiColors.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
            testResult?.let { r ->
                Spacer(Modifier.height(6.dp))
                Text(r.message, color = if (r.ok) LooiColors.Cyan else LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
            }
            aiError?.let { err ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(err, color = LooiColors.Orange, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearAiError) { Text("OK", color = LooiColors.Cyan, fontSize = 12.sp) }
                }
            }
            Spacer(Modifier.height(4.dp))
            V3SwitchRow("IA ligada", "Desligada, o LOOI responde com frases locais e ferramentas básicas", checked = settings.aiEnabled, onCheckedChange = vm::setAiEnabled)
            V3Label("Modelo de texto")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                V3Chip("Rápido (3.5 flash-lite)", selected = settings.textModel == LooiSettings.MODEL_FAST) { vm.setTextModel(LooiSettings.MODEL_FAST) }
                V3Chip("Profundo (3.8 flash)", selected = settings.textModel == LooiSettings.MODEL_DEEP) { vm.setTextModel(LooiSettings.MODEL_DEEP) }
            }
            V3Label("Economia de uso")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EconomyMode.entries.forEach { mode ->
                    V3Chip(mode.label, selected = settings.economy == mode) { vm.setEconomy(mode) }
                }
            }
            Text(settings.economy.description, color = LooiColors.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(4.dp))
            V3SwitchRow("Voz Gemini (TTS em pt-BR)", "Voz neural do Gemini com cache local", checked = settings.charonVoice, onCheckedChange = vm::setCharonVoice)
            V3Label("Voz atual: ${GeminiVoices.label(settings.voiceName)}")
            Text("Vozes femininas", color = LooiColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GeminiVoices.female.forEach { v ->
                    V3Chip(v.id, selected = settings.voiceName == v.id, accent = LooiColors.Pink) { vm.setVoiceName(v.id) }
                }
            }
            Text("Vozes masculinas", color = LooiColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GeminiVoices.male.forEach { v ->
                    V3Chip(v.id, selected = settings.voiceName == v.id, accent = LooiColors.Cyan) { vm.setVoiceName(v.id) }
                }
            }
            Text(
                GeminiVoices.find(settings.voiceName)?.let { "${it.gender} • ${it.vibe}. Toque em uma voz para trocar e ouvir uma amostra." } ?: "Toque em uma voz para trocar e ouvir uma amostra.",
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            V3Label("Se a voz Gemini falhar, use:")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                V3Chip("Chirp do robô (recomendado)", selected = settings.neverGoogleVoice, accent = LooiColors.Cyan) { vm.setNeverGoogleVoice(true) }
                V3Chip("Voz local do Android", selected = !settings.neverGoogleVoice, accent = LooiColors.Cyan) { vm.setNeverGoogleVoice(false) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton(if (testingVoice) "Testando voz..." else "Testar voz ${settings.voiceName}", enabled = !testingVoice, modifier = Modifier.weight(1f)) {
                    vm.testCharonVoice(keyDraft.trim())
                }
                V3OutlinedButton("Limpar cache de voz", accent = LooiColors.Cyan) { vm.clearTtsCache() }
                if (voiceNotice?.contains("Pausa") == true) {
                    V3OutlinedButton("Reativar", accent = LooiColors.Amber) { vm.retryCharonNow() }
                }
            }
            voiceTestResult?.let { r ->
                Spacer(Modifier.height(6.dp))
                Text(r.message, color = if (r.ok) LooiColors.Cyan else LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
            }
            voiceNotice?.let { note ->
                Spacer(Modifier.height(4.dp))
                Text(note, color = LooiColors.Amber, fontSize = 11.sp)
            }
        }

        V3SectionTitle("Perfil e personalidade", LooiColors.Pink)
        V3Card {
            V3TextField(looiNameDraft, { looiNameDraft = it }, placeholder = "LOOI", label = "Nome do LOOI (personalizado)")
            Spacer(Modifier.height(6.dp))
            V3TextField(nameDraft, { nameDraft = it }, placeholder = "Seu nome", label = "Seu nome")
            Spacer(Modifier.height(6.dp))
            V3TextField(cityDraft, { cityDraft = it }, placeholder = "Ex.: São Paulo", label = "Cidade (clima e notícias locais)")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                V3OutlinedButton("Usar minha localização", accent = LooiColors.Pink) {
                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                cityMsg?.let { Text(it, color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp) }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3TextField(birthdayDraft, { birthdayDraft = it }, modifier = Modifier.weight(1f), placeholder = "DD/MM", label = "Aniversário")
                V3TextField(bedtimeDraft, { bedtimeDraft = it }, modifier = Modifier.weight(1f), placeholder = "22:30", label = "Hora de dormir")
            }
            Spacer(Modifier.height(6.dp))
            V3TextField(backstoryDraft, { backstoryDraft = it }, placeholder = "Conte a história do seu LOOI: de onde veio, o que ama, como fala...", label = "Backstory", singleLine = false)
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton("Salvar perfil", accent = LooiColors.Pink) {
                vm.setLooiName(looiNameDraft.trim())
                vm.setUserName(nameDraft.trim())
                vm.setCity(cityDraft.trim())
                vm.updatePersona(backstory = backstoryDraft)
                val birthOk = vm.setBirthday(birthdayDraft.trim())
                val bedOk = vm.setBedtime(bedtimeDraft.trim())
                profileMsg = when {
                    !birthOk -> "Aniversário inválido. Use DD/MM, ex.: 25/12."
                    !bedOk -> "Hora de dormir inválida. Use HH:mm, ex.: 22:30."
                    else -> "Perfil salvo! ${vm.settings.value.looiName} já está usando essas informações."
                }
            }
            V3BipolarSlider("Doçura", "Sarcasmo", settings.sarcasm - settings.affection, LooiColors.Pink) { v ->
                vm.updatePersona(affection = ((1f - v) / 2f).coerceIn(0f, 1f), sarcasm = ((1f + v) / 2f).coerceIn(0f, 1f))
            }
            V3BipolarSlider("Calma", "Energia", settings.energy * 2f - 1f, LooiColors.Pink) { v ->
                vm.updatePersona(energy = ((v + 1f) / 2f).coerceIn(0f, 1f))
            }
            V3BipolarSlider("Reservado", "Tagarela", settings.talkativeness * 2f - 1f, LooiColors.Pink) { v ->
                vm.updatePersona(talkativeness = ((v + 1f) / 2f).coerceIn(0f, 1f))
            }
            profileMsg?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }

        V3SectionTitle("Conversa, voz e tela", LooiColors.Cyan)
        V3Card {
            V3SwitchRow("Conversa contínua", "Depois que o LOOI responde, o microfone reabre para você continuar falando", checked = settings.continuousConversation, onCheckedChange = vm::setContinuousConversation)
            V3SwitchRow("Interromper falando (barge-in)", "Falar por cima do LOOI para ele parar e te ouvir", checked = settings.bargeIn, onCheckedChange = vm::setBargeIn)
            V3SwitchRow("Efeitos sonoros do robô", "Bips e sons fofos nas interações", checked = settings.soundEffects, onCheckedChange = vm::setSoundEffects)
            V3SwitchRow("Iniciativa própria", "Pensamentos espontâneos quando há alguém por perto", checked = settings.proactivity, onCheckedChange = vm::setProactivity)
            V3SwitchRow("Manter tela ligada", checked = settings.keepScreenOn, onCheckedChange = vm::setKeepScreenOn)
            V3SwitchRow("Tela cheia imersiva", "Esconde as barras do sistema; deslize da borda para mostrá-las temporariamente", checked = settings.fullscreen, onCheckedChange = vm::setFullscreen)
            V3SwitchRow(
                "Botão flutuante do ${settings.looiName}",
                "Uma bolinha fica sobre outros apps; toque para abrir o chat. Também aparece no PC Agent.",
                checked = settings.floatingButton && AndroidSettings.canDrawOverlays(context),
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        vm.setFloatingButton(false)
                    } else if (AndroidSettings.canDrawOverlays(context)) {
                        vm.setFloatingButton(true)
                    } else {
                        runCatching {
                            overlayLauncher.launch(
                                Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            )
                        }.onFailure {
                            Toast.makeText(context, "Não consegui abrir a permissão de sobreposição.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        }

        V3SectionTitle("Câmera, presença e ao vivo", LooiColors.Cyan)
        V3Card {
            V3SwitchRow("Câmera ligada", "Olhos acompanham rostos, gestos, objetos, OCR e fotos", checked = settings.cameraEnabled, onCheckedChange = vm::setCameraEnabled)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                V3Chip(if (faceModel) "MobileFaceNet OK" else "MobileFaceNet ausente", selected = faceModel, accent = if (faceModel) LooiColors.Cyan else LooiColors.Amber)
                V3Chip(if (gestureModel) "Gestos OK" else "Gestos ausentes", selected = gestureModel, accent = if (gestureModel) LooiColors.Cyan else LooiColors.Amber)
                V3Chip(if (objectModel) "EfficientDet OK" else "Detector base ML Kit", selected = objectModel, accent = LooiColors.Cyan)
            }
            cameraError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = LooiColors.Orange, fontSize = 11.sp)
            }
            Text("Modelos opcionais em assets/: mobilefacenet.tflite, hand_landmarker.task, efficientdet_lite0.tflite. Sem eles, o LOOI usa o detector/OCR nativos do ML Kit sem fingir funções ausentes.", color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(4.dp))
            V3SwitchRow("Palavra-chave \"LOOI\"", "Escuta local em primeiro plano quando você fala LOOI", checked = settings.wakeWordEnabled, onCheckedChange = vm::setWakeWordEnabled)
            wakeNotice?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = LooiColors.Amber, fontSize = 11.sp, lineHeight = 16.sp)
                TextButton(onClick = vm::clearWakeNotice) { Text("Entendi", color = LooiColors.TextMuted, fontSize = 11.sp) }
            }
            V3Label("Modelo do Modo Ao Vivo")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiveModel.entries.forEach { model ->
                    V3Chip(model.label, selected = settings.liveModel == model.id) { vm.setLiveModel(model.id) }
                }
            }
            V3SwitchRow("Enviar vídeo no Modo Ao Vivo", "Prévia da câmera a cada 2s (desligado por padrão; câmera precisa estar ativa)", checked = settings.liveVideo, onCheckedChange = vm::setLiveVideo)
        }

        V3SectionTitle("Privacidade e notificações", LooiColors.Amber)
        V3Card {
            V3SwitchRow("Modo noturno silencioso", "Sem fala autônoma, sem ronco, tela em brilho baixo", checked = settings.nightMode, onCheckedChange = vm::setNightMode, accent = LooiColors.Amber)
            V3SwitchRow("Modo discreto", "Não interrompe conversas alheias; alertas ficam silenciosos", checked = settings.discreetMode, onCheckedChange = vm::setDiscreetMode, accent = LooiColors.Amber)
            V3SwitchRow("Avisos de notificações", "Comenta mensagens de WhatsApp, Telegram e afins (com permissão de acesso)", checked = settings.notificationAlerts, onCheckedChange = vm::setNotificationAlerts)
            V3SwitchRow("Lembretes de bem-estar", "Água, alongamento e pausa para os olhos a cada 2h (8h–22h)", checked = settings.wellnessReminders, onCheckedChange = vm::setWellnessReminders)
            val listenerOn = LooiNotificationListener.isEnabled(context)
            Row(verticalAlignment = Alignment.CenterVertically) {
                V3Chip(if (listenerOn) "Acesso a notificações ativo" else "Acesso a notificações desligado", selected = listenerOn, accent = if (listenerOn) LooiColors.Cyan else LooiColors.Amber)
                Spacer(Modifier.width(8.dp))
                if (!listenerOn && settings.notificationAlerts) {
                    V3OutlinedButton("Abrir acesso", accent = LooiColors.Amber) {
                        runCatching { context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    }
                }
            }
        }

        V3SectionTitle("Skills remotas", LooiColors.Cyan)
        V3Card {
            V3SwitchRow("Ativar skills remotas", "Piadas, frases sazonais e reações a objetos de um JSON HTTPS", checked = skillsOn, onCheckedChange = { skillsOn = it })
            Spacer(Modifier.height(6.dp))
            V3TextField(skillsUrlDraft, { skillsUrlDraft = it }, placeholder = "https://exemplo.com/skills.json", label = "URL HTTPS do skills.json")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton("Salvar e buscar", modifier = Modifier.weight(1f), accent = LooiColors.Cyan) {
                    vm.setRemoteSkills(skillsOn, skillsUrlDraft.trim())
                }
            }
            skillsNotice?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = LooiColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }

        V3SectionTitle("Notícias, briefing e alarmes", LooiColors.Amber)
        V3Card {
            V3SwitchRow("Notícias leves", "Filtra manchetes pesadas quando o LOOI falar as notícias", checked = settings.lightNews, onCheckedChange = vm::setLightNews, accent = LooiColors.Amber)
            V3SwitchRow("Briefing matinal", "Bom dia com clima, notícias e lembretes", checked = settings.briefingEnabled, accent = LooiColors.Amber, onCheckedChange = { vm.setBriefing(it, briefingTimeDraft) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                V3TextField(briefingTimeDraft, { briefingTimeDraft = it }, modifier = Modifier.weight(1f), placeholder = "08:00", label = "Horário do briefing")
                Spacer(Modifier.width(8.dp))
                V3OutlinedButton("Salvar horário", accent = LooiColors.Amber) {
                    briefingMsg = if (vm.setBriefing(settings.briefingEnabled, briefingTimeDraft)) "Horário salvo." else "Horário inválido. Use HH:mm."
                }
            }
            briefingMsg?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(alarmStatus.ifBlank { ReminderScheduler.formatStatus(context) }, color = if (alarmStatus.contains("exatos")) LooiColors.Cyan else LooiColors.Amber, fontSize = 11.sp)
            if (!alarmStatus.contains("exatos")) {
                V3OutlinedButton("Liberar alarmes exatos", accent = LooiColors.Amber) {
                    runCatching {
                        context.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                    }
                }
            }
        }

        V3SectionTitle("Uso e backup", LooiColors.Cyan)
        V3Card {
            Text("Hoje: ${usage.calls} textos (${usage.tokensIn + usage.tokensOut} tokens) • ${usage.ttsCalls} vozes • ${usage.visionCalls} olhadas (${usage.visionTokens} tokens) • ${usage.liveCalls} sessões ao vivo (${usage.liveSeconds}s) • ${usage.pcScreenCalls} telas do PC (${usage.pcScreenTokens} tokens)", color = LooiColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton("Exportar backup JSON", modifier = Modifier.weight(1f)) {
                    runCatching { exportLauncher.launch("looi_backup_${System.currentTimeMillis()}.json") }
                        .onFailure { backupMsg = "Não consegui abrir o seletor de arquivos." }
                }
                V3OutlinedButton("Importar backup", modifier = Modifier.weight(1f)) {
                    runCatching { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                        .onFailure { backupMsg = "Não consegui abrir o seletor de arquivos." }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton("Zerar uso de hoje", accent = LooiColors.Amber) { vm.resetUsage() }
                V3OutlinedButton("Limpar conversa", accent = LooiColors.Orange) { vm.clearConversation() }
            }
            backupMsg?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Text("O backup inclui perfil, memórias, agenda, lembretes, sonhos, pessoas (sem embeddings), recados, humores e configurações não secretas. Chave da API e token do PC nunca entram no arquivo.", color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(20.dp))
    }
}
