package com.looi.app.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakePhraseMatcherTest {
    @Test fun matchesBrandAndModelVariants() {
        assertTrue(WakePhraseMatcher.matches("LOOI"))
        assertTrue(WakePhraseMatcher.matches("lui"))
        assertTrue(WakePhraseMatcher.matches("oi lui"))
        assertTrue(WakePhraseMatcher.matches("ei, luis!"))
        assertTrue(WakePhraseMatcher.matches("Oi Luiz"))
        assertTrue(WakePhraseMatcher.matches("ei robô"))
    }

    @Test fun rejectsCommonFalsePositives() {
        assertFalse(WakePhraseMatcher.matches(""))
        assertFalse(WakePhraseMatcher.matches("oi"))
        assertFalse(WakePhraseMatcher.matches("ei"))
        assertFalse(WakePhraseMatcher.matches("luiz"))
        assertFalse(WakePhraseMatcher.matches("robô"))
        assertFalse(WakePhraseMatcher.matches("oi tudo bem"))
    }

    @Test fun extractsInlineCommandsAfterTheWakePhrase() {
        assertEquals("que horas são?", WakePhraseMatcher.extractCommand("LOOI, que horas são?"))
        assertEquals("tudo bem?", WakePhraseMatcher.extractCommand("ei, luis! tudo bem?"))
        assertEquals("toque uma música", WakePhraseMatcher.extractCommand("oi luiz, toque uma música"))
        assertEquals("", WakePhraseMatcher.extractCommand("LOOI"))
        assertEquals("", WakePhraseMatcher.extractCommand("ei looi"))
        assertEquals("", WakePhraseMatcher.extractCommand("oi lui"))
        assertEquals("", WakePhraseMatcher.extractCommand("looi looi"))
        assertEquals("", WakePhraseMatcher.extractCommand("qualquer coisa"))
        assertEquals("", WakePhraseMatcher.extractCommand(""))
    }

    @Test fun grammarUsesOnlyWordsPresentInTheCompactVocabulary() {
        assertFalse(WakePhraseMatcher.WAKE_GRAMMAR.contains("looi"))
        assertFalse(WakePhraseMatcher.WAKE_GRAMMAR.contains("looy"))
        assertFalse(WakePhraseMatcher.WAKE_GRAMMAR.contains("luoi"))
        assertTrue(WakePhraseMatcher.WAKE_GRAMMAR.contains("\"lui\""))
        assertTrue(WakePhraseMatcher.WAKE_GRAMMAR.contains("\"luiz\""))
        assertTrue(WakePhraseMatcher.WAKE_GRAMMAR.contains("\"oi lui\""))
    }
}
