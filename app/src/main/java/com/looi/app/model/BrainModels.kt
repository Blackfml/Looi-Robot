package com.looi.app.model

object FactCategory {
    const val GOSTO = "GOSTO"
    const val DESGOSTO = "DESGOSTO"
    const val MUSICA = "MUSICA"
    const val COMIDA = "COMIDA"
    const val PESSOA = "PESSOA"
    const val ROTINA = "ROTINA"
    const val TRABALHO = "TRABALHO"
    const val ANIVERSARIO = "ANIVERSARIO"
    const val OUTRO = "OUTRO"

    val all = listOf(GOSTO, DESGOSTO, MUSICA, COMIDA, PESSOA, ROTINA, TRABALHO, ANIVERSARIO, OUTRO)

    fun label(category: String): String = when (category) {
        GOSTO -> "Gosto"
        DESGOSTO -> "Não gosta"
        MUSICA -> "Música"
        COMIDA -> "Comida"
        PESSOA -> "Pessoa"
        ROTINA -> "Rotina"
        TRABALHO -> "Trabalho"
        ANIVERSARIO -> "Aniversário"
        else -> "Memória"
    }
}

data class MemoryFact(
    val id: Long,
    val text: String,
    val category: String,
    val createdAt: Long,
    val source: String
)

data class FactDraft(
    val text: String,
    val category: String,
    val source: String = "auto"
)

data class AgendaItem(
    val id: Long,
    val text: String
)

enum class EconomyMode(
    val label: String,
    val dailyCallLimit: Int,
    val ttsDailyLimit: Int,
    val maxOutputTokens: Int,
    val thoughtMaxTokens: Int,
    val historyTurns: Int,
    val factLimit: Int,
    val factChars: Int,
    val thoughtIntervalMs: Long,
    val thoughtDailyCap: Int,
    val description: String
) {
    ECONOMICA(
        label = "Econômica",
        dailyCallLimit = 80,
        ttsDailyLimit = 30,
        maxOutputTokens = 220,
        thoughtMaxTokens = 140,
        historyTurns = 4,
        factLimit = 26,
        factChars = 850,
        thoughtIntervalMs = 25 * 60_000L,
        thoughtDailyCap = 6,
        description = "Texto 80/dia • voz 30/dia • respostas curtas e menos contexto"
    ),
    EQUILIBRADA(
        label = "Equilibrada",
        dailyCallLimit = 160,
        ttsDailyLimit = 60,
        maxOutputTokens = 320,
        thoughtMaxTokens = 190,
        historyTurns = 6,
        factLimit = 42,
        factChars = 1350,
        thoughtIntervalMs = 12 * 60_000L,
        thoughtDailyCap = 15,
        description = "Texto 160/dia • voz 60/dia • equilíbrio entre qualidade e economia"
    ),
    TURBO(
        label = "Turbo",
        dailyCallLimit = 320,
        ttsDailyLimit = 100,
        maxOutputTokens = 460,
        thoughtMaxTokens = 240,
        historyTurns = 10,
        factLimit = 65,
        factChars = 2100,
        thoughtIntervalMs = 6 * 60_000L,
        thoughtDailyCap = 30,
        description = "Texto 320/dia • voz 100/dia • conversas mais ricas e iniciativa"
    );

    companion object {
        fun fromName(name: String?): EconomyMode =
            entries.firstOrNull { it.name == name } ?: EQUILIBRADA
    }
}

data class UsageInfo(
    val date: String = "",
    val calls: Int = 0,
    val tokensIn: Int = 0,
    val tokensOut: Int = 0,
    val ttsCalls: Int = 0,
    val ttsTokensIn: Int = 0,
    val ttsTokensOut: Int = 0,
    val visionCalls: Int = 0,
    val visionTokens: Int = 0,
    val liveCalls: Int = 0,
    val liveSeconds: Int = 0,
    val pcScreenCalls: Int = 0,
    val pcScreenTokens: Int = 0
) {
    val tokensTotal: Int get() = tokensIn + tokensOut + ttsTokensIn + ttsTokensOut + visionTokens + pcScreenTokens
}

data class LooiSettings(
    val apiKey: String = "",
    val userName: String = "",
    val charonVoice: Boolean = true,
    val voiceName: String = "Charon",
    val aiEnabled: Boolean = true,
    val proactivity: Boolean = true,
    val economy: EconomyMode = EconomyMode.EQUILIBRADA,
    val textModel: String = MODEL_FAST,
    val neverGoogleVoice: Boolean = true,
    val keepScreenOn: Boolean = true,
    val city: String = "",
    val backstory: String = "",
    val affection: Float = 0.7f,
    val sarcasm: Float = 0.3f,
    val talkativeness: Float = 0.6f,
    val energy: Float = 0.5f,
    val continuousConversation: Boolean = true,
    val bargeIn: Boolean = true,
    val nightMode: Boolean = false,
    val discreetMode: Boolean = false,
    val soundEffects: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val cameraEnabled: Boolean = true,
    val notificationAlerts: Boolean = false,
    val remoteSkillsEnabled: Boolean = false,
    val skillsUrl: String = "",
    val lightNews: Boolean = true,
    val briefingEnabled: Boolean = true,
    val briefingTime: String = "08:00",
    val bedtime: String = "22:30",
    val birthday: String = "",
    val onboardingDone: Boolean = false,
    val liveModel: String = MODEL_LIVE,
    val liveVideo: Boolean = false,
    val fullscreen: Boolean = true,
    val wellnessReminders: Boolean = true,
    val floatingButton: Boolean = false,
    val looiName: String = "LOOI"
) {
    val hasKey: Boolean get() = apiKey.isNotBlank()
    val aiReady: Boolean get() = aiEnabled && hasKey
    val deepModel: Boolean get() = textModel == MODEL_DEEP

    companion object {
        const val MODEL_FAST = "gemini-3.5-flash-lite"
        const val MODEL_DEEP = "gemini-3.8-flash"
        const val MODEL_LIVE = "gemini-4-live"
    }
}
