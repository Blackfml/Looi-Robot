package com.looi.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class TtsCache(context: Context) {

    private val dir = File(context.applicationContext.cacheDir, "tts_charon")

    fun key(text: String, style: String, voice: String = "Charon", sampleRate: Int = 24_000): String {
        val clean = text.trim().replace(Regex("\\s+"), " ").take(420)
        return sha256("$clean|$voice|$style|$sampleRate|v4")
    }

    fun get(text: String, style: String, voice: String = "Charon", sampleRate: Int = 24_000): ByteArray? {
        val wav = wavFor(text, style, voice, sampleRate)
        return try {
            if (!wav.exists() || wav.length() <= WAV_HEADER_BYTES) return null
            val all = wav.readBytes()
            if (!isRiffWave(all)) return null
            all.copyOfRange(WAV_HEADER_BYTES, all.size)
        } catch (_: Exception) {
            null
        }
    }

    fun put(text: String, pcm: ByteArray, style: String, voice: String = "Charon", sampleRate: Int = 24_000) {
        try {
            dir.mkdirs()
            val clean = text.trim().replace(Regex("\\s+"), " ").take(420)
            val id = key(text, style, voice, sampleRate)
            val wav = File(dir, "$id.wav")
            val meta = File(dir, "$id.json")
            wav.writeBytes(toWav(pcm, sampleRate))
            meta.writeText(JSONObject().apply {
                put("text", clean)
                put("voice", voice)
                put("style", style)
                put("sampleRate", sampleRate)
                put("pcmBytes", pcm.size)
                put("createdAt", System.currentTimeMillis())
                put("version", 4)
            }.toString())
            prune()
        } catch (_: Exception) {
        }
    }

    fun clear() {
        try {
            dir.listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {
        }
    }

    private fun wavFor(text: String, style: String, voice: String, sampleRate: Int) =
        File(dir, key(text, style, voice, sampleRate) + ".wav")

    private fun toWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val header = ByteBuffer.allocate(WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcm.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm.size)
        }.array()
        return header + pcm
    }

    private fun isRiffWave(bytes: ByteArray): Boolean = bytes.size > WAV_HEADER_BYTES &&
        String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE"

    private fun prune() {
        val wavs = dir.listFiles()?.filter { it.isFile && it.extension == "wav" } ?: return
        val totalBytes = wavs.sumOf { it.length() }
        if (wavs.size <= MAX_FILES && totalBytes <= MAX_BYTES) return
        var count = wavs.size
        var bytes = totalBytes
        wavs.sortedBy { it.lastModified() }.forEach { f ->
            if (count > MAX_FILES || bytes > MAX_BYTES) {
                val size = f.length()
                f.delete()
                File(f.absolutePath.removeSuffix(".wav") + ".json").delete()
                count--
                bytes -= size
            }
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val WAV_HEADER_BYTES = 44
        private const val MAX_FILES = 80
        private const val MAX_BYTES = 24L * 1024 * 1024
    }
}
