package com.looi.app.robot

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class Sfx { WAKE, LISTENING, PET, SURPRISE, YAWN, CHARGER, NOTIFICATION, SHUTTER, SAD, HAPPY, CLICK, TICK, GAME_WIN, GAME_LOSE, BOOT }

object RobotSoundSynth {
    private const val SR = 24000
    @Volatile var enabled: Boolean = true

    private fun tone(durMs: Int, f0: Float, f1: Float, amp: Float = 0.35f, decay: Float = 4f): ShortArray {
        val n = (SR * durMs / 1000)
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i / n.toFloat()
            val f = f0 + (f1 - f0) * t
            phase += 2.0 * PI * f / SR
            val env = exp(-decay * t) * minOf(1f, i / (SR * 0.008f))
            out[i] = (sin(phase) * amp * env * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun seq(vararg parts: ShortArray): ShortArray {
        val total = parts.sumOf { it.size }
        val out = ShortArray(total)
        var pos = 0
        for (p in parts) { System.arraycopy(p, 0, out, pos, p.size); pos += p.size }
        return out
    }

    private fun chord(notes: List<Pair<Float, Int>>, amp: Float = 0.22f): ShortArray {
        val dur = notes.maxOf { it.second }
        val n = SR * dur / 1000
        val out = ShortArray(n)
        for ((freq, d) in notes) {
            val m = SR * d / 1000
            for (i in 0 until m) {
                val t = i / m.toFloat()
                val env = sin(PI * t.toDouble()).toFloat().coerceAtLeast(0f) * 0.9f + (1 - t) * 0.1f
                val at = i.toDouble() / SR * 2.0 * PI * freq
                out[i] = (out[i] + sin(at) * amp * env * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    private fun render(sfx: Sfx): ShortArray = when (sfx) {
        Sfx.WAKE -> seq(tone(90, 660f, 990f, .32f, 3f), tone(150, 990f, 1320f, .32f, 3f))
        Sfx.LISTENING -> seq(tone(70, 520f, 780f, .22f, 5f), tone(70, 780f, 1040f, .22f, 5f))
        Sfx.PET -> chord(listOf(523f to 220, 659f to 220, 784f to 320), .20f)
        Sfx.SURPRISE -> seq(tone(70, 700f, 1500f, .35f, 2f), tone(120, 1200f, 500f, .28f, 4f))
        Sfx.YAWN -> tone(520, 330f, 160f, .22f, 1.5f)
        Sfx.CHARGER -> seq(tone(90, 440f, 660f, .28f, 3f), tone(90, 660f, 880f, .28f, 3f), tone(160, 880f, 1100f, .26f, 2.5f))
        Sfx.NOTIFICATION -> seq(tone(80, 880f, 880f, .26f, 5f), tone(120, 1174f, 1174f, .26f, 4f))
        Sfx.SHUTTER -> seq(tone(30, 1800f, 400f, .45f, 10f), tone(50, 1200f, 700f, .20f, 8f))
        Sfx.SAD -> seq(tone(180, 440f, 392f, .22f, 2f), tone(260, 392f, 294f, .2f, 2f))
        Sfx.HAPPY -> seq(tone(90, 523f, 523f, .26f, 4f), tone(90, 659f, 659f, .26f, 4f), tone(180, 784f, 1046f, .26f, 3f))
        Sfx.CLICK -> tone(25, 1200f, 800f, .18f, 12f)
        Sfx.TICK -> tone(30, 1000f, 1000f, .22f, 12f)
        Sfx.GAME_WIN -> seq(tone(110, 523f, 523f, .26f, 3f), tone(110, 659f, 659f, .26f, 3f), tone(110, 784f, 784f, .26f, 3f), tone(240, 1046f, 1046f, .28f, 2f))
        Sfx.GAME_LOSE -> seq(tone(160, 440f, 370f, .24f, 2.5f), tone(260, 330f, 220f, .22f, 2f))
        Sfx.BOOT -> seq(tone(120, 392f, 523f, .24f, 3f), tone(120, 659f, 784f, .24f, 3f), tone(220, 1046f, 1046f, .22f, 2f))
    }

    fun play(sfx: Sfx) {
        if (!enabled) return
        Thread {
            var track: AudioTrack? = null
            try {
                val pcm = render(sfx)
                val bytes = pcm.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SR)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(bytes, AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((pcm.size * 1000L / SR) + 40L)
                try { track.stop() } catch (_: Exception) {}
            } catch (_: Exception) {
            } finally {
                try { track?.release() } catch (_: Exception) {}
            }
        }.start()
    }
}
