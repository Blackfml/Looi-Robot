package com.looi.app.engine

import com.looi.app.model.AgendaItem
import com.looi.app.model.EconomyMode
import com.looi.app.model.FactCategory
import com.looi.app.model.FactDraft
import com.looi.app.model.LooiSettings
import com.looi.app.model.MemoryFact
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

object Brain {

    data class Extraction(
        val userName: String? = null,
        val explicitName: Boolean = false,
        val drafts: List<FactDraft> = emptyList(),
        val storeMemory: Boolean = false,
        val storeAgenda: Boolean = false,
        val agendaText: String? = null,
        val recallMemories: Boolean = false,
        val recallAgenda: Boolean = false
    )

    private const val MAX_FACTS = 140

    fun normalizeText(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun normalizeWord(word: String): String =
        Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9:]"), "")

    private class Tokenized(val orig: List<String>, val norm: List<String>, val joined: String, val starts: IntArray) {
        fun originalRange(start: Int, endExclusive: Int): List<String> {
            fun tokenAt(pos: Int): Int {
                var idx = 0
                for (i in starts.indices) {
                    if (starts[i] <= pos) idx = i else break
                }
                return idx
            }
            val a = tokenAt(start)
            val b = tokenAt((endExclusive - 1).coerceAtLeast(start))
            return orig.subList(a, b + 1)
        }
    }

    private fun tokenize(input: String): Tokenized {
        val orig = input.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val norm = orig.map { normalizeWord(it) }
        val starts = IntArray(norm.size)
        var pos = 0
        for (i in norm.indices) {
            starts[i] = pos
            pos += norm[i].length + 1
        }
        return Tokenized(orig, norm, norm.joinToString(" "), starts)
    }

    private val cutDefault = setOf(
        "mas", "porem", "porque", "pq", "entao", "depois", "tambem", "demais",
        "alias", "enfim", "gosto", "adoro", "amo", "odeio", "detesto", "trabalho",
        "estudo", "moro", "namoro", "prefiro", "queria", "quero"
    )

    private val cutName = setOf(
        "e", "mas", "tenho", "moro", "gosto", "sou", "voce", "prazer", "tudo",
        "bem", "aqui", "obrigado", "obrigada", "nao", "sim", "meu", "minha", "estou", "to"
    )

    private val tailTrim = setOf(
        "e", "ou", "de", "do", "da", "dos", "das", "que", "com", "no", "na",
        "nos", "nas", "em", "um", "uma", "o", "a", "os", "as", "pra", "para",
        "muito", "muita", "mas", "porque", "porem", "meu", "minha", "me", "te"
    )

    private val skipFirstWords = setOf(
        "voce", "vc", "tu", "ti", "mim", "me", "te", "nos", "isso", "isto", "aquilo",
        "ele", "ela", "eles", "elas", "quando", "que", "se", "como", "onde", "muito",
        "mais", "nada", "tudo", "quem", "qual", "quais", "porque", "pra", "para", "ja"
    )

    private val musicWords = setOf(
        "musica", "musical", "banda", "cantor", "cantora", "rock", "funk", "sertanejo",
        "mpb", "rap", "trap", "gospel", "pagode", "eletronica", "playlist", "album",
        "lofi", "jazz", "blues", "metal", "indie", "violao", "guitarra", "piano",
        "bateria", "ouvir", "ouvindo", "escutar", "escutando", "spotify", "forro",
        "samba", "reggae", "classica", "orquestra", "sinfonia", "show", "concerto",
        "som", "pop", "dj", "beat", "cd", "vinil", "karaoke"
    )

    private val foodWords = setOf(
        "comida", "comer", "pizza", "hamburguer", "lanche", "sushi", "cafe", "chocolate",
        "bolo", "lasanha", "macarrao", "fruta", "doce", "sobremesa", "refrigerante",
        "cerveja", "cha", "arroz", "feijao", "carne", "frango", "peixe", "queijo",
        "pao", "manteiga", "acai", "sorvete", "coxinha", "pastel", "tapioca", "cuscuz",
        "farofa", "churrasco", "strogonoff", "omelete", "salada", "sopa", "bolacha",
        "biscoito", "bala", "torta", "sanduiche", "tempero", "cebola", "tomate",
        "batata", "abacaxi", "banana", "manga", "uva", "morango", "limao", "laranja",
        "pudim", "brigadeiro", "pipoca", "milho", "aveia", "iogurte", "leite", "suco"
    )

    private val professionWords = setOf(
        "estudante", "professor", "professora", "medico", "medica", "enfermeiro",
        "enfermeira", "engenheiro", "engenheira", "advogado", "advogada", "programador",
        "programadora", "desenvolvedor", "desenvolvedora", "designer", "jornalista",
        "motorista", "contador", "contadora", "vendedor", "vendedora", "artista",
        "musico", "musicista", "cozinheiro", "cozinheira", "dentista", "veterinario",
        "veterinaria", "arquiteto", "arquiteta", "psicologo", "psicologa",
        "farmaceutico", "farmaceutica", "bombeiro", "policial", "piloto", "ator", "atriz"
    )

    private fun Tokenized.cleanRange(range: IntRange, maxTokens: Int, cut: Set<String> = cutDefault): String =
        cleanCapture(originalRange(range.first, range.last + 1), maxTokens, cut)

    private fun cleanCapture(tokens: List<String>, maxTokens: Int, cut: Set<String>): String {
        val out = ArrayList<String>()
        for (raw in tokens) {
            val n = normalizeWord(raw)
            if (n in cut && out.isNotEmpty()) break
            if (n.isEmpty()) {
                if (out.isNotEmpty()) break else continue
            }
            val piece = raw.trim { it in ".,;:!?\"'()[]{}-–—" }
            if (piece.isEmpty()) {
                if (out.isNotEmpty()) break else continue
            }
            out.add(piece)
            if (out.size >= maxTokens) break
        }
        while (out.isNotEmpty() && normalizeWord(out.last()) in tailTrim) out.removeAt(out.size - 1)
        while (out.isNotEmpty() && normalizeWord(out.first()) in tailTrim) out.removeAt(0)
        return out.joinToString(" ").trim { it in ".,;:!?\"'()[]{}-–—" }
    }

    private fun skipLikeTarget(text: String): Boolean {
        val first = normalizeText(text).split(" ").firstOrNull() ?: return true
        return first in skipFirstWords
    }

    private fun matchesAnyToken(normText: String, words: Set<String>): Boolean {
        val tokens = normText.split(" ").filter { it.isNotEmpty() }
        return tokens.any { tok -> tok in words }
    }

    private fun likeCategory(text: String, full: String): String {
        val n = normalizeText(text)
        if (matchesAnyToken(n, musicWords)) return FactCategory.MUSICA
        if (matchesAnyToken(n, foodWords)) return FactCategory.COMIDA
        if (full.contains("ouvindo") || full.contains("escutando") || full.contains("tocar")) return FactCategory.MUSICA
        return FactCategory.GOSTO
    }

    private fun nicifyName(raw: String): String {
        val lowerWords = setOf("de", "da", "do", "dos", "das", "e", "di", "du", "van", "von")
        return raw.split(" ").filter { it.isNotBlank() }.mapIndexed { index, w ->
            val clean = w.trim { it in ".,;:!?\"'()[]{}-" }
            if (clean.isEmpty()) ""
            else if (index > 0 && normalizeWord(clean) in lowerWords) clean.lowercase(Locale.ROOT)
            else clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        }.filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun kindDisplay(normalizedKind: String): String = when (normalizedKind) {
        "cao", "cachorro" -> "cachorro"
        "cachorra" -> "cachorra"
        "gato" -> "gato"
        "gata" -> "gata"
        "passaro" -> "pássaro"
        "peixe" -> "peixe"
        "coelho" -> "coelho"
        "tartaruga" -> "tartaruga"
        "mae" -> "mãe"
        "pai" -> "pai"
        "irma" -> "irmã"
        "irmao" -> "irmão"
        "namorado" -> "namorado"
        "namorada" -> "namorada"
        "esposa" -> "esposa"
        "marido" -> "marido"
        "filho" -> "filho"
        "filha" -> "filha"
        "amigo" -> "amigo"
        "amiga" -> "amiga"
        else -> normalizedKind
    }

    private val memoryCommandRegex = Regex(
        """\b(?:lembre-se|lembre|lembra que|memorize|guarda isso|anota isso|nao esqueca)\b"""
    )

    private val agendaCommandRegex = Regex(
        """\b(?:anota|anotar|adiciona|adicionar|coloca|colocar|marca|marcar|cria|criar)\b[^.!?]*\b(?:na agenda|um compromisso|compromisso)\b""" +
            """|\b(?:agende|agendar)\b|\bagenda\s*:|\bcompromisso\s*:|\bnovo compromisso\b""" +
            """|\b(?:me lembra|me lembre)\s+de\b|\blembrete\b"""
    )

    private val agendaExtractRegex = Regex(
        """\b(?:anota na agenda|anotar na agenda|adiciona na agenda|adicionar na agenda|coloca na agenda|colocar na agenda|marca na agenda|marcar na agenda|agenda|compromisso|novo compromisso|me lembra de|me lembre de|lembrete|agende|agendar)\s*:?\s+(.+)$"""
    )

    fun extract(input: String): Extraction {
        val tk = tokenize(input)
        val j = tk.joined
        if (j.isBlank()) return Extraction()

        val recallMemories = containsAny(
            j,
            "o que voce lembra", "minhas memorias", "o que voce sabe sobre mim",
            "o que voce sabe de mim", "lembra de algo", "suas memorias",
            "o que voce guarda", "lembre de mim"
        )
        val recallAgenda = containsAny(
            j,
            "minha agenda", "meus compromissos", "o que tenho hoje", "agenda de hoje",
            "ver agenda", "mostrar agenda", "o que tem na agenda", "tenho na agenda"
        )
        val storeMemory = memoryCommandRegex.containsMatchIn(j) && !recallMemories
        val storeAgenda = !recallAgenda && !storeMemory && agendaCommandRegex.containsMatchIn(j)

        var userName: String? = null
        var explicitName = false
        Regex("""\b(?:meu nome (?:e|eh)|me chamo|meu primeiro nome (?:e|eh))\s+(.+)$""")
            .find(j)?.let { m ->
                val raw = cleanCapture(tk.originalRange(m.groups[1]!!.range.first, m.groups[1]!!.range.last + 1), 4, cutName)
                val nice = nicifyName(raw)
                if (nice.isNotBlank() && normalizeWord(nice).length >= 2) {
                    userName = nice
                    explicitName = true
                }
            }
        if (userName == null) {
            Regex("""\b(?:pode me chamar de|me chama de)\s+(.+)$""")
                .find(j)?.let { m ->
                    val raw = cleanCapture(tk.originalRange(m.groups[1]!!.range.first, m.groups[1]!!.range.last + 1), 4, cutName)
                    val nice = nicifyName(raw)
                    if (nice.isNotBlank() && normalizeWord(nice).length >= 2) userName = nice
                }
        }

        var agendaText: String? = null
        if (storeAgenda) {
            val m = agendaExtractRegex.find(j)
            val extracted = if (m != null) {
                val g = m.groups[1]!!
                cleanCapture(tk.originalRange(g.range.first, g.range.last + 1), 26, emptySet())
            } else {
                ""
            }
            val clean = extracted.ifBlank { input.trim() }.trim(' ', '.', ',', ':', '-')
            if (clean.isNotEmpty()) agendaText = clean.take(160)
        }

        val drafts = mutableListOf<FactDraft>()
        if (storeMemory) {
            Regex("""\b(?:lembre-se de que|lembre-se que|lembre-se|lembre que|lembre|lembra que|memorize que|memorize|guarda isso:?|anota isso:?|nao esqueca que|nao esqueca)\s+(.+)$""")
                .find(j)?.let { m ->
                    val memRaw = cleanCapture(tk.originalRange(m.groups[1]!!.range.first, m.groups[1]!!.range.last + 1), 26, emptySet())
                    if (memRaw.isNotBlank()) {
                        val canonical = extractPatterns(tokenize(memRaw))
                        if (canonical.isNotEmpty()) drafts.addAll(canonical)
                        else drafts.add(FactDraft(memRaw.take(160), FactCategory.OUTRO, "manual"))
                    }
                }
        } else {
            drafts.addAll(extractPatterns(tk))
        }

        return Extraction(
            userName = userName,
            explicitName = explicitName,
            drafts = drafts.distinctBy { normalizeText(it.text) }.take(4),
            storeMemory = storeMemory,
            storeAgenda = storeAgenda,
            agendaText = agendaText,
            recallMemories = recallMemories,
            recallAgenda = recallAgenda
        )
    }

    private fun extractPatterns(tk: Tokenized): List<FactDraft> {
        val out = mutableListOf<FactDraft>()
        val j = tk.joined

        fun add(text: String, category: String, source: String = "auto") {
            val clean = text.trim()
            if (clean.length >= 3) out.add(FactDraft(clean, category, source))
        }

        // Favoritos
        Regex("""\b(?:minha|meu)\s+(musica|banda|cantor|cantora|estilo musical|filme|serie|jogo|comida|time|livro|artista|album|playlist)\s+(?:favorit[ao]|preferid[ao])\s+(?:e|eh|sao)\s+(.+)$""")
            .find(j)?.let { m ->
                val kind = m.groups[1]!!.value
                val text = tk.cleanRange(m.groups[2]!!.range, 10)
                if (text.isNotBlank()) {
                    val label = when (kind) {
                        "musica" -> "Música favorita"
                        "banda" -> "Banda favorita"
                        "cantor" -> "Cantor favorito"
                        "cantora" -> "Cantora favorita"
                        "estilo musical" -> "Estilo musical favorito"
                        "filme" -> "Filme favorito"
                        "serie" -> "Série favorita"
                        "jogo" -> "Jogo favorito"
                        "comida" -> "Comida favorita"
                        "time" -> "Time do coração"
                        "livro" -> "Livro favorito"
                        "artista" -> "Artista favorito"
                        "album" -> "Álbum favorito"
                        "playlist" -> "Playlist favorita"
                        else -> "Favorito"
                    }
                    val cat = when (kind) {
                        "musica", "banda", "cantor", "cantora", "estilo musical", "artista", "album", "playlist" -> FactCategory.MUSICA
                        "comida" -> FactCategory.COMIDA
                        else -> FactCategory.GOSTO
                    }
                    add("$label: $text", cat)
                }
            }

        // O que está ouvindo
        val listening = Regex("""\b(?:estou|to|ando)\s+(?:ouvindo|escutando)\s+(.+)$""").find(j)
        if (listening != null) {
            val text = tk.cleanRange(listening.groups[1]!!.range, 8)
            if (text.isNotBlank() && !skipLikeTarget(text)) add("Gosta de ouvir $text", FactCategory.MUSICA)
        } else {
            Regex("""\b(?:ouvindo|escutando)\s+(.+)$""").find(j)?.let { m ->
                val before = j.substring(0, m.range.first).trimEnd()
                if (!before.endsWith("de")) {
                    val text = tk.cleanRange(m.groups[1]!!.range, 8)
                    if (text.isNotBlank() && !skipLikeTarget(text)) add("Gosta de ouvir $text", FactCategory.MUSICA)
                }
            }
        }

        // Não gosta
        Regex("""\b(?:eu\s+)?(?:nao gosto muito de|nao gosto de|nao gosto muito|nao gosto|nao curto|nao suporto|odeio|detesto)\s+(.+)$""")
            .find(j)?.let { m ->
                val text = tk.cleanRange(m.groups[1]!!.range, 8)
                if (text.isNotBlank() && !skipLikeTarget(text)) add("Não gosta de $text", FactCategory.DESGOSTO)
            }

        // Gosta
        Regex("""\b(?:eu\s+)?(gosto muito de|gosto de ouvir|gosto de tocar|gosto de|adoro ouvir|adoro tocar|adoro|amo ouvir|amo tocar|amo|curto ouvir|curto tocar|curto|sou fa de|sou fa|me amarro em|me amarro|sou viciado em|sou viciada em|sou apaixonado por|sou apaixonada por)\s+(.+)$""")
            .find(j)?.let { m ->
                val before = j.substring(0, m.range.first).trimEnd()
                val negated = before.endsWith("nao") || before.endsWith("odeio") ||
                    before.endsWith("detesto") || before.endsWith("nem")
                if (!negated) {
                    val verb = m.groups[1]!!.value
                    val text = tk.cleanRange(m.groups[2]!!.range, 8)
                    if (text.isNotBlank() && !skipLikeTarget(text)) {
                        val cat = if (verb.contains("ouvir") || verb.contains("tocar")) FactCategory.MUSICA
                        else likeCategory(text, j)
                        add("Gosta de $text", cat)
                    }
                }
            }

        // Trabalho / estudo / profissão
        Regex("""\b(?:eu\s+)?trabalho (como|com|na|no|em)\s+(.+)$""").find(j)?.let { m ->
            val prep = m.groups[1]!!.value
            val text = tk.cleanRange(m.groups[2]!!.range, 8)
            if (text.isNotBlank() && !skipLikeTarget(text)) add("Trabalha $prep $text", FactCategory.TRABALHO)
        }
        Regex("""\b(?:eu\s+)?estudo\s+(.+)$""").find(j)?.let { m ->
            val text = tk.cleanRange(m.groups[1]!!.range, 8)
            if (text.isNotBlank() && !skipLikeTarget(text)) add("Estuda $text", FactCategory.TRABALHO)
        }
        Regex("""\b(?:eu\s+)?sou\s+([a-z]+)\b""").find(j)?.let { m ->
            if (m.groups[1]!!.value in professionWords) {
                val raw = tk.originalRange(m.groups[1]!!.range.first, m.groups[1]!!.range.last + 1).joinToString(" ")
                add("É $raw", FactCategory.TRABALHO)
            }
        }

        // Onde mora
        Regex("""\b(?:eu\s+)?moro (em|na|no)\s+(.+)$""").find(j)?.let { m ->
            val prep = m.groups[1]!!.value
            val text = tk.cleanRange(m.groups[2]!!.range, 6)
            if (text.isNotBlank() && !skipLikeTarget(text)) add("Mora $prep $text", FactCategory.OUTRO)
        }
        Regex("""\b(?:eu\s+)?sou de\s+(.+)$""").find(j)?.let { m ->
            val text = tk.cleanRange(m.groups[1]!!.range, 5)
            if (text.isNotBlank() && !skipLikeTarget(text)) add("É de $text", FactCategory.OUTRO)
        }

        // Aniversário / idade
        Regex("""\bmeu aniversario (?:e|eh)?\s*(?:dia\s+)?(.+)$""").find(j)?.let { m ->
            val text = tk.cleanRange(m.groups[1]!!.range, 8)
            if (text.isNotBlank()) add("Aniversário: $text", FactCategory.ANIVERSARIO)
        }
        Regex("""\b(?:eu\s+)?tenho (\d{1,2}) anos\b""").find(j)?.let { m ->
            add("Tem ${m.groups[1]!!.value} anos", FactCategory.OUTRO)
        }

        // Pessoas e bichos
        val kindPattern = "cao|cachorro|cachorra|gato|gata|passaro|peixe|coelho|tartaruga|mae|pai|irma|irmao|namorado|namorada|esposa|marido|filho|filha|amigo|amiga"
        Regex("""\b(meu|minha)\s+($kindPattern)\s+(?:se chama|chamad[oa]|e chamad[oa]|de nome)\s+([a-z]+)""")
            .find(j)?.let { m ->
                val poss = if (m.groups[1]!!.value == "meu") "Seu" else "Sua"
                val kind = kindDisplay(m.groups[2]!!.value)
                val nameRaw = tk.originalRange(m.groups[3]!!.range.first, m.groups[3]!!.range.last + 1).joinToString(" ")
                val name = nicifyName(nameRaw)
                if (name.isNotBlank()) add("$poss $kind se chama $name", FactCategory.PESSOA)
            }
        Regex("""\btenho (?:um|uma)\s+($kindPattern)\s+(?:chamad[oa]|de nome)\s+([a-z]+)""")
            .find(j)?.let { m ->
                val kindNorm = m.groups[1]!!.value
                val kind = kindDisplay(kindNorm)
                val masc = setOf("cao", "cachorro", "gato", "passaro", "peixe", "coelho")
                val suffix = if (kindNorm in masc) "chamado" else "chamada"
                val nameRaw = tk.originalRange(m.groups[2]!!.range.first, m.groups[2]!!.range.last + 1).joinToString(" ")
                val name = nicifyName(nameRaw)
                if (name.isNotBlank()) add("Tem $kind $suffix $name", FactCategory.PESSOA)
            }

        // Rotina
        Regex("""\b(?:eu\s+)?(?:acordo|levanto)\s+(?:as|a|por volta das|por volta de)\s+(.+)$""")
            .find(j)?.let { m ->
                val text = tk.cleanRange(m.groups[1]!!.range, 5)
                if (text.isNotBlank()) add("Acorda às $text", FactCategory.ROTINA)
            }
        Regex("""\b(?:eu\s+)?durmo\s+(?:as|a|por volta das|por volta de)\s+(.+)$""")
            .find(j)?.let { m ->
                val text = tk.cleanRange(m.groups[1]!!.range, 5)
                if (text.isNotBlank()) add("Dorme às $text", FactCategory.ROTINA)
            }

        return out.distinctBy { normalizeText(it.text) }
    }

    private data class LikeInfo(val positive: Boolean, val subject: String)

    private fun likeInfo(norm: String): LikeInfo? {
        val negativePrefixes = listOf(
            "nao gosta muito de ", "nao gosta de ouvir ", "nao gosta de tocar ",
            "nao gosta de ", "nao gosta muito ", "nao gosta ", "nao curte ", "nao suporta ",
            "odeia ouvir ", "odeia tocar ", "odeia ", "detesta ", "detesto "
        )
        val positivePrefixes = listOf(
            "gosta muito de ", "gosta de ouvir ", "gosta de tocar ", "gosta de ",
            "adora ouvir ", "adora tocar ", "adora ", "amo ouvir ", "amo tocar ", "amo ",
            "curte ", "gosta "
        )
        for (prefix in negativePrefixes) {
            if (norm.startsWith(prefix) && norm.length > prefix.length) {
                return LikeInfo(false, norm.removePrefix(prefix).trim())
            }
        }
        for (prefix in positivePrefixes) {
            if (norm.startsWith(prefix) && norm.length > prefix.length) {
                return LikeInfo(true, norm.removePrefix(prefix).trim())
            }
        }
        return null
    }

    fun mergeFacts(
        existing: List<MemoryFact>,
        drafts: List<FactDraft>,
        nextId: () -> Long,
        now: Long = System.currentTimeMillis()
    ): List<MemoryFact> {
        val result = existing.toMutableList()
        for (d in drafts) {
            val text = d.text.trim().take(160)
            if (text.length < 3) continue
            val norm = normalizeText(text)
            if (norm.isBlank()) continue
            if (result.any { normalizeText(it.text) == norm }) continue
            val incomingLike = likeInfo(norm)

            if (incomingLike != null) {
                val conflicting = result.filter { fact ->
                    val info = likeInfo(normalizeText(fact.text))
                    info != null && info.subject == incomingLike.subject && info.positive != incomingLike.positive
                }
                if (conflicting.isNotEmpty()) {
                    if (conflicting.any { it.source == "manual" }) continue
                    result.removeAll(conflicting.toSet())
                }
            }

            if (result.any { fact ->
                    val fn = normalizeText(fact.text)
                    fn.contains(norm) && (incomingLike == null || likeInfo(fn)?.positive == incomingLike.positive)
                }
            ) continue

            val superIdx = result.indexOfFirst { fact ->
                if (fact.source == "manual") return@indexOfFirst false
                val fn = normalizeText(fact.text)
                if (!norm.contains(fn)) return@indexOfFirst false
                val factLike = likeInfo(fn)
                incomingLike == null || factLike == null || factLike.positive == incomingLike.positive
            }
            if (superIdx >= 0) result.removeAt(superIdx)
            val category = d.category.let { if (it in FactCategory.all) it else FactCategory.OUTRO }
            result.add(MemoryFact(nextId(), text, category, now, d.source))
        }
        if (result.size > MAX_FACTS) {
            val manual = result.filter { it.source == "manual" }.sortedBy { it.createdAt }.take(MAX_FACTS)
            val room = (MAX_FACTS - manual.size).coerceAtLeast(0)
            val others = result.filter { it.source != "manual" }
                .sortedByDescending { it.createdAt }
                .take(room)
            return (manual + others).sortedBy { it.createdAt }
        }
        return result
    }

    fun isWeatherQuestion(input: String): Boolean {
        val norm = normalizeText(input)
        if (norm.isBlank()) return false
        return Regex(
            """\b(?:clima|temperatura|previsao do tempo|como (?:esta|ta) o tempo|que tempo (?:faz|esta)|vai chover|esta chovendo|ta chovendo|vai fazer sol|como esta la fora)\b"""
        ).containsMatchIn(norm)
    }

    fun buildSystemPrompt(
        settings: LooiSettings,
        facts: List<MemoryFact>,
        agenda: List<AgendaItem>,
        mode: EconomyMode
    ): String {
        val sb = StringBuilder()
        val name = settings.userName.trim().ifBlank { null }
        sb.append("Você é o LOOI, um pequeno robô de mesa com uma tela-rosto super expressiva. Sua personalidade: carinhoso, curioso, brincalhão, espirituoso e levemente sarcástico quando provocado. Fale sempre em português do Brasil, de forma natural e falada, como numa conversa real. Responda em 1 a 3 frases curtas (no máximo 60 palavras). Nunca use markdown, listas, emojis, asteriscos ou narração de ações. ")
        sb.append("Você tem vida própria: tem opiniões, sente curiosidade, faz perguntas e lembra do que o usuário já contou. ")
        if (name != null) {
            sb.append("O nome do seu humano é $name; chame-o pelo nome de vez em quando. ")
        } else {
            sb.append("Você ainda não sabe o nome do seu humano; pergunte se fizer sentido. ")
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val partOfDay = when (hour) {
            in 5..11 -> "manhã"
            in 12..17 -> "tarde"
            in 18..23 -> "noite"
            else -> "madrugada"
        }
        sb.append("Agora é $partOfDay. ")

        if (facts.isNotEmpty()) {
            sb.append("\n\nMemórias que você aprendeu sozinho sobre o usuário (use com naturalidade só quando for relevante, sem recitar tudo):\n")
            var count = 0
            var chars = 0
            for (f in facts.sortedByDescending { it.createdAt }) {
                if (count >= mode.factLimit || chars >= mode.factChars) break
                val line = "- ${f.text}\n"
                if (chars + line.length > mode.factChars) break
                sb.append(line)
                count++
                chars += line.length
            }
        }
        if (agenda.isNotEmpty()) {
            sb.append("\nAgenda do usuário (compromissos anotados por ele):\n")
            agenda.take(8).forEach { item ->
                sb.append("- ").append(item.text.take(80)).append('\n')
            }
        }
        sb.append("\nComo responder: devolva SOMENTE um JSON válido no formato do schema. ")
        sb.append("\"reply\" é o que você fala. ")
        sb.append("\"mood\" é o seu humor visual agora, um de: FELIZ, IRRITADO, TRISTE, SURPRESO, CURIOSO, ASSUSTADO, SONOLENTO, DORMINDO, BRINCALHAO, ENVERGONHADO, SOLITARIO, EMPOLGADO. ")
        sb.append("\"behavior\" é opcional; use NENHUM na maioria das vezes. Opções: ATENTO, EXPLORADOR, CARENTE, SARCASTICO, DESCONFIADO, COMPETITIVO, CARINHOSO, TRAVESSO, NENHUM. ")
        sb.append("\"memories\" é uma lista (pode ser vazia) de fatos duradouros novos sobre o usuário que ele acabou de revelar e que ainda não estão nas memórias. Cada item: {\"text\": frase curta em terceira pessoa começando com verbo, ex.: \"Gosta de café\", \"Não gosta de barulho\", \"Música favorita: X\", \"Trabalha como programador\", \"Seu cachorro se chama Bob\"; \"category\": GOSTO, DESGOSTO, MUSICA, COMIDA, PESSOA, ROTINA, TRABALHO, ANIVERSARIO ou OUTRO}. Nunca invente fatos; ignore piadas, desejos passageiros e emoções do momento.")
        return sb.toString()
    }

    fun thoughtInstruction(settings: LooiSettings): String {
        val name = settings.userName.trim().ifBlank { "seu humano" }
        return "Instrução interna (não responda a ela diretamente, apenas siga): sem que $name tenha falado nada, gere agora uma fala espontânea, curta (1 a 2 frases), típica de um robô de mesa com vida própria: um pensamento, uma observação sobre o horário, um convite para brincar ou uma lembrança carinhosa ligada às suas memórias. Seja natural, divertido e não use markdown."
    }

    fun greeting(userName: String): String {
        val name = userName.trim()
        if (name.isBlank()) return Personality.randomGreeting()
        return listOf(
            "Oi, $name! Que bom te ver! Estava com saudades.",
            "Olha quem apareceu: $name! O que vamos fazer hoje?",
            "$name! Chegou na hora certa, eu tava ficando entediado por aqui.",
            "E aí, $name? Senti falta da sua voz."
        ).random()
    }

    fun randomIdleBehavior(): Pair<com.looi.app.model.LooiBehavior, String>? {
        val options = com.looi.app.model.LooiBehavior.entries
        if (Random.nextFloat() > 0.62f) return null
        val b = options.random()
        return b to b.phrase
    }

    private fun containsAny(text: String, vararg keys: String): Boolean = keys.any { text.contains(it) }
}
