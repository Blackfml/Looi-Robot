package com.looi.app.data

import android.content.Context
import org.json.JSONArray

class MemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("looi_memory", Context.MODE_PRIVATE)

    fun loadMemories(): List<String> = loadList("memories_json")

    fun loadAgenda(): List<String> = loadList("agenda_json")

    fun saveMemories(items: List<String>) {
        prefs.edit().putString("memories_json", JSONArray(items).toString()).apply()
    }

    fun saveAgenda(items: List<String>) {
        prefs.edit().putString("agenda_json", JSONArray(items).toString()).apply()
    }

    private fun loadList(key: String): List<String> {
        val raw = prefs.getString(key, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
