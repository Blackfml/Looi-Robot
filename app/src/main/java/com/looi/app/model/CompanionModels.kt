package com.looi.app.model

data class Reminder(
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    val triggerAtMillis: Long,
    val repeatDaily: Boolean = false,
    val spoken: Boolean = false,
    val completed: Boolean = false,
    val category: String = "geral",
    val createdAt: Long = System.currentTimeMillis()
)

data class DreamNote(
    val id: Long = 0L,
    val text: String,
    val mood: String = "",
    val date: Long = System.currentTimeMillis()
)

data class PersonProfile(
    val id: Long = 0L,
    val name: String,
    val nickname: String = "",
    val relationship: String = "",
    val isPrimaryUser: Boolean = false,
    val embedding: List<Float> = emptyList(),
    val avatarPath: String = "",
    val lastSeenAt: Long = 0L,
    val note: String = ""
) {
    val displayName: String get() = nickname.ifBlank { name }
}

data class MoodLog(
    val id: Long = 0L,
    val mood: String,
    val note: String = "",
    val ts: Long = System.currentTimeMillis()
)

data class FamilyNote(
    val id: Long = 0L,
    val sender: String,
    val text: String,
    val read: Boolean = false,
    val ts: Long = System.currentTimeMillis()
)

data class PhotoRecord(
    val id: Long = 0L,
    val path: String,
    val filter: String = "NATURAL",
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class FriendshipProgress(
    val firstMetAt: Long = System.currentTimeMillis(),
    val daysTogether: Int = 1,
    val totalChats: Int = 0,
    val petsReceived: Int = 0,
    val eyeContactSeconds: Int = 0,
    val jokesShared: Int = 0,
    val affection: Int = 0,
    val level: String = "DESCONHECIDO",
    val traits: List<String> = emptyList(),
    val insideJokes: List<String> = emptyList(),
    val nickname: String = ""
) {
    val levelLabel: String get() = when (level) {
        "MELHOR_AMIGO" -> "Melhor Amigo"
        "PARCEIRO" -> "Parceiro"
        "AMIGO" -> "Amigo"
        "CONHECIDO" -> "Conhecido"
        else -> "Desconhecido"
    }

    fun summaryLine(): String = buildString {
        append("Nível ").append(levelLabel).append(", ").append(daysTogether).append(" dias juntos")
        if (traits.isNotEmpty()) append(", traços: ").append(traits.take(4).joinToString(", "))
        if (nickname.isNotBlank()) append(", apelido: ").append(nickname.take(24))
        if (insideJokes.isNotEmpty()) append(", piada interna: ").append(insideJokes.last().take(40))
    }.take(120)

    companion object {
        fun levelFor(chats: Int, pets: Int, days: Int): String = when {
            chats >= 150 && days >= 30 -> "MELHOR_AMIGO"
            chats >= 60 && days >= 10 -> "PARCEIRO"
            chats >= 15 && days >= 3 -> "AMIGO"
            chats >= 3 || pets >= 3 -> "CONHECIDO"
            else -> "DESCONHECIDO"
        }
    }
}

enum class BodyEvent { CliffDetected, ObstacleDetected }
enum class SeasonalTheme { NONE, NATAL, ANO_NOVO, CARNAVAL, PASCOA, DIA_MAES, DIA_PAIS, FESTA_JUNINA, ANIVERSARIO, FERIAS }

enum class PhotoFilter(val label: String) {
    NATURAL("Natural"), VIBRANTE("Vibrante"), RETRO("Retrô"), SEPIA("Sépia")
}

enum class LiveModel(val id: String, val label: String) {
    GEMINI_4_LIVE("gemini-4-live", "gemini-4-live (padrão)"),
    GEMINI_3_1_LIVE("gemini-3.1-flash-live-preview", "3.1 flash live (fallback)"),
    GEMINI_2_5_LIVE("gemini-2.5-flash-native-audio-preview-12-2025", "2.5 native audio (fallback)");

    companion object {
        fun fromId(id: String?): LiveModel = entries.firstOrNull { it.id == id } ?: GEMINI_4_LIVE
    }
}

data class PcPairing(
    val name: String,
    val host: String,
    val port: Int = 8765,
    val tls: Boolean = true,
    val fingerprint: String = "",
    val token: String = ""
) {
    fun qrJson(): String = org.json.JSONObject().apply {
        put("v", 1); put("name", name); put("host", host); put("port", port)
        put("tls", tls); put("fingerprint", fingerprint); put("token", token)
    }.toString()
}

data class PcWatchFrame(val jpeg: ByteArray, val width: Int, val height: Int, val at: Long)
data class PcMonitor(val id: Int, val w: Int, val h: Int, val primary: Boolean = false)
data class PcStatus(
    val app: String = "",
    val title: String = "",
    val idleSec: Int = 0,
    val blocked: Boolean = false,
    val paused: Boolean = false,
    val monitorId: Int = 1
)

enum class PcConnectionState(val label: String) {
    DISCONNECTED("Desconectado"), CONNECTING("Conectando..."), CONNECTED("Conectado"),
    PAUSED("Pausado"), BLOCKED("Privado"), ERROR("Erro")
}

sealed class ScreenResult {
    data class Frame(val jpeg: ByteArray, val width: Int, val height: Int, val changed: Boolean = true) : ScreenResult()
    data class Blocked(val reason: String) : ScreenResult()
    data class Error(val message: String) : ScreenResult()
}

enum class PcMode(val label: String) {
    ON_DEMAND("Sob Demanda"), WATCH("Acompanhamento"), CINEMA("Modo Cinema")
}

data class PcLocalFlags(
    val mediaControl: Boolean = false,
    val clipboard: Boolean = false,
    val openUrl: Boolean = false,
    val healthyPause: Boolean = true,
    val mode: PcMode = PcMode.ON_DEMAND,
    val watchIntervalSec: Int = 60
)
