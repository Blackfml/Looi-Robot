package com.looi.app.engine

import com.looi.app.model.LooiMood
import org.json.JSONObject

data class EmotionState(
    val valence: Float = 0.35f,
    val energy: Float = 0.6f,
    val affection: Float = 0.7f,
    val boredom: Float = 0.15f
) {
    fun clamped() = EmotionState(valence.coerceIn(-1f, 1f), energy.coerceIn(0f, 1f), affection.coerceIn(0f, 1f), boredom.coerceIn(0f, 1f))

    fun toJson(): String = JSONObject().apply {
        put("v", valence); put("e", energy); put("a", affection); put("b", boredom)
    }.toString()

    companion object {
        fun fromJson(raw: String?): EmotionState? = try {
            if (raw.isNullOrBlank()) null else {
                val o = JSONObject(raw)
                EmotionState(o.optDouble("v", 0.35).toFloat(), o.optDouble("e", 0.6).toFloat(), o.optDouble("a", 0.7).toFloat(), o.optDouble("b", 0.15).toFloat()).clamped()
            }
        } catch (_: Exception) { null }
    }
}

object EmotionEngine {
    fun onChat(state: EmotionState, sentiment: Float, energyDelta: Float = 0.03f): EmotionState {
        val s = sentiment.coerceIn(-1f, 1f)
        return state.copy(
            valence = state.valence + s * 0.12f,
            energy = state.energy + energyDelta,
            affection = state.affection + if (s > 0) 0.025f else 0.005f,
            boredom = (state.boredom - 0.18f).coerceAtLeast(0f)
        ).clamped()
    }

    fun onPet(state: EmotionState): EmotionState = state.copy(
        valence = state.valence + 0.12f, energy = state.energy + 0.06f,
        affection = state.affection + 0.07f, boredom = (state.boredom - 0.2f).coerceAtLeast(0f)
    ).clamped()

    fun onIgnore(state: EmotionState, minutes: Float): EmotionState = state.copy(
        valence = state.valence - 0.004f * minutes, energy = state.energy - 0.003f * minutes,
        boredom = state.boredom + 0.02f * minutes
    ).clamped()

    fun onRest(state: EmotionState, minutes: Float): EmotionState = state.copy(
        energy = state.energy + 0.012f * minutes, boredom = (state.boredom - 0.005f * minutes).coerceAtLeast(0f)
    ).clamped()

    fun onCharging(state: EmotionState): EmotionState = state.copy(valence = state.valence + 0.1f, energy = state.energy + 0.15f).clamped()

    fun suggestMood(state: EmotionState): LooiMood = when {
        state.energy < 0.18f -> LooiMood.SONOLENTO
        state.boredom > 0.72f && state.energy < 0.45f -> LooiMood.SOLITARIO
        state.valence > 0.72f && state.energy > 0.65f -> LooiMood.EMPOLGADO
        state.valence > 0.35f -> LooiMood.FELIZ
        state.valence < -0.45f -> LooiMood.TRISTE
        state.energy > 0.7f -> LooiMood.BRINCALHAO
        else -> LooiMood.CURIOSO
    }

    fun sentimentOf(text: String): Float {
        val t = text.lowercase()
        val positive = listOf("obrigad", "feliz", "amor", "gosto", "legal", "top", "boa", "bom dia", "grac", "te amo", "fofo", "querid", "sim", "haha", "rs")
        val negative = listOf("triste", "raiva", "odeio", "chato", "burro", "pare", "cala", "mal", "chorar", "cansad", "estress", "nao gosto")
        val p = positive.count { t.contains(it) }
        val n = negative.count { t.contains(it) }
        return ((p - n) * 0.35f).coerceIn(-1f, 1f)
    }
}
