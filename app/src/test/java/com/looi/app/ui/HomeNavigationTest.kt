package com.looi.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeNavigationTest {
    @Test
    fun menuIsExactlyThreeRowsOfTwo() {
        val rows = MENU_SECTIONS.chunked(2)
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.size == 2 })
        assertEquals(
            listOf(
                LooiSectionV3.CONFIG,
                LooiSectionV3.CAMERA,
                LooiSectionV3.GAMES,
                LooiSectionV3.CLOCK,
                LooiSectionV3.BOX,
                LooiSectionV3.PERSONALIZATION
            ),
            MENU_SECTIONS
        )
    }

    @Test
    fun oldTabsMapToNewDestinations() {
        assertEquals(SectionTarget(LooiSectionV3.CLOCK), resolveOpenTabSection("AGENDA"))
        assertEquals(SectionTarget(LooiSectionV3.CONFIG, CONFIG_TAB_SETTINGS), resolveOpenTabSection("SETTINGS"))
        assertEquals(SectionTarget(LooiSectionV3.CONFIG, CONFIG_TAB_PC), resolveOpenTabSection("PC"))
        assertEquals(SectionTarget(LooiSectionV3.BOX, BOX_TAB_PEOPLE), resolveOpenTabSection("PEOPLE"))
        assertEquals(SectionTarget(LooiSectionV3.BOX, BOX_TAB_MEMORIES), resolveOpenTabSection("MEMORIES"))
        assertEquals(SectionTarget(LooiSectionV3.BOX, BOX_TAB_DIARY), resolveOpenTabSection("DIARY"))
    }

    @Test
    fun sectionNamesAreCaseInsensitiveAndAcceptAccents() {
        assertEquals(SectionTarget(LooiSectionV3.CLOCK), resolveOpenTabSection(" relógio "))
        assertEquals(SectionTarget(LooiSectionV3.BOX, BOX_TAB_MUSIC), resolveOpenTabSection("MÚSICA"))
        assertEquals(SectionTarget(LooiSectionV3.CONFIG, CONFIG_TAB_SETTINGS), resolveOpenTabSection("configurações"))
        assertEquals(SectionTarget(LooiSectionV3.PERSONALIZATION), resolveOpenTabSection("personalização"))
        assertEquals(SectionTarget(LooiSectionV3.CAMERA), resolveOpenTabSection("câmera"))
    }

    @Test
    fun robotAndUnknownNamesDoNotOpenOverlay() {
        assertNull(resolveOpenTabSection("ROBOT"))
        assertNull(resolveOpenTabSection("qualquer_coisa"))
        assertNull(resolveOpenTabSection(""))
        assertNull(resolveOpenTabSection(null))
    }

    @Test
    fun upwardSwipeRequiresClearVerticalGesture() {
        assertTrue(isUpwardSwipe(10f, -100f, 72f))
        assertTrue(isUpwardSwipe(-30f, -120f, 72f))
        assertFalse(isUpwardSwipe(100f, -100f, 72f))
        assertFalse(isUpwardSwipe(0f, -40f, 72f))
        assertFalse(isUpwardSwipe(0f, 100f, 72f))
    }

    @Test
    fun downwardSwipeClosesOnlyOnClearDownwardGesture() {
        assertTrue(isDownwardSwipe(-12f, 90f, 64f))
        assertFalse(isDownwardSwipe(80f, 90f, 64f))
        assertFalse(isDownwardSwipe(0f, 30f, 64f))
        assertFalse(isDownwardSwipe(0f, -90f, 64f))
    }
}
