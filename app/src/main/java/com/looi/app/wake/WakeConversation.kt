package com.looi.app.wake

enum class WakeConversationStage {
    IDLE,
    LISTENING,
    BUSY,
    FOLLOW_UP
}

data class WakeConversationState(
    val stage: WakeConversationStage = WakeConversationStage.IDLE,
    val deadlineUptimeMs: Long = 0L
) {
    val active: Boolean get() = stage != WakeConversationStage.IDLE
    val listening: Boolean get() = stage == WakeConversationStage.LISTENING || stage == WakeConversationStage.FOLLOW_UP
    val followUp: Boolean get() = stage == WakeConversationStage.FOLLOW_UP

    fun start(now: Long, windowMs: Long = LISTEN_WINDOW_MS): WakeConversationState =
        WakeConversationState(WakeConversationStage.LISTENING, now + windowMs)

    fun commandCaptured(): WakeConversationState =
        WakeConversationState(WakeConversationStage.BUSY)

    fun speechDetected(now: Long, graceMs: Long = SPEECH_GRACE_MS): WakeConversationState {
        if (!listening) return this
        return copy(deadlineUptimeMs = maxOf(deadlineUptimeMs, now + graceMs))
    }

    fun replyFinished(
        continuous: Boolean,
        now: Long,
        windowMs: Long = FOLLOW_UP_WINDOW_MS
    ): WakeConversationState {
        if (stage != WakeConversationStage.BUSY) return this
        return if (continuous) {
            WakeConversationState(WakeConversationStage.FOLLOW_UP, now + windowMs)
        } else {
            WakeConversationState()
        }
    }

    fun bargeIn(now: Long, windowMs: Long = LISTEN_WINDOW_MS): WakeConversationState {
        if (stage != WakeConversationStage.BUSY) return this
        return WakeConversationState(WakeConversationStage.LISTENING, now + windowMs)
    }

    fun isExpired(now: Long): Boolean =
        listening && deadlineUptimeMs > 0L && now >= deadlineUptimeMs

    fun resetDeadline(stage: WakeConversationStage, now: Long, windowMs: Long = LISTEN_WINDOW_MS): WakeConversationState {
        if (stage != WakeConversationStage.LISTENING && stage != WakeConversationStage.FOLLOW_UP) {
            return WakeConversationState()
        }
        return WakeConversationState(stage, now + windowMs)
    }

    companion object {
        const val LISTEN_WINDOW_MS = 8_000L
        const val FOLLOW_UP_WINDOW_MS = 8_000L
        const val SPEECH_GRACE_MS = 5_000L
    }
}
