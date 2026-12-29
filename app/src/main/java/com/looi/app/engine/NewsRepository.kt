package com.looi.app.engine

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

data class NewsItem(val title: String, val source: String, val link: String = "", val publishedAt: String = "")

enum class NewsScope { BRASIL, CIDADE, TEMA }

object NewsParser {
    fun decodeEntities(s: String): String {
        var out = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        out = Regex("&#(x?)([0-9a-fA-F]+);").replace(out) { m ->
            try {
                val code = if (m.groupValues[1].isNotEmpty()) m.groupValues[2].toInt(16) else m.groupValues[2].toInt()
                String(Character.toChars(code))
            } catch (_: Exception) { m.value }
        }
        return out.replace(Regex("\\s+"), " ").trim()
    }

    fun cleanTitle(rawTitle: String, rawSource: String = ""): Pair<String, String> {
        val title = decodeEntities(rawTitle).trim()
        val source = decodeEntities(rawSource).trim()
        val idx = title.lastIndexOf(" - ")
        if (idx > 8 && idx < title.length - 4) {
            val suffix = title.substring(idx + 3).trim()
            val prefix = title.substring(0, idx).trim()
            if (prefix.length >= 8 && suffix.length in 2..60 && (source.isBlank() || suffix.equals(source, true))) {
                return prefix to suffix
            }
        }
        return title to source
    }

    fun parseRss(xml: String): List<NewsItem> {
        val out = ArrayList<NewsItem>()
        try {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            try { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false) } catch (_: Exception) {}
            parser.setInput(StringReader(xml))
            var inItem = false
            var tag = ""
            var title = StringBuilder()
            var source = StringBuilder()
            var link = ""
            var pub = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name?.lowercase(Locale.ROOT).orEmpty()
                        if (name == "item" || name == "entry") {
                            inItem = true; tag = ""
                            title = StringBuilder(); source = StringBuilder(); link = ""; pub = StringBuilder()
                        } else if (inItem) {
                            tag = name
                            if (name == "link") parser.getAttributeValue(null, "href")?.let { if (it.startsWith("http")) link = it }
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inItem) {
                        when (tag) {
                            "title" -> title.append(parser.text.orEmpty())
                            "source" -> source.append(parser.text.orEmpty())
                            "link" -> if (link.isBlank()) link = parser.text.orEmpty().trim()
                            "pubdate", "published", "updated" -> pub.append(parser.text.orEmpty())
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name?.lowercase(Locale.ROOT).orEmpty()
                        if ((name == "item" || name == "entry") && inItem) {
                            val (clean, src) = cleanTitle(title.toString(), source.toString())
                            if (clean.isNotBlank()) {
                                out.add(NewsItem(clean, src.ifBlank { "Google News" }, link.trim(), pub.toString().trim()))
                            }
                            inItem = false
                            tag = ""
                        } else if (inItem && name == tag) {
                            tag = ""
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
        }
        return out
    }

    private val heavyWords = listOf(
        "morte", "morto", "morre", "assassin", "homicid", "acidente", "violencia", "violência", "guerra", "crime",
        "preso", "tiroteio", "feminicid", "corrupcao", "corrupção", "escandalo", "escândalo", "tragedia", "tragédia",
        "ataque", "explosao", "explosão", "ferido", "desastre", "enchente", "incendio", "incêndio", "assalto",
        "roubo", "estupro", "abuso", "catastrofe", "catástrofe", "pandemia"
    )

    fun lightFilter(items: List<NewsItem>): List<NewsItem> {
        if (items.isEmpty()) return items
        val normalized = items.map { norm(it.title) }
        val light = items.filterIndexed { i, _ -> heavyWords.none { normalized[i].contains(norm(it)) } }
        return light.ifEmpty { items.take(1) }
    }

    private fun norm(s: String) = s.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}

class NewsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("looi_news", Context.MODE_PRIVATE)

    suspend fun headlines(
        scope: NewsScope,
        city: String = "",
        topic: String = "",
        lightOnly: Boolean = true,
        force: Boolean = false
    ): List<NewsItem> = withContext(Dispatchers.IO) {
        val url = when (scope) {
            NewsScope.BRASIL -> "https://news.google.com/rss?hl=pt-BR&gl=BR&ceid=BR:pt-419"
            NewsScope.TEMA -> {
                val raw = topic.uppercase(Locale.ROOT).trim().ifBlank { "NATION" }
                val allowed = setOf("WORLD", "NATION", "BUSINESS", "TECHNOLOGY", "ENTERTAINMENT", "SPORTS", "SCIENCE", "HEALTH")
                val t = if (raw in allowed) raw else "NATION"
                "https://news.google.com/rss/headlines/section/topic/$t?hl=pt-BR&gl=BR&ceid=BR:pt-419"
            }
            NewsScope.CIDADE -> {
                val c = city.trim()
                if (c.isBlank()) throw IOException("Cidade não configurada para notícias locais.")
                val q = URLEncoder.encode(c, "UTF-8").replace("+", "%20")
                "https://news.google.com/rss/headlines/section/geo/$q?hl=pt-BR&gl=BR&ceid=BR:pt-419"
            }
        }
        val cacheKey = "cache_" + url.hashCode()
        if (!force) loadCache(cacheKey)?.let { return@withContext applyFilter(it, scope, lightOnly) }
        var items = try { fetchAndParse(url) } catch (_: Exception) { emptyList() }
        if (items.isEmpty() && scope == NewsScope.CIDADE) {
            val c = city.trim()
            val q = URLEncoder.encode("$c when:2d", "UTF-8").replace("+", "%20")
            val fallback = "https://news.google.com/rss/search?q=$q&hl=pt-BR&gl=BR&ceid=BR:pt-419"
            items = fetchAndParse(fallback)
        }
        if (items.isEmpty()) throw IOException("Não consegui carregar as notícias agora.")
        saveCache(cacheKey, items.take(8))
        applyFilter(items, scope, lightOnly)
    }

    private fun applyFilter(items: List<NewsItem>, scope: NewsScope, lightOnly: Boolean): List<NewsItem> {
        val sorted = if (scope == NewsScope.CIDADE) items else items
        val base = if (lightOnly) NewsParser.lightFilter(sorted) else sorted
        return base.take(5)
    }

    private fun fetchAndParse(url: String): List<NewsItem> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 12_000; readTimeout = 15_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) LOOI/3.0")
            setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Notícias HTTP $code")
            return NewsParser.parseRss(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun saveCache(key: String, items: List<NewsItem>) {
        try {
            val arr = JSONArray()
            items.forEach { n ->
                arr.put(JSONObject().apply {
                    put("title", n.title); put("source", n.source); put("link", n.link); put("pub", n.publishedAt)
                })
            }
            prefs.edit().putString(key, JSONObject().apply { put("time", System.currentTimeMillis()); put("items", arr) }.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadCache(key: String): List<NewsItem>? {
        return try {
        val raw = prefs.getString(key, null) ?: return null
        val o = JSONObject(raw)
        if (System.currentTimeMillis() - o.optLong("time", 0L) !in 0..CACHE_MS) return null
        val arr = o.optJSONArray("items") ?: return null
        val out = ArrayList<NewsItem>()
        for (i in 0 until arr.length()) {
            val n = arr.optJSONObject(i) ?: continue
            out.add(NewsItem(n.optString("title"), n.optString("source", "Google News"), n.optString("link"), n.optString("pub")))
        }
        out
    } catch (_: Exception) { null }
    }

    companion object { private const val CACHE_MS = 45 * 60_000L }
}
