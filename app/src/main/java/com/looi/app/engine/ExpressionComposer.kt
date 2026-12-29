package com.looi.app.engine

import androidx.compose.ui.graphics.Color
import com.looi.app.model.EffectStyle
import com.looi.app.model.LooiMood
import com.looi.app.robot.BrowStyle
import com.looi.app.robot.EyeShape
import com.looi.app.robot.MouthStyle
import kotlin.random.Random

internal data class MicroReaction(
    val eyeLeft: EyeShape,
    val eyeRight: EyeShape,
    val lid: Float,
    val brow: BrowStyle,
    val mouth: MouthStyle,
    val blush: Float,
    val particle: EffectStyle,
    val accent: Color,
    val tiltDeg: Float,
    val sfx: String,
    val label: String
)

internal object ExpressionComposer {
    private val eyeShapes = EyeShape.entries
    private val mouths = MouthStyle.entries
    private val brows = BrowStyle.entries
    private val particles = listOf(EffectStyle.HEARTS, EffectStyle.SPARKLES, EffectStyle.QUESTION, EffectStyle.ALERT, EffectStyle.NOTE, EffectStyle.BOLT, EffectStyle.THOUGHT, EffectStyle.SWEAT, EffectStyle.TEAR, EffectStyle.NONE)
    private val accents = listOf(0xFF5FF2FF, 0xFF6FF4FF, 0xFF67F0FF, 0xFF9FE3FF, 0xFF6CA8FF, 0xFFFF5F6D, 0xFFFFD45E, 0xFF5CE08A, 0xFF4E9BFF)

    fun compose(mood: LooiMood, valence: Float, energy: Float, affection: Float, seed: Int = (System.currentTimeMillis() / 1000).toInt()): MicroReaction {
        val r = Random(seed)
        val e = energy.coerceIn(0f, 1f)
        val aff = affection.coerceIn(0f, 1f)
        val v = valence.coerceIn(-1f, 1f)
        val feel = if (v > .35f) "feliz" else if (v < -.35f) "triste" else if (e > .65f) "agitado" else "calmo"
        val baseEyes = when {
            aff > .75f && r.nextFloat() < .6f -> EyeShape.HEART
            e > .7f && r.nextFloat() < .5f -> EyeShape.STAR
            v < -.4f -> EyeShape.HALF
            v > .3f -> EyeShape.DOME
            else -> maybe(mood, r)
        }
        val mouth = when {
            aff > .7f -> if (r.nextBoolean()) MouthStyle.SMILE else MouthStyle.SMALL_SMILE
            e > .7f -> if (r.nextBoolean()) MouthStyle.OPEN_SMILE else MouthStyle.BIG_OPEN
            v < -.35f -> if (r.nextBoolean()) MouthStyle.POUT else MouthStyle.FROWN
            else -> if (r.nextBoolean()) MouthStyle.SMIRK else MouthStyle.SMILE
        }
        val brow = when {
            aff > .6f -> BrowStyle.ONE_UP
            v < -.3f -> BrowStyle.SAD
            e > .65f -> BrowStyle.RAISED
            e < .25f -> BrowStyle.LOW
            else -> brows[r.nextInt(brows.size)]
        }
        val particle = when {
            aff > .8f -> EffectStyle.HEARTS
            e > .8f -> EffectStyle.SPARKLES
            v < -.4f -> EffectStyle.TEAR
            else -> particles[r.nextInt(particles.size)]
        }
        val accent = Color(accents[r.nextInt(accents.size)])
        val left = if (maybe(mood, r) == EyeShape.ARC_UP && r.nextBoolean()) EyeShape.ARC_UP else baseEyes
        val right = baseEyes
        return MicroReaction(
            eyeLeft = left, eyeRight = right, lid = if (e < .3f) .55f + r.nextFloat() * .2f else r.nextFloat() * .1f,
            brow = brow, mouth = mouth, blush = (aff * .9f + r.nextFloat() * .1f).coerceIn(0f, 1f),
            particle = particle, accent = accent, tiltDeg = (v * 5f + (r.nextFloat() - .5f) * 3f),
            sfx = when { e > .75f -> "HAPPY"; aff > .75f -> "PET"; v < -.4f -> "SAD"; else -> "CLICK" },
            label = "olhar $feel"
        )
    }

    private fun maybe(mood: LooiMood, r: Random): EyeShape = when (mood) {
        LooiMood.FELIZ -> EyeShape.DOME
        LooiMood.EMPOLGADO -> EyeShape.STAR
        LooiMood.CURIOSO, LooiMood.SURPRESO, LooiMood.ASSUSTADO -> EyeShape.WIDE
        LooiMood.TRISTE, LooiMood.SOLITARIO -> EyeShape.DOME
        LooiMood.IRRITADO -> if (r.nextBoolean()) EyeShape.HALF else EyeShape.WIDE
        LooiMood.SONOLENTO, LooiMood.DORMINDO -> EyeShape.HALF
        LooiMood.BRINCALHAO -> EyeShape.ARC_UP
        LooiMood.ENVERGONHADO -> EyeShape.SMALL
        else -> eyeShapes[r.nextInt(eyeShapes.size)]
    }

    fun catalogSize(): Int = eyeShapes.size * eyeShapes.size * mouths.size * brows.size * particles.size * accents.size
}
