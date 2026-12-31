package com.looi.app.wake

import java.text.Normalizer

object WakePhraseMatcher {
    const val WAKE_GRAMMAR =
        "[\"lui\",\"luis\",\"luiz\",\"oi lui\",\"ei lui\",\"oi luis\",\"ei luis\",\"oi luiz\",\"ei luiz\",\"[unk]\"]"

    private val standalone = setOf("looi", "lui", "luis", "luoi", "looy")
    private val variants = setOf("looi", "lui", "luis", "luiz", "luoi", "looy")
    private val prefixes = setOf("oi", "ei")

    fun normalize(raw: String): String =
        Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun matches(raw: String): Boolean {
        val norm = normalize(raw)
        if (norm.isEmpty()) return false
        val tokens = norm.split(" ")
        if (tokens.any { it in standalone }) return true
        if (tokens.size >= 2 && tokens[0] in prefixes) {
            val second = tokens[1]
            if (second in variants || second == "robo") return true
        }
        return false
    }

    fun extractCommand(raw: String): String {
        val words = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val normalized = words.map { normalize(it) }
        var index = 0
        while (index < words.size) {
            if (isWakeAt(normalized, index)) {
                index += wakeLengthAt(normalized, index)
            } else {
                break
            }
        }
        if (index == 0) return ""
        return words.drop(index)
            .joinToString(" ")
            .trim()
            .trimStart(',', '.', '!', '?', ':', ';', '-', '—', ' ')
            .trim()
    }

    private fun isWakeAt(normalized: List<String>, index: Int): Boolean {
        if (index >= normalized.size) return false
        if (normalized[index] in standalone) return true
        if (normalized[index] in prefixes && index + 1 < normalized.size) {
            val second = normalized[index + 1]
            return second in variants || second == "robo"
        }
        return false
    }

    private fun wakeLengthAt(normalized: List<String>, index: Int): Int {
        if (normalized[index] in standalone) return 1
        return if (normalized[index] in prefixes && index + 1 < normalized.size) 2 else 1
    }
}
