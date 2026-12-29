package com.looi.app.data

import com.looi.app.model.PcPairing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcPairingStoreTest {
    private val token = "A".repeat(43)
    private val fp = "AB:CD:EF:01"

    @Test fun manualRequiresValidFields() {
        assertTrue(PcPairingStore.manual("PC", "192.168.0.10", 8765, token, fp).isSuccess)
        assertTrue(PcPairingStore.manual("PC", "wss://host", 8765, token, fp).isFailure)
        assertTrue(PcPairingStore.manual("PC", "host com espaço", 8765, token, fp).isFailure)
        assertTrue(PcPairingStore.manual("PC", "host", 0, token, fp).isFailure)
        assertTrue(PcPairingStore.manual("PC", "host", 70000, token, fp).isFailure)
        assertTrue(PcPairingStore.manual("PC", "host", 8765, "curto", fp).isFailure)
        assertTrue(PcPairingStore.manual("PC", "host", 8765, token, "").isFailure)
    }

    @Test fun rejectUntrustedTls() {
        val p = PcPairing(name = "PC", host = "host", port = 8765, tls = false, fingerprint = fp, token = token)
        assertTrue(PcPairingStore.validate(p).isFailure)
    }

    @Test fun parsesValidQr() {
        val raw = """{"v":1,"name":"Desktop","host":"192.168.0.42","port":8765,"tls":true,"fingerprint":"$fp","token":"$token"}"""
        val result = PcPairingStore.parseQr(raw)
        assertTrue(result.isSuccess)
        val p = result.getOrThrow()
        assertEquals("Desktop", p.name)
        assertEquals("192.168.0.42", p.host)
        assertTrue(p.tls)
    }

    @Test fun rejectsWrongVersionOrBrokenJson() {
        assertTrue(PcPairingStore.parseQr("""{"v":2,"host":"h","port":1,"token":"$token","tls":true,"fingerprint":"$fp"}""").isFailure)
        assertTrue(PcPairingStore.parseQr("não é json").isFailure)
        assertTrue(PcPairingStore.parseQr("""{"v":1}""").isFailure)
    }

    @Test fun trimsNameAndDefaultsBlankName() {
        val p = PcPairingStore.manual("   ", " host ", 8765, " $token ", " $fp ").getOrThrow()
        assertEquals("PC", p.name)
        assertEquals("host", p.host)
        assertEquals(token, p.token)
        assertEquals(fp, p.fingerprint)
    }
}
