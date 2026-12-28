package com.looi.app.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

class TtsCache(context: Context) {

    private val dir = File(context.applicationContext.cacheDir, "tts_charon")

    fun key(text: String): String =
        sha256(text.trim().replace(Regex("\\s+"), " ").take(420) + "|charon|v2")

    fun get(text: String): ByteArray? {
        val f = fileFor(text)
        return try {
            if (f.exists() && f.length() > 0) f.readBytes() else null
        } catch (_: Exception) {
            null
        }
    }

    fun put(text: String, pcm: ByteArray) {
        try {
            dir.mkdirs()
            fileFor(text).writeBytes(pcm)
            prune()
        } catch (_: Exception) {
        }
    }

    private fun fileFor(text: String) = File(dir, key(text) + ".pcm")

    private fun prune() {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        if (files.size <= MAX_FILES && files.sumOf { it.length() } <= MAX_BYTES) return
        files.sortedBy { it.lastModified() }.forEach {
            val current = dir.listFiles()?.filter { f -> f.isFile } ?: return
            if (current.size > MAX_FILES || current.sumOf { f -> f.length() } > MAX_BYTES) it.delete()
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_FILES = 80
        private const val MAX_BYTES = 24L * 1024 * 1024
    }
}
