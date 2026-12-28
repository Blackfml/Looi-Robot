package com.looi.app.engine

import com.looi.app.model.FactCategory
import com.looi.app.model.FactDraft
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import com.looi.app.model.LooiSettings
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AiTurn(val fromUser: Boolean, val text: String)

data class AiResult(
    val reply: String,
    val mood: LooiMood?,
    val behavior: LooiBehavior?,
    val facts: List<FactDraft>,
    val tokensIn: Int,
    val tokensOut: Int
)

data class AiAudio(val pcm: ByteArray, val sampleRate: Int)

class GeminiException(message: String, val code: Int = 0) : IOException(message)

object GeminiClient {

    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"
    private val textModels = listOf(LooiSettings.MODEL_FAST, LooiSettings.MODEL_DEEP)
    private val ttsModels = listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts")
    private const val VOICE = "Charon"
    private const val TTS_STYLE = "cheerful, friendly and playful"
    private const val MAX_TTS_CHARS = 420

    private class HttpResult(val code: Int, val body: String, val retryAfterMs: Long? = null)

    private fun request(url: String, apiKey: String, method: String, body: String?, readTimeoutMs: Int): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("x-goog-api-key", apiKey)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val retryAfter = parseRetryAfter(conn.getHeaderField("Retry-After"))
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return HttpResult(code, text, retryAfter)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseRetryAfter(value: String?): Long? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val seconds = raw.toLongOrNull() ?: return null
        return (seconds * 1000L).coerceIn(1000L, 30_000L)
    }

    private fun extractError(code: Int, body: String): String {
        val message = try {
            JSONObject(body).optJSONObject("error")?.optString("message", "") ?: ""
        } catch (_: Exception) {
            ""
        }
        val short = message.lineSequence().firstOrNull()?.take(160)?.trim().orEmpty()
        return when (code) {
            400 -> "Requisição recusada pelo Gemini (HTTP 400)" + if (short.isNotEmpty()) ": $short" else "."
            401, 403 -> "Chave inválida ou sem permissão (HTTP $code). Confira a chave no Google AI Studio."
            404 -> "Modelo não disponível para esta chave (HTTP 404)."
            429 -> "Limite de uso do Gemini atingido (HTTP 429). Tente novamente em instantes."
            else -> "Erro do Gemini (HTTP $code)" + if (short.isNotEmpty()) ": $short" else ""
        }
    }

    private suspend fun postWithFallback(
        models: List<String>,
        apiKey: String,
        payload: (String) -> JSONObject,
        readTimeoutMs: Int,
        continueOn400: Boolean = false
    ): JSONObject {
        var lastError: GeminiException? = null
        for (model in models) {
            val url = "$BASE/$model:generateContent"
            val body = payload(model).toString()
            var attempt = 0
            while (attempt < 3) {
                attempt++
                val result = try {
                    request(url, apiKey, "POST", body, readTimeoutMs)
                } catch (e: IOException) {
                    if (attempt < 3) {
                        delay(1200L * attempt)
                        continue
                    }
                    throw GeminiException("Falha de conexão com o Gemini: ${e.message ?: "sem internet"}", 0)
                }
                if (result.code in 200..299) {
                    return try {
                        JSONObject(result.body)
                    } catch (_: Exception) {
                        throw GeminiException("Resposta inesperada do Gemini.", result.code)
                    }
                }
                when (result.code) {
                    500, 503 -> {
                        if (attempt < 3) {
                            delay(1200L * attempt)
                            continue
                        }
                        lastError = GeminiException(extractError(result.code, result.body), result.code)
                    }
                    429 -> {
                        if (attempt < 3) {
                            delay(result.retryAfterMs ?: if (attempt == 1) 3000L else 6000L)
                            continue
                        }
                        lastError = GeminiException(extractError(result.code, result.body), 429)
                    }
                    404 -> lastError = GeminiException(extractError(result.code, result.body), 404)
                    400 -> {
                        val err = GeminiException(extractError(result.code, result.body), 400)
                        if (continueOn400) {
                            lastError = err
                        } else {
                            throw err
                        }
                    }
                    else -> throw GeminiException(extractError(result.code, result.body), result.code)
                }
                break
            }
        }
        throw lastError ?: GeminiException("Nenhum modelo do Gemini disponível para esta chave.", 404)
    }

    private fun thinkingConfig(model: String): JSONObject? = when {
        model.contains("2.5") -> JSONObject().put("thinkingBudget", 0)
        model.contains("3.5-flash-lite") -> JSONObject().put("thinkingLevel", "MINIMAL")
        model.contains("3.8-flash") -> JSONObject().put("thinkingLevel", "LOW")
        else -> null
    }

    fun testKey(apiKey: String): String? {
        val key = apiKey.trim()
        if (key.isEmpty()) return "Cole sua chave da API Gemini primeiro."
        var lastError: String? = null
        for (model in textModels) {
            val payload = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", "Responda apenas: ok")))
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0f)
                    put("maxOutputTokens", 8)
                    put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
                })
            }.toString()
            try {
                val result = request("$BASE/$model:generateContent", key, "POST", payload, 30_000)
                when {
                    result.code in 200..299 -> return null
                    result.code == 404 -> {
                        lastError = extractError(result.code, result.body)
                        continue
                    }
                    result.code == 429 -> return "A chave é válida, mas o limite de uso foi atingido agora (HTTP 429)."
                    else -> return extractError(result.code, result.body)
                }
            } catch (e: Exception) {
                return "Falha de conexão: ${e.message ?: "sem internet"}"
            }
        }
        return lastError ?: "Não foi possível validar a chave agora."
    }

    suspend fun chat(
        apiKey: String,
        turns: List<AiTurn>,
        systemPrompt: String,
        maxOutputTokens: Int,
        temperature: Float = 0.9f,
        preferredModel: String? = null
    ): AiResult {
        val models = (listOfNotNull(preferredModel) + textModels).distinct()
        val payload: (String) -> JSONObject = { model ->
            JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                put("contents", JSONArray().apply {
                    turns.forEach { t ->
                        put(JSONObject().apply {
                            put("role", if (t.fromUser) "user" else "model")
                            put("parts", JSONArray().put(JSONObject().put("text", t.text)))
                        })
                    }
                })
                put("generationConfig", JSONObject().apply {
                    put("temperature", temperature)
                    put("maxOutputTokens", maxOutputTokens)
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema())
                    thinkingConfig(model)?.let { put("thinkingConfig", it) }
                })
            }
        }
        val response = postWithFallback(models, apiKey, payload, 45_000)
        val candidate = response.optJSONArray("candidates")?.optJSONObject(0)
        val parts = candidate?.optJSONObject("content")?.optJSONArray("parts")
        val raw = buildString {
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val t = parts.optJSONObject(i)?.optString("text", "") ?: ""
                    append(t)
                }
            }
        }.trim()
        if (raw.isEmpty()) throw GeminiException("O Gemini não retornou texto.")

        val usage = response.optJSONObject("usageMetadata")
        val tokensIn = usage?.optInt("promptTokenCount", 0) ?: 0
        val tokensOut = usage?.optInt("candidatesTokenCount", 0) ?: 0

        val json = try {
            JSONObject(stripFences(raw))
        } catch (_: Exception) {
            val loose = extractReplyLoose(raw)
            if (loose.isNotEmpty()) {
                return AiResult(loose, null, null, emptyList(), tokensIn, tokensOut)
            }
            val cleaned = raw.replace(Regex("[{}\\[\\]\"]"), " ").replace(Regex("\\s+"), " ").trim()
            return AiResult(cleaned.take(600).ifBlank { "Hum... me perdi nos pensamentos. Pode repetir?" }, null, null, emptyList(), tokensIn, tokensOut)
        }
        val reply = json.optString("reply", "").trim()
        if (reply.isEmpty()) throw GeminiException("O Gemini não retornou resposta.")
        val mood = LooiMood.entries.firstOrNull { it.name == json.optString("mood", "").uppercase() }
        val behavior = LooiBehavior.entries.firstOrNull { it.name == json.optString("behavior", "").uppercase() }
        val facts = mutableListOf<FactDraft>()
        val arr = json.optJSONArray("memories")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val text = o.optString("text", "").trim().take(160)
                if (text.length < 3) continue
                val cat = o.optString("category", FactCategory.OUTRO)
                    .let { if (it in FactCategory.all) it else FactCategory.OUTRO }
                facts.add(FactDraft(text, cat, "ai"))
            }
        }
        return AiResult(reply, mood, behavior, facts.distinctBy { Brain.normalizeText(it.text) }.take(4), tokensIn, tokensOut)
    }

    suspend fun speak(apiKey: String, text: String, style: String = TTS_STYLE): AiAudio {
        val clean = text.trim().replace(Regex("\\s+"), " ").take(MAX_TTS_CHARS)
        if (clean.isEmpty()) throw GeminiException("Texto vazio para a voz.")
        val safeStyle = style.trim().ifBlank { TTS_STYLE }
        val payload: (String) -> JSONObject = { _ ->
            JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().apply {
                        put("text", clean)
                        put("speech_metadata", JSONObject().put("style", safeStyle))
                    }))
                }))
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put("speechConfig", JSONObject().apply {
                        put("languageCode", "pt-BR")
                        put("voiceConfig", JSONObject().put("voice", VOICE))
                    })
                })
            }
        }
        val response = postWithFallback(ttsModels, apiKey, payload, 60_000, continueOn400 = true)
        val parts = response.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
        var mime = ""
        var data = ""
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                val d = inline.optString("data", "")
                if (d.isNotEmpty()) {
                    data = d
                    mime = inline.optString("mimeType", "")
                    break
                }
            }
        }
        if (data.isEmpty()) throw GeminiException("A voz do Charon não retornou áudio.")
        val raw = android.util.Base64.decode(data, android.util.Base64.DEFAULT)
        val pcm = stripWavIfNeeded(raw)
        if (pcm.isEmpty()) throw GeminiException("Áudio vazio recebido.")
        val rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24_000
        return AiAudio(pcm, rate)
    }

    private fun stripWavIfNeeded(bytes: ByteArray): ByteArray {
        if (bytes.size <= 44) return bytes
        val isRiff = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
        if (!isRiff) return bytes
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = (bytes[pos + 4].toInt() and 0xFF) or
                ((bytes[pos + 5].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 6].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 7].toInt() and 0xFF) shl 24)
            if (id == "data") {
                val start = pos + 8
                if (start >= bytes.size) return ByteArray(0)
                val end = if (size > 0 && start + size <= bytes.size) start + size else bytes.size
                return bytes.copyOfRange(start, end)
            }
            if (size < 0) break
            pos += 8 + size + (size and 1)
        }
        return bytes.copyOfRange(44, bytes.size)
    }

    private fun extractReplyLoose(raw: String): String {
        val m = Regex("\"reply\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)").find(raw) ?: return ""
        return m.groupValues[1]
            .replace("\\n", " ")
            .replace("\\t", " ")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .trim()
            .take(600)
    }

    private fun stripFences(raw: String): String {
        val t = raw.trim()
        if (!t.startsWith("```")) return t
        val firstNl = t.indexOf('\n')
        if (firstNl < 0) return t
        val inner = t.substring(firstNl + 1)
        val end = inner.lastIndexOf("```")
        return (if (end >= 0) inner.substring(0, end) else inner).trim()
    }

    private fun responseSchema(): JSONObject {
        fun enumProp(values: List<String>) = JSONObject().apply {
            put("type", "STRING")
            put("enum", JSONArray(values))
        }
        val behaviorNames = LooiBehavior.entries.map { it.name } + "NENHUM"
        return JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("reply", JSONObject().apply { put("type", "STRING") })
                put("mood", enumProp(LooiMood.entries.map { it.name }))
                put("behavior", enumProp(behaviorNames))
                put("memories", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("text", JSONObject().apply { put("type", "STRING") })
                            put("category", enumProp(FactCategory.all))
                        })
                        put("required", JSONArray().put("text").put("category"))
                    })
                })
            })
            put("required", JSONArray().put("reply").put("mood"))
            put("propertyOrdering", JSONArray().put("reply").put("mood").put("behavior").put("memories"))
        }
    }
}
