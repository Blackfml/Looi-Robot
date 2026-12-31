package com.looi.app.engine

import org.json.JSONArray
import org.json.JSONObject

internal object GeminiLiveProtocol {
    const val ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    fun buildSetup(
        model: String,
        systemPrompt: String,
        voiceName: String,
        handle: String?,
        functionDeclarations: JSONArray
    ): JSONObject {
        val generationConfig = JSONObject().apply {
            put("responseModalities", JSONArray().put("AUDIO"))
            put("speechConfig", JSONObject().apply {
                put("languageCode", "pt-BR")
                put("voiceConfig", JSONObject().apply {
                    put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName.trim().ifBlank { "Charon" }))
                })
            })
            if (model.contains("4-live")) put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
        }
        val resumption = JSONObject().apply {
            if (!handle.isNullOrBlank()) put("handle", handle)
        }
        val setup = JSONObject().apply {
            put("model", "models/$model")
            put("generationConfig", generationConfig)
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("tools", JSONArray().put(JSONObject().put("functionDeclarations", functionDeclarations)))
            put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
            put("sessionResumption", resumption)
            put("inputAudioTranscription", JSONObject())
            put("outputAudioTranscription", JSONObject())
        }
        return JSONObject().put("setup", setup)
    }

    fun buildUserTextMessage(text: String): JSONObject =
        JSONObject().put("realtimeInput", JSONObject().put("text", text))
}
