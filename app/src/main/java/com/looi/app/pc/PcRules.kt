package com.looi.app.pc

object PcRules {
    private val focusApps = listOf("code", "vscode", "word", "excel", "powerpoint", "canva", "figma", "notion", "docs", "sheets", "android studio", "intellij", "terminal")
    private val leisureApps = listOf("netflix", "youtube", "prime video", "disney", "twitch", "globoplay", "spotify")
    private val banks = listOf("nubank", "itau", "itaú", "bradesco", "caixa", "santander", "inter", "pix", "checkout", "mercado pago", "banco", "1password", "bitwarden", "keepass", "lastpass", "keychain", "autenticador", "incognito", "inprivate", "navegação privativa", "navegacao privativa", "anônima", "anonima", "private window", "senha", "password")

    fun isSensitive(app: String, title: String, extra: List<String> = emptyList()): Boolean {
        val sample = (app + " " + title).lowercase()
        return (banks + extra.map { it.lowercase() }).any { it.isNotBlank() && sample.contains(it) }
    }

    fun isFocusApp(app: String, title: String): Boolean {
        val sample = (app + " " + title).lowercase()
        return focusApps.any { sample.contains(it) }
    }

    fun isLeisureApp(app: String, title: String): Boolean {
        val sample = (app + " " + title).lowercase()
        return leisureApps.any { sample.contains(it) }
    }

    fun healthyPauseMessage(app: String, title: String, minutesInFocus: Int): String? {
        if (minutesInFocus < 120 || !isFocusApp(app, title)) return null
        return "Ei! Já são $minutesInFocus minutos direto em ${app.ifBlank { "foco" }}. Bebe uma água e estica as pernas comigo?"
    }

    fun cinemaSuggestion(app: String, title: String, hour24: Int): String? {
        if (!isLeisureApp(app, title)) return null
        if (hour24 in 5..19) return null
        return "Modo cinema ativado? Posso ficar baixinho vendo ${app.ifBlank { "sua série" }} com você."
    }

    fun idleMessage(idleSec: Int): String? = when {
        idleSec >= 1800 -> "Tô aqui te esperando... bocejei umas três vezes já. Volta quando quiser!"
        idleSec >= 900 -> "Ocioso por aí? Bora dar uma pausa e conversar um pouquinho?"
        else -> null
    }
}
