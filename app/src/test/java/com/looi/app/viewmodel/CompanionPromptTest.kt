package com.looi.app.viewmodel

import com.looi.app.engine.EmotionState
import com.looi.app.model.EconomyMode
import com.looi.app.model.FamilyNote
import com.looi.app.model.LooiMood
import com.looi.app.model.LooiSettings
import com.looi.app.model.Reminder
import com.looi.app.model.SeasonalTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionPromptTest {
    private fun prompt(
        settings: LooiSettings = LooiSettings(),
        notes: List<FamilyNote> = emptyList(),
        remoteSkillsLoaded: Boolean = false
    ) = CompanionPrompt.build(
        settings = settings,
        mode = EconomyMode.EQUILIBRADA,
        facts = emptyList(),
        agenda = emptyList(),
        reminders = listOf(
            Reminder(title = "Remédio", triggerAtMillis = 1_800_000_000_000L, completed = false),
            Reminder(title = "Feito", triggerAtMillis = 1_700_000_000_000L, completed = true)
        ),
        friendshipSummary = "",
        seasonal = SeasonalTheme.NONE,
        emotion = EmotionState(),
        mood = LooiMood.FELIZ,
        familyNotes = notes,
        remoteSkillsLoaded = remoteSkillsLoaded
    )

    @Test fun includesOnlyUnreadFamilyNotesAndActiveReminders() {
        val text = prompt(notes = listOf(
            FamilyNote(sender = "Mãe", text = "liga depois", read = false),
            FamilyNote(sender = "Pai", text = "ja li", read = true)
        ))
        assertTrue(text.contains("Mãe: liga depois"))
        assertFalse(text.contains("Pai: ja li"))
        assertTrue(text.contains("Remédio"))
        assertFalse(text.contains("Feito"))
        assertTrue(text.contains("Humor atual: ${LooiMood.FELIZ.label}"))
    }

    @Test fun cameraAndRemoteSkillsLinesRespectSettings() {
        val off = prompt(settings = LooiSettings(cameraEnabled = false, remoteSkillsEnabled = false))
        assertFalse(off.contains("A câmera está disponível"))
        assertFalse(off.contains("Skills remotas carregadas"))

        val onButNotLoaded = prompt(settings = LooiSettings(cameraEnabled = true, remoteSkillsEnabled = true), remoteSkillsLoaded = false)
        assertTrue(onButNotLoaded.contains("A câmera está disponível"))
        assertFalse(onButNotLoaded.contains("Skills remotas carregadas"))

        val loaded = prompt(settings = LooiSettings(remoteSkillsEnabled = true), remoteSkillsLoaded = true)
        assertTrue(loaded.contains("Skills remotas carregadas"))
    }
}
