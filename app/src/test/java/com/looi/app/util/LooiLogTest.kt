package com.looi.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LooiLogTest {
    @Test fun redactsQueryParametersAndKeyValues() {
        assertEquals(
            "Falha com api_key=*** em /x",
            LooiLog.redact("Falha com api_key=AIzaSyTESTE123 em /x")
        )
        assertEquals(
            "wss://host/ws?key=***&alt=sse",
            LooiLog.redact("wss://host/ws?key=AIzaSyQUERY123&alt=sse")
        )
        assertEquals("token=***; status=ok", LooiLog.redact("token: abc123; status=ok"))
        assertEquals("api_key=***", LooiLog.redact("api_key=\"segredo com espaco\""))
    }

    @Test fun redactsBearerAndAuthorizationHeaders() {
        assertEquals("Authorization=***", LooiLog.redact("Authorization: Bearer ya29.ABCdef-123"))
        assertEquals("Bearer ***", LooiLog.redact("Bearer ya29.ABCdef-123"))
        assertFalse(LooiLog.redact("Authorization: Bearer segredo123").contains("segredo123"))
        assertFalse(LooiLog.redact("Bearer token-sem-vazamento").contains("token-sem-vazamento"))
    }

    @Test fun keepsOrdinaryMessagesUntouched() {
        assertEquals("Nada sensível: 50% de bateria", LooiLog.redact("Nada sensível: 50% de bateria"))
    }
}
