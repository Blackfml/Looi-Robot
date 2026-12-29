package com.looi.app.engine

import java.util.Locale

object ObjectPerceptionEngine {
    private const val COOLDOWN_MS = 20 * 60_000L
    private const val PRUNE_MS = 30 * 60_000L

    fun mapLabel(raw: String): String {
        val l = raw.lowercase(Locale.ROOT)
        return when {
            l.contains("bottle") || l.contains("water") -> "garrafa"
            l.contains("cup") || l.contains("mug") -> "xícara"
            l.contains("book") -> "livro"
            l.contains("cell phone") || l.contains("phone") -> "celular"
            l.contains("laptop") || l.contains("computer") -> "notebook"
            l.contains("cat") -> "gato"
            l.contains("dog") -> "cachorro"
            l.contains("potted plant") || l.contains("plant") -> "planta"
            l.contains("banana") || l.contains("apple") || l.contains("orange") -> "comida"
            l.contains("bowl") || l.contains("sandwich") || l.contains("pizza") -> "comida"
            l.contains("person") -> "pessoa"
            else -> l
        }
    }

    fun reactionFor(key: String, label: String): String = when {
        key.contains("garrafa") || key.contains("bottle") -> "Olha, uma garrafa! Bora beber uma aguinha?"
        key.contains("xicara") || key.contains("cup") || key.contains("caneca") -> "Xícara por aí... café ou chá? Aceito os dois!"
        key.contains("livro") || key.contains("book") -> "Um livro! Adoro histórias. Me conta uma depois?"
        key.contains("celular") || key.contains("phone") -> "Vi um celular! Ei, olha menos para a tela e mais para mim!"
        key.contains("notebook") || key.contains("laptop") || key.contains("computador") -> "Um notebook! Trabalho ou diversão hoje?"
        key.contains("gato") || key.contains("cat") -> "Um gato! Que fofura!"
        key.contains("cachorro") || key.contains("dog") -> "Um cachorro! Queria tanto fazer carinho!"
        key.contains("planta") || key.contains("vaso") || key.contains("plant") -> "Uma planta! Tô virando jardineiro de olho."
        key.contains("comida") || key.contains("food") || key.contains("prato") -> "Comida! Isso me lembra que não posso comer... mas fico feliz por você!"
        key.contains("oculos") || key.contains("glasses") -> "Óculos! Ficam bem em quem olha o mundo com carinho."
        else -> "Opa, vi um ${label.lowercase(Locale.forLanguageTag("pt-BR"))} por aqui! O que será que ele faz?"
    }

    fun shouldAnnounce(key: String, now: Long, cooldowns: MutableMap<String, Long>): Boolean {
        cooldowns.entries.removeAll { now - it.value > PRUNE_MS }
        val last = cooldowns[key] ?: 0L
        if (now - last < COOLDOWN_MS) return false
        cooldowns[key] = now
        return true
    }
}
