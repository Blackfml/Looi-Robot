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

enum class EconomyMode(
    val label: String,
    val dailyCallLimit: Int,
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
        maxOutputTokens = 220,
        thoughtMaxTokens = 140,
        historyTurns = 4,
        factLimit = 26,
        factChars = 850,
        thoughtIntervalMs = 25 * 60_000L,
        thoughtDailyCap = 6,
        description = "80 chamadas/dia • respostas curtas • menos contexto no cérebro"
    ),
    EQUILIBRADA(
        label = "Equilibrada",
        dailyCallLimit = 160,
        maxOutputTokens = 320,
        thoughtMaxTokens = 190,
        historyTurns = 6,
        factLimit = 42,
        factChars = 1350,
        thoughtIntervalMs = 12 * 60_000L,
        thoughtDailyCap = 15,
        description = "160 chamadas/dia • equilíbrio entre qualidade e economia"
    ),
    TURBO(
        label = "Turbo",
        dailyCallLimit = 320,
        maxOutputTokens = 460,
        thoughtMaxTokens = 240,
        historyTurns = 10,
        factLimit = 65,
        factChars = 2100,
        thoughtIntervalMs = 6 * 60_000L,
        thoughtDailyCap = 30,
        description = "320 chamadas/dia • conversas mais ricas e mais iniciativa"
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
    val tokensOut: Int = 0
) {
    val tokensTotal: Int get() = tokensIn + tokensOut
}

data class LooiSettings(
    val apiKey: String = "",
    val userName: String = "",
    val charonVoice: Boolean = true,
    val aiEnabled: Boolean = true,
    val proactivity: Boolean = true,
    val economy: EconomyMode = EconomyMode.EQUILIBRADA
) {
    val hasKey: Boolean get() = apiKey.isNotBlank()
    val aiReady: Boolean get() = aiEnabled && hasKey
}
