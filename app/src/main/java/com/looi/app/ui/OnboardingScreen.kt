package com.looi.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.R
import com.looi.app.robot.LooiFaceStage
import com.looi.app.robot.LooiFaceState
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun OnboardingScreen(vm: LooiViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val testingVoice by vm.testingVoice.collectAsStateWithLifecycle()
    val voiceTestResult by vm.voiceTestResult.collectAsStateWithLifecycle()

    var step by rememberSaveable { mutableIntStateOf(0) }
    var nameDraft by rememberSaveable { mutableStateOf(settings.userName) }
    var keyDraft by rememberSaveable { mutableStateOf(settings.apiKey) }
    var cameraOn by rememberSaveable { mutableStateOf(settings.cameraEnabled) }
    var wakeOn by rememberSaveable { mutableStateOf(settings.wakeWordEnabled) }
    var notifOn by rememberSaveable { mutableStateOf(settings.notificationAlerts) }
    var permTick by remember { mutableIntStateOf(0) }
    var permMsg by remember { mutableStateOf<String?>(null) }

    val permBothMsg = stringResource(R.string.onboarding_perm_both)
    val permCamOnlyMsg = stringResource(R.string.onboarding_perm_cam_only)
    val permMicOnlyMsg = stringResource(R.string.onboarding_perm_mic_only)
    val permNoneMsg = stringResource(R.string.onboarding_perm_none)

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permTick++
        val cam = result[Manifest.permission.CAMERA] == true
        val mic = result[Manifest.permission.RECORD_AUDIO] == true
        permMsg = when {
            cam && mic -> permBothMsg
            cam -> permCamOnlyMsg
            mic -> permMicOnlyMsg
            else -> permNoneMsg
        }
    }

    fun requestPermissions() {
        val list = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        permissionLauncher.launch(list.toTypedArray())
    }

    val hasCamera = remember(permTick) { ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == 0 }
    val hasMic = remember(permTick) { ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == 0 }

    fun finish() {
        vm.setUserName(nameDraft.trim())
        vm.setCameraEnabled(cameraOn)
        vm.setWakeWordEnabled(wakeOn)
        vm.setNotificationAlerts(notifOn)
        if (keyDraft.trim().isNotBlank()) vm.saveApiKey(keyDraft.trim())
        vm.completeOnboarding()
    }

    BackHandler(enabled = step > 0) { step-- }

    Box(Modifier.fillMaxSize().background(LooiColors.Bg)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.onboarding_brand),
                        color = LooiColors.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        stringResource(R.string.onboarding_tagline),
                        color = LooiColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
                Text(
                    stringResource(R.string.onboarding_step_format, step + 1, 2),
                    color = LooiColors.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(2) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (i <= step) LooiColors.Cyan else LooiColors.Surface2)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            when (step) {
                0 -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(24.dp))
                    ) {
                        LooiFaceStage(state = LooiFaceState.FELIZ, modifier = Modifier.fillMaxSize())
                    }
                    V3SectionTitle(stringResource(R.string.onboarding_title_hello), LooiColors.Cyan)
                    V3Card {
                        Text(
                            stringResource(R.string.onboarding_hello_body),
                            color = LooiColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.onboarding_hello_tip),
                            color = LooiColors.TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    V3SectionTitle(stringResource(R.string.onboarding_name_label), LooiColors.Pink)
                    V3Card {
                        V3TextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            placeholder = stringResource(R.string.onboarding_name_placeholder)
                        )
                    }
                    V3SectionTitle(stringResource(R.string.onboarding_permissions_title), LooiColors.Cyan)
                    V3Card {
                        V3SwitchRow(
                            title = stringResource(R.string.onboarding_camera_switch),
                            subtitle = stringResource(R.string.onboarding_camera_switch_desc),
                            checked = cameraOn,
                            onCheckedChange = { cameraOn = it }
                        )
                        V3SwitchRow(
                            title = stringResource(R.string.onboarding_wake_switch),
                            subtitle = stringResource(R.string.onboarding_wake_switch_desc),
                            checked = wakeOn,
                            onCheckedChange = { wakeOn = it }
                        )
                        V3SwitchRow(
                            title = stringResource(R.string.onboarding_notif_switch),
                            subtitle = stringResource(R.string.onboarding_notif_switch_desc),
                            checked = notifOn,
                            onCheckedChange = { notifOn = it }
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(
                                R.string.onboarding_permissions_format,
                                stringResource(if (hasCamera) R.string.onboarding_perm_cam_granted else R.string.onboarding_perm_cam_blocked),
                                stringResource(if (hasMic) R.string.onboarding_perm_mic_granted else R.string.onboarding_perm_mic_blocked)
                            ),
                            color = if (hasCamera && hasMic) LooiColors.Cyan else LooiColors.Amber,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        V3PrimaryButton(
                            text = stringResource(R.string.onboarding_allow_camera_mic),
                            modifier = Modifier.fillMaxWidth()
                        ) { requestPermissions() }
                        permMsg?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, color = LooiColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.onboarding_permissions_note),
                            color = LooiColors.TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
                else -> {
                    V3SectionTitle(stringResource(R.string.onboarding_title_voice), LooiColors.Cyan)
                    V3Card {
                        Text(
                            stringResource(R.string.onboarding_voice_body),
                            color = LooiColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        V3TextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            placeholder = stringResource(R.string.onboarding_key_placeholder),
                            label = stringResource(R.string.onboarding_key_label)
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            V3PrimaryButton(
                                text = if (testing) stringResource(R.string.onboarding_test_saving) else stringResource(R.string.onboarding_test_save),
                                modifier = Modifier.weight(1f),
                                enabled = keyDraft.trim().isNotEmpty() && !testing
                            ) { vm.testKey(keyDraft.trim()) }
                        }
                        testResult?.let { r ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                r.message,
                                color = if (r.ok) LooiColors.Cyan else LooiColors.Orange,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        V3OutlinedButton(
                            text = if (testingVoice) stringResource(R.string.onboarding_testing_voice) else stringResource(R.string.onboarding_test_voice),
                            modifier = Modifier.fillMaxWidth(),
                            enabled = keyDraft.trim().isNotEmpty() && !testingVoice,
                            accent = LooiColors.Cyan
                        ) { vm.testCharonVoice(keyDraft.trim()) }
                        voiceTestResult?.let { r ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                r.message,
                                color = if (r.ok) LooiColors.Cyan else LooiColors.Orange,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.onboarding_key_note),
                            color = LooiColors.TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    V3OutlinedButton(
                        text = stringResource(R.string.onboarding_back),
                        modifier = Modifier.weight(1f),
                        accent = LooiColors.TextSecondary
                    ) { step-- }
                }
                if (step == 0) {
                    V3PrimaryButton(
                        text = stringResource(R.string.onboarding_continue),
                        modifier = Modifier.weight(1.4f)
                    ) { step = 1 }
                } else {
                    V3PrimaryButton(
                        text = stringResource(R.string.onboarding_start),
                        modifier = Modifier.weight(1.6f),
                        accent = LooiColors.Pink
                    ) { finish() }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
