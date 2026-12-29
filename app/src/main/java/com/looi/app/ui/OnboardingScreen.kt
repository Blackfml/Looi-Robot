package com.looi.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.model.LooiMood
import com.looi.app.robot.EyesOnlyStage
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun OnboardingScreen(vm: LooiViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val testingVoice by vm.testingVoice.collectAsStateWithLifecycle()
    val voiceTestResult by vm.voiceTestResult.collectAsStateWithLifecycle()

    var step by rememberSaveable { mutableStateOf(0) }
    var nameDraft by rememberSaveable { mutableStateOf(settings.userName) }
    var cityDraft by rememberSaveable { mutableStateOf(settings.city) }
    var birthdayDraft by rememberSaveable { mutableStateOf(settings.birthday) }
    var bedtimeDraft by rememberSaveable { mutableStateOf(settings.bedtime.ifBlank { "22:30" }) }
    var briefingTimeDraft by rememberSaveable { mutableStateOf(settings.briefingTime.ifBlank { "08:00" }) }
    var backstoryDraft by rememberSaveable { mutableStateOf(settings.backstory) }
    var keyDraft by rememberSaveable { mutableStateOf(settings.apiKey) }
    var cameraOn by rememberSaveable { mutableStateOf(settings.cameraEnabled) }
    var wakeOn by rememberSaveable { mutableStateOf(settings.wakeWordEnabled) }
    var notifOn by rememberSaveable { mutableStateOf(settings.notificationAlerts) }
    var permTick by remember { mutableStateOf(0) }
    var permMsg by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permTick++
        val cam = result[Manifest.permission.CAMERA] == true
        val mic = result[Manifest.permission.RECORD_AUDIO] == true
        permMsg = when {
            cam && mic -> "Câmera e microfone liberados! O LOOI já pode olhar e ouvir você."
            cam -> "Câmera liberada. O microfone ficou bloqueado; você ainda pode digitar no chat."
            mic -> "Microfone liberado. A câmera ficou bloqueada; os olhos e a voz continuam funcionando."
            else -> "Permissões não concedidas. Você pode liberar depois nas configurações do Android."
        }
    }

    fun requestPermissions() {
        val list = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        permissionLauncher.launch(list.toTypedArray())
    }

    val hasCamera = remember(permTick) { ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == 0 }
    val hasMic = remember(permTick) { ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == 0 }
    @Suppress("UNUSED_VARIABLE")
    val hasNotif = remember(permTick) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == 0
    }

    fun finish() {
        val birthOk = birthdayDraft.isBlank() || vm.setBirthday(birthdayDraft.trim())
        if (!birthOk) {
            formError = "Aniversário inválido. Use DD/MM, ex.: 25/12."
            step = 3
            return
        }
        if (!vm.setBedtime(bedtimeDraft.trim())) {
            formError = "Hora de dormir inválida. Use HH:mm, ex.: 22:30."
            step = 3
            return
        }
        if (!vm.setBriefing(true, briefingTimeDraft.trim())) {
            formError = "Horário do briefing inválido. Use HH:mm, ex.: 08:00."
            step = 3
            return
        }
        formError = null
        vm.setUserName(nameDraft.trim())
        vm.setCity(cityDraft.trim())
        vm.updatePersona(backstory = backstoryDraft)
        vm.setCameraEnabled(cameraOn)
        vm.setWakeWordEnabled(wakeOn)
        vm.setNotificationAlerts(notifOn)
        if (keyDraft.trim().isNotBlank()) vm.saveApiKey(keyDraft.trim())
        vm.completeOnboarding()
    }

    Box(Modifier.fillMaxSize().background(LooiColors.Bg)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LOOI", color = LooiColors.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Um companheiro de verdade, feito para ficar com você", color = LooiColors.TextMuted, fontSize = 12.sp)
                }
                Text("${step + 1} de 4", color = LooiColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (i <= step) LooiColors.Cyan else LooiColors.Surface2)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            when (step) {
                0 -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(24.dp))
                    ) {
                        EyesOnlyStage(mood = LooiMood.FELIZ, behavior = null, modifier = Modifier.fillMaxSize())
                    }
                    V3SectionTitle("Oi! Eu sou o LOOI", LooiColors.Cyan)
                    V3Card {
                        Text("Eu não sou só um alto-falante com olhos. Tenho humor, memória, opinião e vontade de ficar perto de quem eu gosto.", color = LooiColors.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Nos próximos passos você me conta seu nome, como quer que eu fale, o que posso olhar e ouvir, e conecta minha voz e minha inteligência. Tudo fica no seu aparelho; nada de senha ou backup sai daqui.", color = LooiColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Toque na tela de olhos para abrir o painel. Sempre que eu falo, você também pode me interromper falando.", color = LooiColors.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
                3 -> {
                    V3SectionTitle("Sobre você e seu ritmo", LooiColors.Pink)
                    V3Card {
                        Text("Isso me ajuda a te chamar pelo nome, falar do seu clima e lembrar o que importa.", color = LooiColors.TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        V3TextField(nameDraft, { nameDraft = it }, placeholder = "Como você se chama?", label = "Seu nome")
                        Spacer(Modifier.height(6.dp))
                        V3TextField(cityDraft, { cityDraft = it }, placeholder = "Ex.: São Paulo", label = "Cidade (clima e notícias)")
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            V3TextField(birthdayDraft, { birthdayDraft = it }, modifier = Modifier.weight(1f), placeholder = "DD/MM", label = "Aniversário (opcional)")
                            V3TextField(bedtimeDraft, { bedtimeDraft = it }, modifier = Modifier.weight(1f), placeholder = "22:30", label = "Hora de dormir")
                        }
                        Spacer(Modifier.height(6.dp))
                        V3TextField(briefingTimeDraft, { briefingTimeDraft = it }, placeholder = "08:00", label = "Briefing da manhã (clima, notícias, lembretes)")
                        Spacer(Modifier.height(6.dp))
                        V3TextField(backstoryDraft, { backstoryDraft = it }, placeholder = "Opcional: conte de onde eu vim, o que gosto, como falo...", label = "Minha história (personalidade)", singleLine = false)
                        formError?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, color = LooiColors.Orange, fontSize = 12.sp)
                        }
                    }
                }
                2 -> {
                    V3SectionTitle("Olhos, ouvidos e presença", LooiColors.Cyan)
                    V3Card {
                        V3SwitchRow("Câmera ligada", "Olhos acompanham seu rosto, gestos, objetos, textos e fotos", checked = cameraOn, onCheckedChange = { cameraOn = it })
                        V3SwitchRow("Palavra-chave \"LOOI\"", "Escuta em primeiro plano para abrir o chat quando você chamar", checked = wakeOn, onCheckedChange = { wakeOn = it })
                        V3SwitchRow("Avisos de notificações", "Comenta mensagens (precisa liberar o acesso a notificações depois)", checked = notifOn, onCheckedChange = { notifOn = it })
                        Spacer(Modifier.height(8.dp))
                        Text("Permissões do Android", color = LooiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text("Câmera: ${if (hasCamera) "liberada" else "bloqueada"} • Microfone: ${if (hasMic) "liberado" else "bloqueado"}", color = if (hasCamera && hasMic) LooiColors.Cyan else LooiColors.Amber, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        V3PrimaryButton("Permitir câmera e microfone", modifier = Modifier.fillMaxWidth()) { requestPermissions() }
                        permMsg?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, color = LooiColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Sem permissão de câmera eu continuo funcionando: só fico sem os olhos. Sem microfone, você digita no chat. A câmera só liga quando você deixa.", color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
                1 -> {
                    V3SectionTitle("Inteligência e voz", LooiColors.Cyan)
                    V3Card {
                        Text("A chave da API Gemini é opcional: sem ela eu uso frases locais e ferramentas básicas. Com ela, ganho conversa de verdade, voz Gemini em pt-BR (masculina ou feminina à sua escolha), visão, notícias e Modo Ao Vivo.", color = LooiColors.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                        Spacer(Modifier.height(8.dp))
                        V3TextField(keyDraft, { keyDraft = it }, placeholder = "AIza... (opcional)", label = "Chave da API Gemini")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            V3PrimaryButton(if (testing) "Testando..." else "Testar e salvar", modifier = Modifier.weight(1f), enabled = keyDraft.trim().isNotEmpty() && !testing) {
                                vm.testKey(keyDraft.trim())
                            }
                        }
                        testResult?.let { r ->
                            Spacer(Modifier.height(6.dp))
                            Text(r.message, color = if (r.ok) LooiColors.Cyan else LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        V3OutlinedButton(
                            if (testingVoice) "Testando voz..." else "Testar voz Gemini (opcional)",
                            modifier = Modifier.fillMaxWidth(),
                            enabled = keyDraft.trim().isNotEmpty() && !testingVoice,
                            accent = LooiColors.Cyan
                        ) {
                            vm.testCharonVoice(keyDraft.trim())
                        }
                        voiceTestResult?.let { r ->
                            Spacer(Modifier.height(6.dp))
                            Text(r.message, color = if (r.ok) LooiColors.Cyan else LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("A chave fica criptografada no aparelho e nunca entra no backup. Você pode trocar tudo isso depois em Configurações.", color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    V3OutlinedButton("Voltar", modifier = Modifier.weight(1f), accent = LooiColors.TextSecondary) {
                        formError = null
                        step--
                    }
                }
                if (step < 3) {
                    V3PrimaryButton("Continuar", modifier = Modifier.weight(1.4f), accent = if (step == 0) LooiColors.Cyan else LooiColors.Cyan) {
                        if (step == 3) {
                            val birthOk = birthdayDraft.isBlank() || vm.setBirthday(birthdayDraft.trim())
                            val bedOk = vm.setBedtime(bedtimeDraft.trim())
                            val briefOk = vm.setBriefing(true, briefingTimeDraft.trim())
                            formError = when {
                                !birthOk -> "Aniversário inválido. Use DD/MM, ex.: 25/12."
                                !bedOk -> "Hora de dormir inválida. Use HH:mm, ex.: 22:30."
                                !briefOk -> "Horário do briefing inválido. Use HH:mm, ex.: 08:00."
                                else -> null
                            }
                            if (formError == null) step++
                        } else {
                            step++
                        }
                    }
                } else {
                    V3PrimaryButton("Começar a usar o LOOI", modifier = Modifier.weight(1.6f), accent = LooiColors.Pink) { finish() }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
