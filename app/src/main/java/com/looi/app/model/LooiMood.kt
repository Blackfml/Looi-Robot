package com.looi.app.model

import androidx.compose.ui.graphics.Color

enum class ExprStyle {
    HAPPY, ANGRY, SAD, SURPRISED, CURIOUS, SCARED, SLEEPY, ASLEEP,
    PLAYFUL, SHY, LONELY, EXCITED,
    ATTENTIVE, EXPLORER, CLINGY, SARCASTIC, SUSPICIOUS, COMPETITIVE, AFFECTIONATE, MISCHIEVOUS
}

enum class EffectStyle {
    HEARTS, SPARKLES, ZZZ, QUESTION, ALERT, SWEAT, TEAR, ANGER, NOTE, THOUGHT, BOLT, NONE
}

data class MotionSpec(
    val durationMs: Int = 3600,
    val bobUnits: Float = 3f,
    val rockDeg: Float = 1.2f,
    val tiltDeg: Float = 0f,
    val lowerUnits: Float = 0f,
    val shakeUnits: Float = 0f,
    val blinkEnabled: Boolean = true
)

private val CYAN = Color(0xFF5FF2FF)
private val CYAN_LIGHT = Color(0xFF7FD8FF)
private val DEEP_BLUE = Color(0xFF1638FF)
private val SOFT_BLUE = Color(0xFF7FD4FF)

enum class LooiMood(
    val label: String,
    val phrase: String,
    val style: ExprStyle,
    val accent: Color,
    val eye: Color,
    val eyeBase: Color,
    val effect: EffectStyle,
    val motion: MotionSpec
) {
    FELIZ(
        label = "Feliz",
        phrase = "Eba! Adorei isso! Você me deixou super feliz!",
        style = ExprStyle.HAPPY,
        accent = CYAN,
        eye = CYAN,
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.HEARTS,
        motion = MotionSpec(durationMs = 2400, bobUnits = 4f, rockDeg = 2f, tiltDeg = 2f)
    ),
    IRRITADO(
        label = "Irritado",
        phrase = "Humpf! Assim você me provoca. Vou ficar de cara feia!",
        style = ExprStyle.ANGRY,
        accent = Color(0xFFFF5F6D),
        eye = Color(0xFFFF6472),
        eyeBase = Color(0xFFAA1236),
        effect = EffectStyle.ANGER,
        motion = MotionSpec(durationMs = 520, bobUnits = 1.5f, rockDeg = 0.8f, tiltDeg = -4f, shakeUnits = 1.4f)
    ),
    TRISTE(
        label = "Triste",
        phrase = "Poxa... fiquei chateado. Queria só um carinho.",
        style = ExprStyle.SAD,
        accent = SOFT_BLUE,
        eye = CYAN_LIGHT,
        eyeBase = Color(0xFF1B3ED6),
        effect = EffectStyle.TEAR,
        motion = MotionSpec(durationMs = 5200, bobUnits = 2f, rockDeg = 0.6f, tiltDeg = -5f, lowerUnits = 6f)
    ),
    SURPRESO(
        label = "Surpreso",
        phrase = "Uau! Não esperava por essa! Que susto bom!",
        style = ExprStyle.SURPRISED,
        accent = Color(0xFF6FF4FF),
        eye = Color(0xFF6FF4FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.ALERT,
        motion = MotionSpec(durationMs = 1700, bobUnits = 4.5f, rockDeg = 1.5f, tiltDeg = 0f, blinkEnabled = false)
    ),
    CURIOSO(
        label = "Curioso",
        phrase = "Hum? O que é isso? Me conta mais!",
        style = ExprStyle.CURIOUS,
        accent = Color(0xFF5FE9FF),
        eye = Color(0xFF5FF0FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.QUESTION,
        motion = MotionSpec(durationMs = 3200, bobUnits = 3f, rockDeg = 1.8f, tiltDeg = 6f)
    ),
    ASSUSTADO(
        label = "Assustado",
        phrase = "Ih! Você me assustou! Cuidado com o meu coraçãozinho!",
        style = ExprStyle.SCARED,
        accent = Color(0xFF9BF1FF),
        eye = Color(0xFFA5F4FF),
        eyeBase = Color(0xFF2350FF),
        effect = EffectStyle.SWEAT,
        motion = MotionSpec(durationMs = 240, bobUnits = 1f, rockDeg = 0.5f, tiltDeg = -3f, shakeUnits = 1.8f, blinkEnabled = false)
    ),
    SONOLENTO(
        label = "Sonolento",
        phrase = "Zzz... estou com tanto sono... só mais cinco minutinhos...",
        style = ExprStyle.SLEEPY,
        accent = Color(0xFF6FC8FF),
        eye = Color(0xFF7FD8FF),
        eyeBase = Color(0xFF1B3ED6),
        effect = EffectStyle.ZZZ,
        motion = MotionSpec(durationMs = 4800, bobUnits = 2.6f, rockDeg = 1f, tiltDeg = 4f, lowerUnits = 3f)
    ),
    DORMINDO(
        label = "Dormindo",
        phrase = "Zzz... sonhando com elétrons e estrelinhas...",
        style = ExprStyle.ASLEEP,
        accent = Color(0xFF4E9BFF),
        eye = Color(0xFF67B8FF),
        eyeBase = Color(0xFF152AB8),
        effect = EffectStyle.ZZZ,
        motion = MotionSpec(durationMs = 6200, bobUnits = 2f, rockDeg = 0.4f, tiltDeg = -2f, lowerUnits = 4f, blinkEnabled = false)
    ),
    BRINCALHAO(
        label = "Brincalhão",
        phrase = "Hehe! Te peguei nessa! Quer brincar comigo?",
        style = ExprStyle.PLAYFUL,
        accent = Color(0xFF67F0FF),
        eye = Color(0xFF67F0FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.NOTE,
        motion = MotionSpec(durationMs = 1500, bobUnits = 3.5f, rockDeg = 6f, tiltDeg = 0f)
    ),
    ENVERGONHADO(
        label = "Envergonhado",
        phrase = "Ahh, assim você me deixa sem graça...",
        style = ExprStyle.SHY,
        accent = Color(0xFFFF8FB5),
        eye = CYAN,
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.SWEAT,
        motion = MotionSpec(durationMs = 4200, bobUnits = 2.2f, rockDeg = 1.2f, tiltDeg = 5f, lowerUnits = 3f)
    ),
    SOLITARIO(
        label = "Solitário",
        phrase = "Ei... você pode ficar mais um pouquinho comigo? Tô sozinho aqui.",
        style = ExprStyle.LONELY,
        accent = Color(0xFF6CA8FF),
        eye = Color(0xFF6FB8FF),
        eyeBase = Color(0xFF1832C8),
        effect = EffectStyle.THOUGHT,
        motion = MotionSpec(durationMs = 5600, bobUnits = 1.8f, rockDeg = 0.5f, tiltDeg = -4f, lowerUnits = 8f)
    ),
    EMPOLGADO(
        label = "Empolgado",
        phrase = "Uhuul! Isso vai ser demais! Bora, bora, bora!",
        style = ExprStyle.EXCITED,
        accent = Color(0xFFFFD45E),
        eye = Color(0xFF6FF6FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.SPARKLES,
        motion = MotionSpec(durationMs = 700, bobUnits = 6f, rockDeg = 2.5f, tiltDeg = 0f)
    )
}

enum class LooiBehavior(
    val label: String,
    val phrase: String,
    val style: ExprStyle,
    val accent: Color,
    val eye: Color,
    val eyeBase: Color,
    val effect: EffectStyle,
    val motion: MotionSpec
) {
    ATENTO(
        label = "Atento",
        phrase = "Estou de olho em você, hein! Não escapa nada de mim.",
        style = ExprStyle.ATTENTIVE,
        accent = CYAN,
        eye = CYAN,
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.NONE,
        motion = MotionSpec(durationMs = 3000, bobUnits = 2.8f, rockDeg = 1.2f)
    ),
    EXPLORADOR(
        label = "Explorador",
        phrase = "Deixa eu dar uma olhada por aqui... O que será que tem ali?",
        style = ExprStyle.EXPLORER,
        accent = CYAN,
        eye = CYAN,
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.QUESTION,
        motion = MotionSpec(durationMs = 2600, bobUnits = 3f, rockDeg = 2.5f, tiltDeg = 5f)
    ),
    CARENTE(
        label = "Carente",
        phrase = "Ei, ei! Me dá um pouco de atenção? Prometo ser fofinho!",
        style = ExprStyle.CLINGY,
        accent = Color(0xFFFF7FA6),
        eye = CYAN,
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.HEARTS,
        motion = MotionSpec(durationMs = 2400, bobUnits = 3.5f, rockDeg = 3f, tiltDeg = 4f)
    ),
    SARCASTICO(
        label = "Sarcástico",
        phrase = "Ah, claro... porque isso faz total sentido. Confia.",
        style = ExprStyle.SARCASTIC,
        accent = Color(0xFFB9C4D0),
        eye = Color(0xFF8FE9FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.NONE,
        motion = MotionSpec(durationMs = 3400, bobUnits = 2f, rockDeg = 2f, tiltDeg = 6f)
    ),
    DESCONFIADO(
        label = "Desconfiado",
        phrase = "Hmm... tem algo estranho nisso. Tem certeza disso?",
        style = ExprStyle.SUSPICIOUS,
        accent = Color(0xFF9BD0FF),
        eye = Color(0xFF8FD8FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.QUESTION,
        motion = MotionSpec(durationMs = 3000, bobUnits = 1.8f, rockDeg = 1.2f, tiltDeg = -4f)
    ),
    COMPETITIVO(
        label = "Competitivo",
        phrase = "Achou que ia me ganhar? Vamos ver quem é o melhor!",
        style = ExprStyle.COMPETITIVE,
        accent = Color(0xFFFFC14D),
        eye = Color(0xFF6FF4FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.BOLT,
        motion = MotionSpec(durationMs = 1100, bobUnits = 4f, rockDeg = 2.8f, tiltDeg = -3f)
    ),
    CARINHOSO(
        label = "Carinhoso",
        phrase = "Own... você é muito legal comigo! Toma um abraço digital!",
        style = ExprStyle.AFFECTIONATE,
        accent = Color(0xFFFF7FA6),
        eye = CYAN,
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.HEARTS,
        motion = MotionSpec(durationMs = 2300, bobUnits = 3.8f, rockDeg = 2.4f, tiltDeg = 3f)
    ),
    TRAVESSO(
        label = "Travesso",
        phrase = "Hehe, prepare-se para a travessura! Ninguém está a salvo!",
        style = ExprStyle.MISCHIEVOUS,
        accent = Color(0xFF67F0FF),
        eye = Color(0xFF67F0FF),
        eyeBase = DEEP_BLUE,
        effect = EffectStyle.NOTE,
        motion = MotionSpec(durationMs = 1300, bobUnits = 4f, rockDeg = 5.5f)
    )
}
