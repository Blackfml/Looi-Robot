package com.looi.app.robot

import com.looi.app.model.ExprStyle
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood

enum class LooiFaceState {
    NEUTRO,
    OUVINDO,
    PENSANDO,
    FALANDO,
    FELIZ,
    TRISTE,
    BRAVO,
    SURPRESO,
    CURIOSO,
    AMOR,
    TIMIDO,
    SONOLENTO,
    DORMINDO,
    TONTO,
    PISCADINHA,
    MUSICA
}

fun faceStateFor(
    mood: LooiMood,
    behavior: LooiBehavior?,
    speaking: Boolean = false,
    listening: Boolean = false,
    thinking: Boolean = false,
    ttsGenerating: Boolean = false,
    liveActive: Boolean = false,
    liveAmplitude: Float = 0f,
    wink: Boolean = false,
    winkLeft: Boolean = false,
    winkRight: Boolean = false,
    dizzy: Boolean = false,
    musicPlaying: Boolean = false
): LooiFaceState {
    if (liveActive) {
        return if (liveAmplitude > 0.12f) LooiFaceState.FALANDO else LooiFaceState.OUVINDO
    }
    if (ttsGenerating || thinking) return LooiFaceState.PENSANDO
    if (speaking) return LooiFaceState.FALANDO
    if (listening) return LooiFaceState.OUVINDO
    if (dizzy) return LooiFaceState.TONTO
    if (wink || winkLeft || winkRight) return LooiFaceState.PISCADINHA
    if (musicPlaying) return LooiFaceState.MUSICA
    behavior?.let { return fromExpr(it.style) }
    return fromMood(mood)
}

private fun fromMood(mood: LooiMood): LooiFaceState = when (mood) {
    LooiMood.FELIZ, LooiMood.EMPOLGADO -> LooiFaceState.FELIZ
    LooiMood.IRRITADO -> LooiFaceState.BRAVO
    LooiMood.TRISTE, LooiMood.SOLITARIO -> LooiFaceState.TRISTE
    LooiMood.SURPRESO, LooiMood.ASSUSTADO -> LooiFaceState.SURPRESO
    LooiMood.CURIOSO -> LooiFaceState.CURIOSO
    LooiMood.SONOLENTO -> LooiFaceState.SONOLENTO
    LooiMood.DORMINDO -> LooiFaceState.DORMINDO
    LooiMood.BRINCALHAO -> LooiFaceState.PISCADINHA
    LooiMood.ENVERGONHADO -> LooiFaceState.TIMIDO
}

private fun fromExpr(style: ExprStyle): LooiFaceState = when (style) {
    ExprStyle.HAPPY, ExprStyle.EXCITED, ExprStyle.PLAYFUL -> LooiFaceState.FELIZ
    ExprStyle.ANGRY, ExprStyle.COMPETITIVE -> LooiFaceState.BRAVO
    ExprStyle.SAD, ExprStyle.LONELY -> LooiFaceState.TRISTE
    ExprStyle.SURPRISED, ExprStyle.SCARED -> LooiFaceState.SURPRESO
    ExprStyle.CURIOUS, ExprStyle.EXPLORER, ExprStyle.SARCASTIC, ExprStyle.SUSPICIOUS -> LooiFaceState.CURIOSO
    ExprStyle.SLEEPY -> LooiFaceState.SONOLENTO
    ExprStyle.ASLEEP -> LooiFaceState.DORMINDO
    ExprStyle.SHY -> LooiFaceState.TIMIDO
    ExprStyle.ATTENTIVE -> LooiFaceState.OUVINDO
    ExprStyle.CLINGY, ExprStyle.AFFECTIONATE -> LooiFaceState.AMOR
    ExprStyle.MISCHIEVOUS -> LooiFaceState.PISCADINHA
}
