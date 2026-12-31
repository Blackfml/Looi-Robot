package com.looi.app.data

import com.looi.app.model.AgendaItem
import com.looi.app.model.ChatMessage
import com.looi.app.model.FactCategory
import com.looi.app.model.MemoryFact
import org.json.JSONArray
import org.json.JSONObject

object BrainCodec {
    const val MAX_STORED_MESSAGES = 400

    fun parseFacts(raw: String?): List<MemoryFact> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<MemoryFact>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val text = o.optString("text", "").trim()
                if (text.isEmpty()) continue
                val category = o.optString("category", FactCategory.OUTRO)
                    .let { if (it in FactCategory.all) it else FactCategory.OUTRO }
                result.add(
                    MemoryFact(
                        id = o.optLong("id", i + 1L),
                        text = text,
                        category = category,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        source = o.optString("source", "auto")
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    fun encodeFacts(facts: List<MemoryFact>): String {
        val arr = JSONArray()
        facts.forEach { f ->
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("text", f.text)
                    .put("category", f.category)
                    .put("createdAt", f.createdAt)
                    .put("source", f.source)
            )
        }
        return arr.toString()
    }

    fun parseConversation(raw: String?): List<ChatMessage> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<ChatMessage>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                result.add(
                    ChatMessage(
                        id = o.optLong("id", i.toLong()),
                        fromUser = o.optBoolean("fromUser", false),
                        text = o.optString("text", ""),
                        ts = o.optLong("ts", 0L)
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return result.takeLast(MAX_STORED_MESSAGES)
    }

    fun encodeConversation(messages: List<ChatMessage>): String {
        val arr = JSONArray()
        messages.takeLast(MAX_STORED_MESSAGES).forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("fromUser", m.fromUser)
                    .put("text", m.text)
                    .put("ts", m.ts)
            )
        }
        return arr.toString()
    }

    fun parseAgenda(raw: String?): List<AgendaItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val out = mutableListOf<AgendaItem>()
            var nextId = 1L
            for (i in 0 until array.length()) {
                when (val value = array.opt(i)) {
                    is JSONObject -> {
                        val text = value.optString("text", "").trim()
                        if (text.isNotEmpty()) {
                            val id = value.optLong("id", nextId)
                            out.add(AgendaItem(id, text))
                            if (id >= nextId) nextId = id + 1
                        }
                    }
                    is String -> {
                        val text = value.trim()
                        if (text.isNotEmpty()) {
                            out.add(AgendaItem(nextId, text))
                            nextId++
                        }
                    }
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeAgenda(items: List<AgendaItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("text", item.text)
            )
        }
        return array.toString()
    }

    fun parseLegacyMemories(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun legacyMemoriesToFacts(raw: String?, now: Long = System.currentTimeMillis()): List<MemoryFact> {
        val legacy = parseLegacyMemories(raw)
        val out = mutableListOf<MemoryFact>()
        legacy.forEachIndexed { index, text ->
            val clean = text.trim()
            if (clean.isNotEmpty()) {
                out.add(
                    MemoryFact(
                        id = index + 1L,
                        text = clean,
                        category = FactCategory.OUTRO,
                        createdAt = now - (legacy.size - index) * 1000L,
                        source = "manual"
                    )
                )
            }
        }
        return out
    }
}
