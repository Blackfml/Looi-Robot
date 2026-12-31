package com.looi.app.mic

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MicState {
    IDLE,
    WAKE,
    CHAT,
    GERANDO_VOZ,
    FALANDO,
    LIVE
}

object MicCoordinator {
    private val _state = MutableStateFlow(MicState.IDLE)
    val state: StateFlow<MicState> = _state.asStateFlow()

    @Volatile
    var wakeMicHeld: Boolean = false
        private set

    fun resolve(
        wakeEnabled: Boolean,
        hasMicPermission: Boolean,
        liveActive: Boolean,
        ttsGenerating: Boolean,
        speaking: Boolean,
        chatActive: Boolean,
        chatListening: Boolean = false,
        thinking: Boolean = false,
        wakeConversation: Boolean = false
    ): MicState {
        if (liveActive) return MicState.LIVE
        if (!hasMicPermission) return MicState.IDLE
        if (ttsGenerating) return MicState.GERANDO_VOZ
        if (speaking) return MicState.FALANDO
        if (chatActive || chatListening || thinking || wakeConversation) return MicState.CHAT
        if (wakeEnabled) return MicState.WAKE
        return MicState.IDLE
    }

    fun setState(next: MicState) {
        _state.value = next
    }

    fun setWakeMicHeld(held: Boolean) {
        wakeMicHeld = held
    }

    fun reset() {
        _state.value = MicState.IDLE
        wakeMicHeld = false
    }
}
