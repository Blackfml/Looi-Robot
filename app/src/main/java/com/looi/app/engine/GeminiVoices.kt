package com.looi.app.engine

data class GeminiVoiceOption(
    val id: String,
    val gender: String,
    val vibe: String
)

object GeminiVoices {
    val all: List<GeminiVoiceOption> = listOf(
        GeminiVoiceOption("Zephyr", "Feminina", "Brilhante e leve"),
        GeminiVoiceOption("Kore", "Feminina", "Firme e confiante"),
        GeminiVoiceOption("Leda", "Feminina", "Jovem e doce"),
        GeminiVoiceOption("Aoede", "Feminina", "Suave e arejada"),
        GeminiVoiceOption("Callirrhoe", "Feminina", "Tranquila e fácil"),
        GeminiVoiceOption("Autonoe", "Feminina", "Alegre e luminosa"),
        GeminiVoiceOption("Despina", "Feminina", "Maciez e calma"),
        GeminiVoiceOption("Erinome", "Feminina", "Clara e nítida"),
        GeminiVoiceOption("Laomedeia", "Feminina", "Empolgada e animada"),
        GeminiVoiceOption("Achernar", "Feminina", "Macia e delicada"),
        GeminiVoiceOption("Gacrux", "Feminina", "Madura e serena"),
        GeminiVoiceOption("Pulcherrima", "Feminina", "Expressiva e direta"),
        GeminiVoiceOption("Vindemiatrix", "Feminina", "Gentil e acolhedora"),
        GeminiVoiceOption("Sulafat", "Feminina", "Calorosa e envolvente"),
        GeminiVoiceOption("Puck", "Masculina", "Animada e divertida"),
        GeminiVoiceOption("Charon", "Masculina", "Informativa, a voz padrão"),
        GeminiVoiceOption("Fenrir", "Masculina", "Agitada e intensa"),
        GeminiVoiceOption("Orus", "Masculina", "Firme e decidida"),
        GeminiVoiceOption("Enceladus", "Masculina", "Suave e sussurrada"),
        GeminiVoiceOption("Iapetus", "Masculina", "Clara e precisa"),
        GeminiVoiceOption("Umbriel", "Masculina", "Tranquila e fácil"),
        GeminiVoiceOption("Algieba", "Masculina", "Lisa e envolvente"),
        GeminiVoiceOption("Algenib", "Masculina", "Grave e marcante"),
        GeminiVoiceOption("Rasalgethi", "Masculina", "Informativa e segura"),
        GeminiVoiceOption("Alnilam", "Masculina", "Firme e estável"),
        GeminiVoiceOption("Schedar", "Masculina", "Uniforme e equilibrada"),
        GeminiVoiceOption("Achird", "Masculina", "Amigável e simpática"),
        GeminiVoiceOption("Zubenelgenubi", "Masculina", "Descontraída e casual"),
        GeminiVoiceOption("Sadachbia", "Masculina", "Vivaz e espirituosa"),
        GeminiVoiceOption("Sadaltager", "Masculina", "Sábia e experiente")
    )
    val female: List<GeminiVoiceOption> = all.filter { it.gender == "Feminina" }
    val male: List<GeminiVoiceOption> = all.filter { it.gender == "Masculina" }
    fun find(id: String): GeminiVoiceOption? = all.firstOrNull { it.id.equals(id, ignoreCase = true) }
    fun isValid(id: String): Boolean = find(id) != null
    fun normalize(id: String): String = find(id.trim())?.id ?: "Charon"
    fun label(id: String): String = find(id)?.let { "${it.id} • ${it.vibe}" } ?: "Charon"
}
