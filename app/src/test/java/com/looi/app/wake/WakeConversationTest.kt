package com.looi.app.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeConversationTest {
    @Test fun startsListeningForTheWindowAndExpiresOnDeadline() {
        val state = WakeConversationState().start(now = 1_000L)
        assertEquals(WakeConversationStage.LISTENING, state.stage)
        assertTrue(state.active)
        assertTrue(state.listening)
        assertFalse(state.followUp)
        assertFalse(state.isExpired(8_999L))
        assertTrue(state.isExpired(9_000L))
    }

    @Test fun speechExtendsTheWindowWithoutShorteningIt() {
        val initial = WakeConversationState().start(now = 0L)
        val extended = initial.speechDetected(now = 7_500L, graceMs = 5_000L)
        assertEquals(12_500L, extended.deadlineUptimeMs)
        val unchanged = extended.speechDetected(now = 7_600L, graceMs = 100L)
        assertEquals(12_500L, unchanged.deadlineUptimeMs)
        assertTrue(extended.isExpired(12_500L))
    }

    @Test fun replyOpensFollowUpOnlyWhenContinuousIsEnabled() {
        val busy = WakeConversationState().start(now = 0L).commandCaptured()
        assertEquals(WakeConversationStage.BUSY, busy.stage)
        assertFalse(busy.listening)
        assertFalse(busy.isExpired(999_999L))

        val followUp = busy.replyFinished(continuous = true, now = 2_000L)
        assertEquals(WakeConversationStage.FOLLOW_UP, followUp.stage)
        assertTrue(followUp.followUp)
        assertTrue(followUp.listening)
        assertEquals(10_000L, followUp.deadlineUptimeMs)

        val finished = busy.replyFinished(continuous = false, now = 2_000L)
        assertEquals(WakeConversationStage.IDLE, finished.stage)
        assertFalse(finished.active)
    }

    @Test fun bargeInOnlyWorksWhileBusy() {
        val busy = WakeConversationState().commandCaptured()
        val listening = busy.bargeIn(now = 4_000L)
        assertEquals(WakeConversationStage.LISTENING, listening.stage)
        assertEquals(12_000L, listening.deadlineUptimeMs)
        assertEquals(listening, listening.bargeIn(now = 5_000L))
    }

    @Test fun cancelledSessionDoesNotRestartOnLateEvents() {
        val idle = WakeConversationState()
        assertEquals(idle, idle.replyFinished(continuous = true, now = 1_000L))
        assertEquals(idle, idle.bargeIn(now = 1_000L))
        assertEquals(idle, idle.speechDetected(now = 1_000L))
        assertFalse(idle.isExpired(999_999L))
    }

    @Test fun resetDeadlineKeepsOnlyListeningStages() {
        val followUp = WakeConversationState().commandCaptured()
            .replyFinished(continuous = true, now = 1_000L)
            .resetDeadline(WakeConversationStage.FOLLOW_UP, now = 5_000L)
        assertEquals(WakeConversationStage.FOLLOW_UP, followUp.stage)
        assertEquals(13_000L, followUp.deadlineUptimeMs)
        assertEquals(WakeConversationState(), followUp.resetDeadline(WakeConversationStage.BUSY, now = 5_000L))
    }
}
