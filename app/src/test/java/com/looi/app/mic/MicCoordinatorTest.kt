package com.looi.app.mic

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicCoordinatorTest {
    @After fun tearDown() = MicCoordinator.reset()

    private fun resolve(
        wake: Boolean = true,
        permission: Boolean = true,
        live: Boolean = false,
        generating: Boolean = false,
        speaking: Boolean = false,
        chat: Boolean = false,
        listening: Boolean = false,
        thinking: Boolean = false,
        wakeConversation: Boolean = false
    ) = MicCoordinator.resolve(
        wakeEnabled = wake,
        hasMicPermission = permission,
        liveActive = live,
        ttsGenerating = generating,
        speaking = speaking,
        chatActive = chat,
        chatListening = listening,
        thinking = thinking,
        wakeConversation = wakeConversation
    )

    @Test fun liveHasHighestPriority() {
        assertEquals(
            MicState.LIVE,
            resolve(live = true, generating = true, speaking = true, chat = true, listening = true)
        )
    }

    @Test fun voiceGenerationAndSpeechBlockChatAndWake() {
        assertEquals(MicState.GERANDO_VOZ, resolve(generating = true, chat = true, listening = true))
        assertEquals(MicState.FALANDO, resolve(speaking = true, chat = true, listening = true))
    }

    @Test fun chatAndThinkingBlockWake() {
        assertEquals(MicState.CHAT, resolve(chat = true))
        assertEquals(MicState.CHAT, resolve(listening = true))
        assertEquals(MicState.CHAT, resolve(thinking = true))
        assertEquals(MicState.CHAT, resolve(wakeConversation = true))
    }

    @Test fun wakeOnlyWhenEnabledAndPermitted() {
        assertEquals(MicState.WAKE, resolve(wake = true))
        assertEquals(MicState.IDLE, resolve(wake = false))
        assertEquals(MicState.IDLE, resolve(permission = false))
        assertEquals(MicState.IDLE, resolve(wake = false, permission = false))
    }

    @Test fun wakeHandshakeIsTrackedSeparately() {
        assertFalse(MicCoordinator.wakeMicHeld)
        MicCoordinator.setWakeMicHeld(true)
        assertTrue(MicCoordinator.wakeMicHeld)
        MicCoordinator.setWakeMicHeld(false)
        assertFalse(MicCoordinator.wakeMicHeld)
    }
}
