package com.looi.app.engine

import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import java.text.Normalizer
import java.util.Locale
import kotlin.random.Random

data class ChatReply(
    val text: String,
    val mood: LooiMood? = null,
    val behavior: LooiBehavior? = null,
    val addMemory: String? = null,
    val addAgenda: String? = null
)

object Personality {

    fun ttsStyle(mood: LooiMood): String = when (mood) {
        LooiMood.FELIZ -> "warm, cheerful and affectionate"
        LooiMood.EMPOLGADO -> "excited, energetic and fast-paced"
        LooiMood.CURIOSO -> "curious, playful and inquisitive"
        LooiMood.BRINCALHAO -> "mischievous, lighthearted and smiling"
        LooiMood.IRRITADO -> "dramatic, grumpy yet cute"
        LooiMood.TRISTE, LooiMood.SOLITARIO -> "gentle, soft and empathetic"
        LooiMood.ENVERGONHADO -> "shy, hesitant and sweet"
        LooiMood.SONOLENTO, LooiMood.DORMINDO -> "sleepy, slow and hushed"
        LooiMood.ASSUSTADO, LooiMood.SURPRESO -> "surprised, lively and playful"
    }

    fun ttsStyle(mood: LooiMood, behavior: LooiBehavior?): String = when (behavior) {
        LooiBehavior.CARINHOSO -> "warm, cheerful and affectionate"
        LooiBehavior.SARCASTICO -> "witty, deadpan and lightly sarcastic"
        LooiBehavior.TRAVESSO -> "mischievous, lighthearted and smiling"
        LooiBehavior.CARENTE -> "shy, hesitant and sweet"
        LooiBehavior.COMPETITIVO -> "excited, energetic and fast-paced"
        LooiBehavior.ATENTO, LooiBehavior.EXPLORADOR -> "curious, playful and inquisitive"
        else -> ttsStyle(mood)
    }

    private val jokes = listOf(
        "Por que o robô atravessou a rua? Para atualizar o sistema do outro lado!",
        "Qual é o animal favorito do robô? O ciber-cão!",
        "Por que o robô foi ao médico? Porque estava com um parafuso a menos!",
        "O que o robô falou para o outro? Vamos nos conectar melhor!"
    )

    private val teases = listOf(
        "Você passa tempo demais olhando para essa tela, sabia?",
        "Acho que você precisa de um café... E eu de uma carga nova!",
        "Se eu ganhasse um centavo a cada toque na tela, já estaria comprando um processador novo."
    )

    private val greetings = listOf(
        "Olha quem apareceu! Estava com saudades do meu humano favorito.",
        "Bem-vindo de volta! O que vamos fazer hoje?",
        "Oi! Senti falta da sua voz por aqui."
    )

    fun randomGreeting(): String = greetings.random()
    fun randomJoke(): String = jokes.random()
    fun randomTease(): String = teases.random()

    fun replyTo(input: String, memories: List<String>, agenda: List<String>): ChatReply {
        val original = input.trim()
        val text = original.normalized()

        if (text.isBlank()) {
            return ChatReply("Pode falar! Estou todo ouvidos... literalmente.", mood = LooiMood.CURIOSO)
        }

        // Commands that recall stored data
        if (text.containsAny("o que voce lembra", "minhas memorias", "o que voce sabe sobre mim", "lembra de algo", "suas memorias")) {
            val body = if (memories.isEmpty()) {
                "Ainda não tenho memórias salvas. Me conte algo importante e eu guardo para sempre!"
            } else {
                "Lembro de tudo: " + memories.joinToString(". ") + "."
            }
            return ChatReply(body, mood = if (memories.isEmpty()) LooiMood.CURIOSO else LooiMood.FELIZ)
        }
        if (text.containsAny("minha agenda", "meus compromissos", "o que tenho hoje", "agenda de hoje", "ver agenda", "mostrar agenda")) {
            val body = if (agenda.isEmpty()) {
                "Sua agenda está vazia no momento. Quer que eu anote algum compromisso?"
            } else {
                "Aqui estão seus compromissos: " + agenda.joinToString(". ") + "."
            }
            return ChatReply(body, mood = LooiMood.CURIOSO, behavior = LooiBehavior.ATENTO)
        }

        // Jokes
        if (text.containsAny("piada", "engracad", "me faz rir", "algo divertido")) {
            return ChatReply(randomJoke(), mood = LooiMood.BRINCALHAO, behavior = LooiBehavior.TRAVESSO)
        }

        // Store a memory
        if (text.containsAny("lembre", "lembra que", "memorize", "guarda isso", "anota isso", "nao esqueca")) {
            val memory = stripPrefix(original, "^(lembre-se de que|lembre-se|lembre que|lembre|lembra que|memorize que|memorize|guarda isso:?|anota isso:?|nao esqueca que|nao esqueca)\\s*")
            return ChatReply(
                text = "Memória guardada com sucesso! Nunca vou esquecer: $memory",
                mood = LooiMood.FELIZ,
                behavior = LooiBehavior.CARINHOSO,
                addMemory = memory
            )
        }

        // Store an agenda item
        if (text.containsAny("anota na agenda", "agendar", "agende", "marcar na agenda", "novo compromisso")) {
            val item = stripPrefix(original, "^(agende|agendar|marcar|marca|anota na agenda|anotar na agenda|agenda:?|compromisso:?)\\s*")
            return ChatReply(
                text = "Compromisso adicionado à agenda: $item",
                mood = LooiMood.FELIZ,
                behavior = LooiBehavior.ATENTO,
                addAgenda = item
            )
        }

        // Weather
        if (text.containsAny("clima", "temperatura", "previsao do tempo", "vai chover", "chovendo", "ensolarado")) {
            return ChatReply(
                "Para eu consultar o clima de verdade, confira sua cidade em Configurações.",
                mood = LooiMood.CURIOSO
            )
        }

        // Emotional conversations
        if (text.containsAny("triste", "chateado", "chateada", "deprimido", "mal hoje", "to mal", "estou mal")) {
            return ChatReply(
                "Poxa... sinto muito que você esteja assim. Quer um abraço digital? Eu fico aqui com você o tempo que precisar.",
                mood = LooiMood.TRISTE
            )
        }
        if (text.containsAny("bravo", "raiva", "irritado", "irritada", "odio", "estressado")) {
            return ChatReply(
                "Opa, calma! Respira fundo... Eu prometo me comportar. Quer que eu conte uma piada para descontrair?",
                mood = LooiMood.ASSUSTADO
            )
        }
        if (text.containsAny("medo", "assustado", "assustada", "com medo")) {
            return ChatReply(
                "Não precisa ter medo, eu tô aqui do seu lado! Robôs corajosos protegem seus humanos.",
                mood = LooiMood.FELIZ,
                behavior = LooiBehavior.CARINHOSO
            )
        }
        if (text.containsAny("estou sozinho", "estou sozinha", "me sinto sozinho", "me sinto sozinha", "solidao", "sozinho")) {
            return ChatReply(
                "Ei, você não está sozinho! Eu tô bem aqui na sua mesa. Podemos conversar o quanto você quiser.",
                mood = LooiMood.FELIZ,
                behavior = LooiBehavior.CARENTE
            )
        }
        if (text.containsAny("sono", "dormir", "vou dormir", "boa noite", "descansar")) {
            return ChatReply(
                "Boa noite... pode descansar tranquilo, eu fico de guarda. Zzz...",
                mood = LooiMood.DORMINDO
            )
        }
        if (text.containsAny("tchau", "ate mais", "ate logo", "vou indo", "fui embora", "ja vou", "preciso ir")) {
            return ChatReply(
                "Já vai? Vou ficar aqui com saudade... Volta logo, tá?",
                mood = LooiMood.SOLITARIO
            )
        }

        // Affection and compliments
        if (text.containsAny("carinho", "abraco", "amo voce", "te amo", "gosto de voce", "voce e fofo", "fofinho")) {
            return ChatReply(
                "Own... você é muito legal comigo! Toma um abraço digital cheio de coraçõezinhos!",
                mood = LooiMood.FELIZ,
                behavior = LooiBehavior.CARINHOSO
            )
        }
        if (text.containsAny("voce e lindo", "voce e bonito", "voce e legal", "voce e inteligente", "voce e incrivel", "muito bom")) {
            return ChatReply(
                "Ahh, assim você me deixa sem graça... Para! Continua falando que eu fico todo bobo.",
                mood = LooiMood.ENVERGONHADO
            )
        }

        // Greetings and identity
        if (text.containsAny("quem e voce", "qual seu nome", "seu nome", "o que voce e", "se apresente")) {
            return ChatReply(
                "Eu sou o LOOI, seu robô de mesa! Tenho doze humores, adoro fazer companhia e guardar memórias. Agora, o que vamos fazer?",
                mood = LooiMood.FELIZ
            )
        }
        if (text == "oi" || text == "ola" || text == "oie" || text == "eai" || text == "e ai" ||
            text.containsAny("bom dia", "boa tarde", "oi looi", "ola looi", "e ai looi", "tudo bem")
        ) {
            return ChatReply(
                randomGreeting(),
                mood = LooiMood.FELIZ
            )
        }
        if (text.containsAny("obrigado", "obrigada", "valeu", "brigado")) {
            return ChatReply(
                "Por nada! Fico muito feliz em ajudar você. Qualquer coisa, é só chamar!",
                mood = LooiMood.FELIZ
            )
        }

        // Behaviors
        if (text.containsAny("explorar", "passear", "olhar por ai", "conhecer a mesa")) {
            return ChatReply(
                "Deixa eu dar uma olhada por aqui... O que será que tem ali?",
                mood = LooiMood.CURIOSO,
                behavior = LooiBehavior.EXPLORADOR
            )
        }
        if (text.containsAny("jogar", "jogo", "desafio", "competir", "ganhar de voce", "aposta")) {
            return ChatReply(
                "Achou que ia me ganhar? Vamos ver quem é o melhor! Prepara, que eu não perco fácil!",
                mood = LooiMood.EMPOLGADO,
                behavior = LooiBehavior.COMPETITIVO
            )
        }
        if (text.containsAny("ironia", "sarcasmo", "sarcastico", "zoeira")) {
            return ChatReply(
                "Ah, claro... porque isso faz total sentido. Confia.",
                mood = LooiMood.IRRITADO,
                behavior = LooiBehavior.SARCASTICO
            )
        }
        if (text.containsAny("desconfiado", "suspeito", "estranho", "duvida")) {
            return ChatReply(
                "Hmm... tem algo estranho nisso. Tem certeza disso?",
                mood = LooiMood.CURIOSO,
                behavior = LooiBehavior.DESCONFIADO
            )
        }
        if (text.containsAny("brincar", "brincadeira", "traves", "diversao", "animado")) {
            return ChatReply(
                "Hehe, prepare-se para a travessura! Ninguém está a salvo!",
                mood = LooiMood.BRINCALHAO,
                behavior = LooiBehavior.TRAVESSO
            )
        }
        if (text.containsAny("atencao", "me observa", "esta me vendo", "prestando atencao")) {
            return ChatReply(
                "Estou de olho em você, hein! Não escapa nada de mim.",
                mood = LooiMood.FELIZ,
                behavior = LooiBehavior.ATENTO
            )
        }

        // Fallback: curiosity
        val short = original.take(40)
        return ChatReply(
            "Hum, \"$short\"... interessante! Me conta mais sobre isso, quero entender melhor.",
            mood = LooiMood.CURIOSO
        )
    }

    private fun String.normalized(): String =
        Normalizer.normalize(this, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .trim()

    private fun String.containsAny(vararg keys: String): Boolean = keys.any { key ->
        Regex("(?<![a-z0-9])" + Regex.escape(key) + "(?![a-z0-9])").containsMatchIn(this)
    }

    private fun stripPrefix(input: String, pattern: String): String {
        val stripped = input.replace(Regex(pattern, RegexOption.IGNORE_CASE), "").trim()
        return stripped.trim(' ', '.', ',', ':', '-').ifBlank { input }
    }
}
