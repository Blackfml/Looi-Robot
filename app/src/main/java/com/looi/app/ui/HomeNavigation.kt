package com.looi.app.ui

import java.util.Locale
import kotlin.math.abs

enum class LooiSectionV3 {
    CONFIG,
    CAMERA,
    GAMES,
    CLOCK,
    BOX,
    PERSONALIZATION
}

val MENU_SECTIONS: List<LooiSectionV3> = listOf(
    LooiSectionV3.CONFIG,
    LooiSectionV3.CAMERA,
    LooiSectionV3.GAMES,
    LooiSectionV3.CLOCK,
    LooiSectionV3.BOX,
    LooiSectionV3.PERSONALIZATION
)

const val BOX_TAB_MEMORIES = 0
const val BOX_TAB_PEOPLE = 1
const val BOX_TAB_DIARY = 2
const val BOX_TAB_MUSIC = 3

const val CONFIG_TAB_SETTINGS = 0
const val CONFIG_TAB_PC = 1

data class SectionTarget(val section: LooiSectionV3, val tab: Int = 0)

fun resolveOpenTabSection(raw: String?): SectionTarget? = when (raw?.trim()?.uppercase(Locale.ROOT)) {
    "SETTINGS", "CONFIG", "CONFIGURACOES", "CONFIGURAÇÕES" -> SectionTarget(LooiSectionV3.CONFIG, CONFIG_TAB_SETTINGS)
    "PC" -> SectionTarget(LooiSectionV3.CONFIG, CONFIG_TAB_PC)
    "PEOPLE", "PESSOAS" -> SectionTarget(LooiSectionV3.BOX, BOX_TAB_PEOPLE)
    "MEMORIES", "MEMORIAS", "MEMÓRIAS" -> SectionTarget(LooiSectionV3.BOX, BOX_TAB_MEMORIES)
    "DIARY", "DIARIO", "DIÁRIO" -> SectionTarget(LooiSectionV3.BOX, BOX_TAB_DIARY)
    "MUSIC", "MUSICA", "MÚSICA" -> SectionTarget(LooiSectionV3.BOX, BOX_TAB_MUSIC)
    "AGENDA", "CLOCK", "RELOGIO", "RELÓGIO" -> SectionTarget(LooiSectionV3.CLOCK)
    "CAMERA", "CÂMERA" -> SectionTarget(LooiSectionV3.CAMERA)
    "GAMES", "JOGOS" -> SectionTarget(LooiSectionV3.GAMES)
    "BOX", "CAIXA" -> SectionTarget(LooiSectionV3.BOX, BOX_TAB_MEMORIES)
    "PERSONALIZATION", "PERSONALIZACAO", "PERSONALIZAÇÃO" -> SectionTarget(LooiSectionV3.PERSONALIZATION)
    else -> null
}

fun isUpwardSwipe(dx: Float, dy: Float, threshold: Float): Boolean =
    dy <= -threshold && abs(dx) <= abs(dy) * 0.6f

fun isDownwardSwipe(dx: Float, dy: Float, threshold: Float): Boolean =
    dy >= threshold && abs(dx) <= abs(dy) * 0.6f
