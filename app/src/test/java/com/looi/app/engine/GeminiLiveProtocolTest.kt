package com.looi.app.engine

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveProtocolTest {
    private fun setup(handle: String? = null): JSONObject =
        GeminiLiveProtocol.buildSetup(
            model = "gemini-2.5-flash-native-audio-preview-09-2025",
            systemPrompt = "Você é a LOOI.",
            voiceName = "Charon",
            handle = handle,
            functionDeclarations = JSONArray()
        ).getJSONObject("setup")

    @Test fun setupUsesTopLevelTranscriptions() {
        val setup = setup()
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))
        assertFalse(setup.getJSONObject("generationConfig").has("inputAudioTranscription"))
        assertFalse(setup.getJSONObject("generationConfig").has("outputAudioTranscription"))
        assertTrue(setup.getJSONObject("inputAudioTranscription").isEmpty)
        assertTrue(setup.getJSONObject("outputAudioTranscription").isEmpty)
    }

    @Test fun freshSessionSendsEmptyResumptionWithoutHandlesFlag() {
        val resumption = setup().getJSONObject("sessionResumption")
        assertTrue(resumption.isEmpty)
        assertFalse(resumption.has("handles"))
    }

    @Test fun resumedSessionSendsOnlyTheHandle() {
        val resumption = setup("abc-123").getJSONObject("sessionResumption")
        assertEquals(1, resumption.length())
        assertEquals("abc-123", resumption.getString("handle"))
    }

    @Test fun typedLiveTextUsesRealtimeInput() {
        val msg = GeminiLiveProtocol.buildUserTextMessage("oi LOOI")
        assertEquals("oi LOOI", msg.getJSONObject("realtimeInput").getString("text"))
        assertFalse(msg.has("clientContent"))
    }
}
