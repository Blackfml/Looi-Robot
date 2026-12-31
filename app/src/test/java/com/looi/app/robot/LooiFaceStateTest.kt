package com.looi.app.robot

import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import org.junit.Assert.assertEquals
import org.junit.Test

class LooiFaceStateTest {
    @Test fun moodMapsToSpecifiedExpressions() {
        assertEquals(LooiFaceState.FELIZ, faceStateFor(LooiMood.FELIZ, null))
        assertEquals(LooiFaceState.BRAVO, faceStateFor(LooiMood.IRRITADO, null))
        assertEquals(LooiFaceState.TRISTE, faceStateFor(LooiMood.TRISTE, null))
        assertEquals(LooiFaceState.SURPRESO, faceStateFor(LooiMood.SURPRESO, null))
        assertEquals(LooiFaceState.CURIOSO, faceStateFor(LooiMood.CURIOSO, null))
        assertEquals(LooiFaceState.SONOLENTO, faceStateFor(LooiMood.SONOLENTO, null))
        assertEquals(LooiFaceState.DORMINDO, faceStateFor(LooiMood.DORMINDO, null))
        assertEquals(LooiFaceState.PISCADINHA, faceStateFor(LooiMood.BRINCALHAO, null))
        assertEquals(LooiFaceState.TIMIDO, faceStateFor(LooiMood.ENVERGONHADO, null))
        assertEquals(LooiFaceState.TRISTE, faceStateFor(LooiMood.SOLITARIO, null))
    }

    @Test fun behaviorAndSpecialFlagsMap() {
        assertEquals(LooiFaceState.OUVINDO, faceStateFor(LooiMood.FELIZ, LooiBehavior.ATENTO))
        assertEquals(LooiFaceState.AMOR, faceStateFor(LooiMood.FELIZ, LooiBehavior.CARINHOSO))
        assertEquals(LooiFaceState.TONTO, faceStateFor(LooiMood.FELIZ, null, dizzy = true))
        assertEquals(LooiFaceState.PISCADINHA, faceStateFor(LooiMood.FELIZ, null, wink = true))
        assertEquals(LooiFaceState.MUSICA, faceStateFor(LooiMood.FELIZ, null, musicPlaying = true))
    }

    @Test fun liveVoiceAndTextStatesTakePriority() {
        assertEquals(LooiFaceState.OUVINDO, faceStateFor(LooiMood.FELIZ, null, liveActive = true))
        assertEquals(LooiFaceState.FALANDO, faceStateFor(LooiMood.FELIZ, null, liveActive = true, liveAmplitude = 0.5f))
        assertEquals(LooiFaceState.PENSANDO, faceStateFor(LooiMood.FELIZ, null, ttsGenerating = true, speaking = true))
        assertEquals(LooiFaceState.FALANDO, faceStateFor(LooiMood.FELIZ, null, speaking = true, listening = true))
        assertEquals(LooiFaceState.OUVINDO, faceStateFor(LooiMood.IRRITADO, LooiBehavior.TRAVESSO, listening = true))
    }
}
