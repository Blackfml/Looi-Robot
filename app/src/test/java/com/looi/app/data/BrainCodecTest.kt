package com.looi.app.data

import com.looi.app.model.AgendaItem
import com.looi.app.model.ChatMessage
import com.looi.app.model.FactCategory
import com.looi.app.model.MemoryFact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainCodecTest {
    @Test fun factsRoundTripKeepsFieldsAndSanitizesCategory() {
        val facts = listOf(
            MemoryFact(3, "gosta de café", FactCategory.COMIDA, 1234L, "manual"),
            MemoryFact(7, "tem um gato", "INVALIDA", 5678L, "auto")
        )
        val decoded = BrainCodec.parseFacts(BrainCodec.encodeFacts(facts))
        assertEquals(2, decoded.size)
        assertEquals(facts[0], decoded[0])
        assertEquals(FactCategory.OUTRO, decoded[1].category)
        assertEquals("tem um gato", decoded[1].text)
    }

    @Test fun malformedFactsReturnEmpty() {
        assertTrue(BrainCodec.parseFacts("não é json").isEmpty())
        assertTrue(BrainCodec.parseFacts(null).isEmpty())
        assertTrue(BrainCodec.parseFacts("""[{"text":"   "}]""").isEmpty())
    }

    @Test fun legacyMemoriesBecomeManualFactsWithOrderedTimestamps() {
        val facts = BrainCodec.legacyMemoriesToFacts("""["  primeiro ","","segundo"]""", now = 10_000L)
        assertEquals(2, facts.size)
        assertEquals("primeiro", facts[0].text)
        assertEquals("manual", facts[0].source)
        assertEquals(FactCategory.OUTRO, facts[0].category)
        assertEquals(8_000L, facts[0].createdAt)
        assertEquals(9_000L, facts[1].createdAt)
    }

    @Test fun conversationRoundTripAndLimit() {
        val messages = (1L..450L).map { ChatMessage(it, it % 2L == 0L, "msg $it", it * 10L) }
        val decoded = BrainCodec.parseConversation(BrainCodec.encodeConversation(messages))
        assertEquals(BrainCodec.MAX_STORED_MESSAGES, decoded.size)
        assertEquals(51L, decoded.first().id)
        assertEquals(450L, decoded.last().id)
        assertEquals("msg 450", decoded.last().text)
    }

    @Test fun agendaAcceptsLegacyStringsAndObjects() {
        val raw = """["comprar pão", {"id": 9, "text": " consulta "}, {"text": ""}, 123]"""
        val decoded = BrainCodec.parseAgenda(raw)
        assertEquals(listOf(AgendaItem(1, "comprar pão"), AgendaItem(9, "consulta")), decoded)

        val roundTrip = BrainCodec.parseAgenda(BrainCodec.encodeAgenda(decoded))
        assertEquals(decoded, roundTrip)
    }
}
