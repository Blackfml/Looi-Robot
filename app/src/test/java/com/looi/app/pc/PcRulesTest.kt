package com.looi.app.pc

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PcRulesTest {
    @Test fun sensitiveAppsAreBlocked() {
        assertTrue(PcRules.isSensitive("Nubank", "Saldo da conta"))
        assertTrue(PcRules.isSensitive("Chrome", "1password - cofre"))
        assertTrue(PcRules.isSensitive("Chrome", "Janela anônima"))
        assertFalse(PcRules.isSensitive("Code", "MainActivity.kt"))
    }

    @Test fun customExtraTermsAreCaseInsensitive() {
        assertTrue(PcRules.isSensitive("Chrome", "Abrindo Portal da Empresa", listOf("portal da empresa")))
        assertFalse(PcRules.isSensitive("Chrome", "Notícias", listOf("")))
    }

    @Test fun focusAndLeisureClassification() {
        assertTrue(PcRules.isFocusApp("Code", "MainActivity.kt"))
        assertTrue(PcRules.isLeisureApp("Netflix", "Série"))
        assertFalse(PcRules.isFocusApp("Netflix", "Série"))
    }

    @Test fun healthyPauseOnlyAfterTwoHoursInFocus() {
        assertNull(PcRules.healthyPauseMessage("Code", "Main.kt", 119))
        assertNotNull(PcRules.healthyPauseMessage("Code", "Main.kt", 120))
        assertNull(PcRules.healthyPauseMessage("Netflix", "Série", 180))
    }

    @Test fun cinemaSuggestionOnlyAtNight() {
        assertNull(PcRules.cinemaSuggestion("Netflix", "Série", 10))
        assertNotNull(PcRules.cinemaSuggestion("Netflix", "Série", 22))
        assertNotNull(PcRules.cinemaSuggestion("Netflix", "Série", 0))
    }

    @Test fun idleMessagesThresholds() {
        assertNull(PcRules.idleMessage(899))
        assertNotNull(PcRules.idleMessage(900))
        assertNotNull(PcRules.idleMessage(1800))
        assertTrue(PcRules.idleMessage(1800)!!.contains("esperando"))
    }
}
