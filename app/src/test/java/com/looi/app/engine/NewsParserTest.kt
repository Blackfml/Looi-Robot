package com.looi.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsParserTest {
    @Test fun decodesCommonEntities() {
        assertEquals("A & B \"c\" 'd' <e> f", NewsParser.decodeEntities("A &amp; B &quot;c&quot; &#39;d&#39; &lt;e&gt; f"))
    }

    @Test fun decodesNumericAndHexEntities() {
        assertEquals("Olá — mundo", NewsParser.decodeEntities("Ol&#225; &#x2014; mundo"))
    }

    @Test fun keepsUnknownEntityAndCollapsesSpaces() {
        assertEquals("A &foo; B", NewsParser.decodeEntities("  A   &foo;   B  "))
    }

    @Test fun cleansGoogleNewsSuffix() {
        val (title, source) = NewsParser.cleanTitle("Nova vacina chega ao Brasil - G1", "G1")
        assertEquals("Nova vacina chega ao Brasil", title)
        assertEquals("G1", source)
    }

    @Test fun cleanTitleDoesNotStripWithoutMatchingSource() {
        val (title, source) = NewsParser.cleanTitle("Ciência - Tecnologia e Saúde", "G1")
        assertEquals("Ciência - Tecnologia e Saúde", title)
        assertEquals("G1", source)
    }

    @Test fun lightFilterRemovesHeavyNews() {
        val items = listOf(
            NewsItem("Acidente na rodovia deixa feridos", "G1"),
            NewsItem("Festival de música reúne famílias", "G1"),
            NewsItem("Nova exposição de arte abre no museu", "Folha")
        )
        val light = NewsParser.lightFilter(items)
        assertEquals(2, light.size)
        assertTrue(light.none { it.title.contains("Acidente") })
    }

    @Test fun lightFilterFallsBackToFirstIfAllHeavy() {
        val items = listOf(NewsItem("Crime e violência", "G1"), NewsItem("Guerra continua", "Folha"))
        val light = NewsParser.lightFilter(items)
        assertEquals(1, light.size)
        assertEquals("Crime e violência", light.first().title)
    }

    @Test fun lightFilterEmptyList() {
        assertTrue(NewsParser.lightFilter(emptyList()).isEmpty())
    }
}
