package com.looi.app.data

import android.content.Context
import android.content.SharedPreferences
import com.looi.app.model.FactCategory
import com.looi.app.model.MemoryFact
import com.looi.app.viewmodel.ChatMessage
import org.json.JSONArray
import org.json.JSONObject

class BrainStore(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("looi_brain", Context.MODE_PRIVATE)

    fun loadFacts(): List<MemoryFact> {
        val raw = prefs.getString(KEY_FACTS, null)
        val result = mutableListOf<MemoryFact>()
        if (!raw.isNullOrBlank()) {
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
            }
        }
        if (result.isEmpty()) {
            result.addAll(migrateLegacyMemories())
            if (result.isNotEmpty()) saveFacts(result)
        }
        return result
    }

    fun saveFacts(facts: List<MemoryFact>) {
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
        prefs.edit().putString(KEY_FACTS, arr.toString()).apply()
    }

    fun loadConversation(): List<ChatMessage> {
        val raw = prefs.getString(KEY_CONVERSATION, null) ?: return emptyList()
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

    fun saveConversation(messages: List<ChatMessage>) {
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
        prefs.edit().putString(KEY_CONVERSATION, arr.toString()).apply()
    }

    fun clearConversation() {
        prefs.edit().remove(KEY_CONVERSATION).apply()
    }

    private fun migrateLegacyMemories(): List<MemoryFact> {
        return try {
            val legacy = MemoryStore(appContext).loadMemories()
            if (legacy.isEmpty()) return emptyList()
            val now = System.currentTimeMillis()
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
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val KEY_FACTS = "facts_json"
        private const val KEY_CONVERSATION = "conversation_json"
        const val MAX_STORED_MESSAGES = 400
    }
}
