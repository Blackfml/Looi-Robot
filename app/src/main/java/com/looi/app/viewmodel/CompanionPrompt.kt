package com.looi.app.viewmodel

import com.looi.app.alarm.ReminderParser
import com.looi.app.engine.Brain
import com.looi.app.engine.EmotionState
import com.looi.app.engine.SeasonalEvents
import com.looi.app.model.AgendaItem
import com.looi.app.model.EconomyMode
import com.looi.app.model.FamilyNote
import com.looi.app.model.LooiMood
import com.looi.app.model.LooiSettings
import com.looi.app.model.MemoryFact
import com.looi.app.model.Reminder
import com.looi.app.model.SeasonalTheme
import java.util.Locale

internal object CompanionPrompt {
    fun build(
        settings: LooiSettings,
        mode: EconomyMode,
        facts: List<MemoryFact>,
        agenda: List<AgendaItem>,
        reminders: List<Reminder>,
        friendshipSummary: String,
        seasonal: SeasonalTheme,
        emotion: EmotionState,
        mood: LooiMood,
        familyNotes: List<FamilyNote>,
        remoteSkillsLoaded: Boolean
    ): String {
        val reminderLines = reminders
            .filter { !it.completed }
            .sortedBy { it.triggerAtMillis }
            .take(8)
            .map { r -> "${r.title} — ${ReminderParser.formatDate(r.triggerAtMillis)}${if (r.repeatDaily) " (todo dia)" else ""}" }
        var prompt = Brain.buildSystemPrompt(
            settings,
            facts,
            agenda,
            mode,
            reminderLines,
            friendshipSummary,
            SeasonalEvents.label(seasonal)
        )
        prompt += String.format(
            Locale.US,
            "\nEstado emocional interno: valência %.2f, energia %.2f, carinho %.2f, tédio %.2f. Humor atual: %s.",
            emotion.valence, emotion.energy, emotion.affection, emotion.boredom, mood.label
        )
        val unreadNotes = familyNotes.filter { !it.read }.take(3)
        if (unreadNotes.isNotEmpty()) {
            prompt += "\nRecados da família ainda não lidos: " +
                unreadNotes.joinToString("; ") { "${it.sender}: ${it.text.take(100)}" } + "."
        }
        if (settings.cameraEnabled) {
            prompt += "\nA câmera está disponível para você olhar, tirar fotos ou ler textos usando as ferramentas quando o usuário pedir."
        }
        if (settings.remoteSkillsEnabled && remoteSkillsLoaded) {
            prompt += "\nSkills remotas carregadas: use o humor delas quando combinar com a conversa."
        }
        return prompt
    }
}
