package com.looi.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.R
import com.looi.app.model.LooiMood
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun PersonalizationV3Screen(
    vm: LooiViewModel,
    modifier: Modifier = Modifier
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val mood by vm.mood.collectAsStateWithLifecycle()
    val behavior by vm.behavior.collectAsStateWithLifecycle()

    var looiNameDraft by rememberSaveable(settings.looiName) { mutableStateOf(settings.looiName) }
    var nameDraft by rememberSaveable(settings.userName) { mutableStateOf(settings.userName) }
    var cityDraft by rememberSaveable(settings.city) { mutableStateOf(settings.city) }
    var birthdayDraft by rememberSaveable(settings.birthday) { mutableStateOf(settings.birthday) }
    var bedtimeDraft by rememberSaveable(settings.bedtime) { mutableStateOf(settings.bedtime) }
    var backstoryDraft by rememberSaveable(settings.backstory) { mutableStateOf(settings.backstory) }
    var profileMsg by remember { mutableStateOf<String?>(null) }
    var cityMsg by remember { mutableStateOf<String?>(null) }

    val invalidBirthday = stringResource(R.string.personalization_invalid_birthday)
    val invalidBedtime = stringResource(R.string.personalization_invalid_bedtime)
    val locationDenied = stringResource(R.string.personalization_location_denied)
    val savedProfileFormat = stringResource(R.string.personalization_profile_saved)

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.detectCityFromLocation { msg ->
                cityMsg = msg
                cityDraft = vm.settings.value.city
            }
        } else {
            cityMsg = locationDenied
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        V3ScreenHeader(
            title = stringResource(R.string.personalization_title),
            subtitle = stringResource(R.string.personalization_subtitle),
            accent = LooiColors.Pink
        )

        V3SectionTitle(stringResource(R.string.personalization_section_profile), LooiColors.Pink)
        V3Card {
            V3TextField(
                value = looiNameDraft,
                onValueChange = { looiNameDraft = it },
                placeholder = stringResource(R.string.personalization_looi_name_placeholder),
                label = stringResource(R.string.personalization_looi_name_label)
            )
            Spacer(Modifier.height(6.dp))
            V3TextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                placeholder = stringResource(R.string.personalization_user_name_placeholder),
                label = stringResource(R.string.personalization_user_name_label)
            )
            Spacer(Modifier.height(6.dp))
            V3TextField(
                value = cityDraft,
                onValueChange = { cityDraft = it },
                placeholder = stringResource(R.string.personalization_city_placeholder),
                label = stringResource(R.string.personalization_city_label)
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                V3OutlinedButton(
                    text = stringResource(R.string.personalization_use_location),
                    accent = LooiColors.Pink
                ) { locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                cityMsg?.let { Text(it, color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp) }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3TextField(
                    value = birthdayDraft,
                    onValueChange = { birthdayDraft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = stringResource(R.string.personalization_birthday_placeholder),
                    label = stringResource(R.string.personalization_birthday_label)
                )
                V3TextField(
                    value = bedtimeDraft,
                    onValueChange = { bedtimeDraft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = stringResource(R.string.personalization_bedtime_placeholder),
                    label = stringResource(R.string.personalization_bedtime_label)
                )
            }
            Spacer(Modifier.height(6.dp))
            V3TextField(
                value = backstoryDraft,
                onValueChange = { backstoryDraft = it },
                placeholder = stringResource(R.string.personalization_backstory_placeholder),
                label = stringResource(R.string.personalization_backstory_label),
                singleLine = false
            )
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton(
                text = stringResource(R.string.personalization_save_profile),
                accent = LooiColors.Pink
            ) {
                vm.setLooiName(looiNameDraft.trim())
                vm.setUserName(nameDraft.trim())
                vm.setCity(cityDraft.trim())
                vm.updatePersona(backstory = backstoryDraft)
                val birthOk = vm.setBirthday(birthdayDraft.trim())
                val bedOk = vm.setBedtime(bedtimeDraft.trim())
                profileMsg = when {
                    !birthOk -> invalidBirthday
                    !bedOk -> invalidBedtime
                    else -> savedProfileFormat.replace(
                        "%1\$s",
                        vm.settings.value.looiName.ifBlank { "LOOI" }
                    )
                }
            }
            profileMsg?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }

        V3SectionTitle(stringResource(R.string.personalization_section_persona), LooiColors.Pink)
        V3Card {
            V3BipolarSlider(
                leftLabel = stringResource(R.string.personalization_slider_sweet),
                rightLabel = stringResource(R.string.personalization_slider_sarcasm),
                value = settings.sarcasm - settings.affection,
                accent = LooiColors.Pink
            ) { v ->
                vm.updatePersona(
                    affection = ((1f - v) / 2f).coerceIn(0f, 1f),
                    sarcasm = ((1f + v) / 2f).coerceIn(0f, 1f)
                )
            }
            V3BipolarSlider(
                leftLabel = stringResource(R.string.personalization_slider_calm),
                rightLabel = stringResource(R.string.personalization_slider_energy),
                value = settings.energy * 2f - 1f,
                accent = LooiColors.Pink
            ) { v ->
                vm.updatePersona(energy = ((v + 1f) / 2f).coerceIn(0f, 1f))
            }
            V3BipolarSlider(
                leftLabel = stringResource(R.string.personalization_slider_reserved),
                rightLabel = stringResource(R.string.personalization_slider_talkative),
                value = settings.talkativeness * 2f - 1f,
                accent = LooiColors.Pink
            ) { v ->
                vm.updatePersona(talkativeness = ((v + 1f) / 2f).coerceIn(0f, 1f))
            }
        }

        V3SectionTitle(stringResource(R.string.personalization_section_mood), LooiColors.Cyan)
        V3Card {
            val moods = listOf(
                LooiMood.FELIZ,
                LooiMood.CURIOSO,
                LooiMood.BRINCALHAO,
                LooiMood.EMPOLGADO,
                LooiMood.TRISTE,
                LooiMood.IRRITADO,
                LooiMood.SONOLENTO
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                moods.forEach { item ->
                    V3Chip(
                        label = item.label,
                        selected = (behavior == null && mood == item),
                        accent = item.accent
                    ) { vm.selectMood(item) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.personalization_mood_note),
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}
