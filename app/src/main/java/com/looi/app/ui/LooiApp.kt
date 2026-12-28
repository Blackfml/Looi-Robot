package com.looi.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun LooiApp(vm: LooiViewModel) {
    val mood by vm.mood.collectAsStateWithLifecycle()
    val behavior by vm.behavior.collectAsStateWithLifecycle()
    val phrase by vm.phrase.collectAsStateWithLifecycle()
    val agenda by vm.agenda.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val facts by vm.facts.collectAsStateWithLifecycle()
    val muted by vm.muted.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val thinking by vm.thinking.collectAsStateWithLifecycle()
    val aiError by vm.aiError.collectAsStateWithLifecycle()
    val voiceNotice by vm.voiceNotice.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val testingVoice by vm.testingVoice.collectAsStateWithLifecycle()
    val voiceTestResult by vm.voiceTestResult.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(LooiTab.ROBOT) }
    var chatOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(tab) {
        if (tab == LooiTab.SETTINGS) vm.refreshUsage()
    }

    LooiBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            LooiTopBar(
                mood = mood,
                behavior = behavior,
                muted = muted,
                onToggleMute = vm::toggleMute
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (tab) {
                    LooiTab.ROBOT -> HomeScreen(
                        mood = mood,
                        behavior = behavior,
                        phrase = phrase,
                        thinking = thinking,
                        onSelectMood = vm::selectMood,
                        onTriggerBehavior = { vm.triggerBehavior(it) },
                        onRobotTap = vm::onRobotTap,
                        onRobotLongPress = vm::onRobotLongPress,
                        onRobotDoubleTap = vm::onRobotDoubleTap,
                        onJoke = vm::triggerJoke,
                        onCarinho = vm::onRobotTap,
                        onWeather = vm::checkWeather,
                        onTalk = { chatOpen = true }
                    )
                    LooiTab.MEMORIES -> MemoriesScreen(
                        facts = facts,
                        conversation = messages,
                        userName = settings.userName,
                        onAddFact = vm::addMemory,
                        onRemoveFact = vm::removeFact,
                        onClearConversation = vm::clearConversation
                    )
                    LooiTab.AGENDA -> AgendaScreen(
                        items = agenda,
                        onAdd = vm::addAgendaItem,
                        onRemove = vm::removeAgenda
                    )
                    LooiTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        usage = usage,
                        testing = testing,
                        testResult = testResult,
                        aiError = aiError,
                        voiceNotice = voiceNotice,
                        testingVoice = testingVoice,
                        voiceTestResult = voiceTestResult,
                        conversationCount = messages.size,
                        onSaveApiKey = vm::saveApiKey,
                        onTestKey = vm::testKey,
                        onClearTestResult = vm::clearTestResult,
                        onTestCharonVoice = vm::testCharonVoice,
                        onRetryCharon = vm::retryCharonNow,
                        onClearTtsCache = vm::clearTtsCache,
                        onClearVoiceNotice = vm::clearVoiceNotice,
                        onClearVoiceTestResult = vm::clearVoiceTestResult,
                        onUserNameChange = vm::setUserName,
                        onCityChange = vm::setCity,
                        onAiEnabledChange = vm::setAiEnabled,
                        onProactivityChange = vm::setProactivity,
                        onCharonChange = vm::setCharonVoice,
                        onNeverGoogleVoiceChange = vm::setNeverGoogleVoice,
                        onKeepScreenOnChange = vm::setKeepScreenOn,
                        onTextModelChange = vm::setTextModel,
                        onEconomyChange = vm::setEconomy,
                        onResetUsage = vm::resetUsage,
                        onClearAiError = vm::clearAiError,
                        onClearConversation = vm::clearConversation
                    )
                }
            }
            LooiBottomBar(
                selected = tab,
                onSelect = { tab = it }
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
                onSend = vm::sendMessage,
                onDismiss = { chatOpen = false },
                onRobotTap = vm::onRobotTap,
                onRobotLongPress = vm::onRobotLongPress,
                onRobotDoubleTap = vm::onRobotDoubleTap
            )
        }
    }
}
