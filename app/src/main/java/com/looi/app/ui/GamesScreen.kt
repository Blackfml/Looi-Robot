package com.looi.app.ui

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.R
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun GamesV3Screen(
    vm: LooiViewModel,
    hasCamera: Boolean,
    modifier: Modifier = Modifier
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val phrase by vm.phrase.collectAsStateWithLifecycle()
    val challenge by vm.activeChallenge.collectAsStateWithLifecycle()
    val cameraReady = hasCamera && settings.cameraEnabled

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        V3ScreenHeader(
            title = stringResource(R.string.games_title),
            subtitle = stringResource(R.string.games_subtitle),
            accent = LooiColors.Amber
        )

        V3SectionTitle(stringResource(R.string.games_section_play), LooiColors.Amber)
        V3Card {
            Text(
                text = when (challenge) {
                    "SORRISO" -> stringResource(R.string.games_active_smile)
                    "PISCA" -> stringResource(R.string.games_active_blink)
                    else -> stringResource(R.string.games_no_challenge)
                },
                color = if (challenge == null) LooiColors.TextSecondary else LooiColors.Amber,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (phrase.isNotBlank()) stringResource(R.string.games_looi_said, phrase.take(180)) else stringResource(R.string.games_no_reply),
                color = LooiColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }

        V3SectionTitle(stringResource(R.string.games_jokenpo_label), LooiColors.Cyan)
        V3Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton(
                    text = stringResource(R.string.games_rock),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Cyan
                ) { vm.playJokenpo("pedra") }
                V3OutlinedButton(
                    text = stringResource(R.string.games_paper),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Cyan
                ) { vm.playJokenpo("papel") }
                V3OutlinedButton(
                    text = stringResource(R.string.games_scissors),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Cyan
                ) { vm.playJokenpo("tesoura") }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton(
                    text = stringResource(R.string.games_pet),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Pink
                ) { vm.onRobotTap() }
                V3OutlinedButton(
                    text = stringResource(R.string.games_joke),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Pink
                ) { vm.triggerJoke() }
            }
        }

        V3SectionTitle(stringResource(R.string.games_section_camera), LooiColors.Pink)
        V3Card {
            Text(
                text = stringResource(R.string.games_camera_desc),
                color = LooiColors.TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton(
                    text = stringResource(R.string.games_smile),
                    modifier = Modifier.weight(1f),
                    enabled = cameraReady,
                    accent = LooiColors.Amber
                ) { vm.startGame("SORRISO") }
                V3PrimaryButton(
                    text = stringResource(R.string.games_blink),
                    modifier = Modifier.weight(1f),
                    enabled = cameraReady,
                    accent = LooiColors.Amber
                ) { vm.startGame("PISCA") }
            }
            if (!cameraReady) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.games_camera_required),
                    color = LooiColors.Amber,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.games_camera_hint),
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}
