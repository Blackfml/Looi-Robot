package com.looi.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.R
import com.looi.app.viewmodel.LooiViewModel

private val BOX_TABS = listOf(
    BOX_TAB_MEMORIES,
    BOX_TAB_PEOPLE,
    BOX_TAB_DIARY,
    BOX_TAB_MUSIC
)

@Composable
private fun boxTabLabel(tab: Int): String = when (tab) {
    BOX_TAB_PEOPLE -> stringResource(R.string.box_tab_people)
    BOX_TAB_DIARY -> stringResource(R.string.box_tab_diary)
    BOX_TAB_MUSIC -> stringResource(R.string.box_tab_music)
    else -> stringResource(R.string.box_tab_memories)
}

@Composable
fun BoxV3Screen(
    vm: LooiViewModel,
    initialTab: Int,
    onPickMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeInitialTab = if (initialTab in BOX_TABS) initialTab else BOX_TAB_MEMORIES
    var tab by rememberSaveable(safeInitialTab) { mutableIntStateOf(safeInitialTab) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val facts by vm.facts.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            V3ScreenHeader(
                title = stringResource(R.string.box_title),
                subtitle = stringResource(R.string.box_subtitle),
                accent = LooiColors.Pink
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BOX_TABS.forEach { item ->
                    V3Chip(
                        label = boxTabLabel(item),
                        selected = tab == item,
                        accent = LooiColors.Pink
                    ) { tab = item }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                BOX_TAB_PEOPLE -> PeopleV3Screen(vm, Modifier.fillMaxSize())
                BOX_TAB_DIARY -> DiaryV3Screen(vm, Modifier.fillMaxSize())
                BOX_TAB_MUSIC -> MusicBoxPanel(vm, onPickMusic, Modifier.fillMaxSize())
                else -> MemoriesScreen(
                    facts = facts,
                    conversation = messages,
                    userName = settings.userName,
                    onAddFact = vm::addMemory,
                    onRemoveFact = vm::removeFact,
                    onClearConversation = vm::clearConversation,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun MusicBoxPanel(
    vm: LooiViewModel,
    onPickMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val musicPlaying by vm.music.playing.collectAsStateWithLifecycle()
    val musicTitle by vm.music.title.collectAsStateWithLifecycle()
    val musicError by vm.music.error.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        V3SectionTitle(stringResource(R.string.box_music_title), LooiColors.Pink)
        V3Card {
            Text(
                text = when {
                    musicTitle.isBlank() -> stringResource(R.string.box_music_empty)
                    musicPlaying -> stringResource(R.string.box_music_playing, musicTitle)
                    else -> stringResource(R.string.box_music_paused, musicTitle)
                },
                color = if (musicPlaying) LooiColors.Pink else LooiColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            musicError?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = LooiColors.Orange, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton(
                    text = if (musicPlaying) stringResource(R.string.box_music_pause) else stringResource(R.string.box_music_play),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Pink,
                    enabled = musicTitle.isNotBlank()
                ) { vm.toggleMusic() }
                V3OutlinedButton(
                    text = stringResource(R.string.box_music_choose),
                    modifier = Modifier.weight(1f),
                    accent = LooiColors.Pink
                ) { onPickMusic() }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton(
                    text = stringResource(R.string.box_music_previous),
                    modifier = Modifier.weight(1f),
                    enabled = musicTitle.isNotBlank()
                ) { vm.previousMusic() }
                V3OutlinedButton(
                    text = stringResource(R.string.box_music_next),
                    modifier = Modifier.weight(1f),
                    enabled = musicTitle.isNotBlank()
                ) { vm.nextMusic() }
                V3OutlinedButton(
                    text = stringResource(R.string.box_music_stop),
                    modifier = Modifier.weight(1f),
                    enabled = musicTitle.isNotBlank(),
                    accent = LooiColors.Orange
                ) { vm.stopMusic() }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.box_music_note, settings.looiName.ifBlank { "LOOI" }),
                color = LooiColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}
