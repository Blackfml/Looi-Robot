package com.looi.app.data

import android.content.Context
import com.looi.app.model.AgendaItem
import org.json.JSONArray
import org.json.JSONObject

class MemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("looi_memory", Context.MODE_PRIVATE)

    fun loadMemories(): List<String> = loadList("memories_json")

    fun loadAgenda(): List<AgendaItem> {
        val raw = prefs.getString("agenda_json", "[]") ?: "[]"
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

    fun saveMemories(items: List<String>) {
        prefs.edit().putString("memories_json", JSONArray(items).toString()).apply()
    }

    fun saveAgenda(items: List<AgendaItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("text", item.text)
            )
        }
        prefs.edit().putString("agenda_json", array.toString()).apply()
    }

    private fun loadList(key: String): List<String> {
        val raw = prefs.getString(key, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
