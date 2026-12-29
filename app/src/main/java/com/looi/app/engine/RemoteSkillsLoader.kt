package com.looi.app.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class RemoteSkills(
    val jokes: List<String> = emptyList(),
    val seasonalPhrases: List<String> = emptyList(),
    val objectReactions: Map<String, List<String>> = emptyMap(),
    val challenges: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = jokes.isEmpty() && seasonalPhrases.isEmpty() && objectReactions.isEmpty() && challenges.isEmpty()
}

object RemoteSkillsParser {
    private val allowedKeys = setOf("jokes", "seasonal_phrases", "object_reactions", "challenges")

    fun parse(raw: String): Result<RemoteSkills> {
        return try {
        val o = JSONObject(raw)
        val keys = o.keys().asSequence().toSet()
        val unknown = keys - allowedKeys
        if (unknown.isNotEmpty()) return Result.failure(IllegalArgumentException("Campos desconhecidos: ${unknown.joinToString()}"))
        fun strings(obj: JSONObject, key: String, max: Int = 40): List<String> {
            val a = obj.optJSONArray(key) ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until minOf(a.length(), max)) {
                val s = a.optString(i, "").trim()
                if (s.isNotEmpty() && s.length <= 200) out.add(s)
            }
            return out
        }
        val reactions = LinkedHashMap<String, List<String>>()
        o.optJSONObject("object_reactions")?.let { r ->
            val it = r.keys()
            while (it.hasNext()) {
                val rawKey = it.next()
                val k = rawKey.lowercase().take(30)
                val list = strings(r, rawKey, 6)
                if (list.isNotEmpty()) reactions[k] = list
            }
        }
        val skills = RemoteSkills(
            jokes = strings(o, "jokes"),
            seasonalPhrases = strings(o, "seasonal_phrases"),
            objectReactions = reactions,
            challenges = strings(o, "challenges")
        )
        if (skills.isEmpty) Result.failure(IllegalArgumentException("skills.json sem conteúdo válido.")) else Result.success(skills)
    } catch (e: Exception) {
        Result.failure(IllegalArgumentException("JSON inválido: ${e.message}"))
    }
    }
}

class RemoteSkillsLoader(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("looi_remote_skills", Context.MODE_PRIVATE)

    fun loadCached(): RemoteSkills? = prefs.getString("raw", null)?.let { RemoteSkillsParser.parse(it).getOrNull() }

    suspend fun fetch(url: String): Result<RemoteSkills> = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (!clean.startsWith("https://")) return@withContext Result.failure(IllegalArgumentException("Use uma URL HTTPS para skills remotas."))
        try {
            val conn = (URL(clean).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 10_000; readTimeout = 12_000
                setRequestProperty("User-Agent", "LOOI-Android/3.0")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) return@withContext Result.failure(IOException("Skills HTTP $code"))
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                if (body.length > 200_000) return@withContext Result.failure(IllegalArgumentException("skills.json grande demais."))
                val parsed = RemoteSkillsParser.parse(body)
                parsed.getOrNull()?.let { prefs.edit().putString("raw", body).putLong("time", System.currentTimeMillis()).apply() }
                parsed
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(IOException("Falha ao buscar skills: ${e.message ?: "sem internet"}"))
        }
    }

    fun clear() = prefs.edit().clear().apply()
}
