package com.looi.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.R
import com.looi.app.model.PhotoFilter
import com.looi.app.screen.PhoneScreenCapture
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun CameraV3Screen(
    vm: LooiViewModel,
    hasCamera: Boolean,
    onPermissions: () -> Unit,
    onLookScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val cameraError by vm.cameraController.error.collectAsStateWithLifecycle()
    val screenActive by PhoneScreenCapture.active.collectAsStateWithLifecycle()
    var photoFilter by rememberSaveable { mutableStateOf(PhotoFilter.NATURAL) }
    val canSee = settings.cameraEnabled && hasCamera

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        V3ScreenHeader(
            title = stringResource(R.string.camera_title),
            subtitle = stringResource(R.string.camera_subtitle),
            accent = LooiColors.Pink
        )

        V3SectionTitle(stringResource(R.string.camera_section_eyes), LooiColors.Pink)
        V3Card {
            V3SwitchRow(
                title = stringResource(R.string.camera_switch_title),
                subtitle = stringResource(R.string.camera_switch_desc),
                checked = settings.cameraEnabled,
                accent = LooiColors.Pink,
                onCheckedChange = vm::setCameraEnabled
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    !settings.cameraEnabled -> stringResource(R.string.camera_status_off)
                    !hasCamera -> stringResource(R.string.camera_status_no_permission)
                    else -> stringResource(R.string.camera_status_ready)
                },
                color = if (canSee) LooiColors.Cyan else LooiColors.Amber,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            cameraError?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
            }
            if (!hasCamera) {
                Spacer(Modifier.height(8.dp))
                V3OutlinedButton(
                    text = stringResource(R.string.camera_allow_permissions),
                    modifier = Modifier.fillMaxWidth(),
                    accent = LooiColors.Amber
                ) { onPermissions() }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton(
                    text = stringResource(R.string.camera_look),
                    modifier = Modifier.weight(1f),
                    enabled = canSee,
                    accent = LooiColors.Cyan
                ) { vm.lookAtCamera() }
                V3OutlinedButton(
                    text = stringResource(R.string.camera_read_text),
                    modifier = Modifier.weight(1f),
                    enabled = canSee,
                    accent = LooiColors.Cyan
                ) { vm.readTextFromCamera() }
            }
        }

        V3SectionTitle(stringResource(R.string.camera_section_phone), LooiColors.Cyan)
        V3Card {
            V3OutlinedButton(
                text = if (screenActive) stringResource(R.string.camera_look_phone_active) else stringResource(R.string.camera_look_phone),
                modifier = Modifier.fillMaxWidth(),
                accent = LooiColors.Cyan
            ) { onLookScreen() }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (screenActive) stringResource(R.string.camera_phone_note_active) else stringResource(R.string.camera_phone_note),
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        V3SectionTitle(stringResource(R.string.camera_section_photo), LooiColors.Pink)
        V3Card {
            V3Label(stringResource(R.string.camera_filter_label))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PhotoFilter.entries.forEach { filter ->
                    V3Chip(filter.label, selected = photoFilter == filter, accent = LooiColors.Pink) { photoFilter = filter }
                }
            }
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton(
                text = stringResource(R.string.camera_take_photo),
                modifier = Modifier.fillMaxWidth(),
                accent = LooiColors.Pink
            ) { vm.takePhoto(photoFilter) }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.camera_people_note),
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}
