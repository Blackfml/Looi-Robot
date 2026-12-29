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

class WeatherRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("looi_weather_v3", Context.MODE_PRIVATE)

    suspend fun get(cityInput: String, force: Boolean = false): WeatherInfo = withContext(Dispatchers.IO) {
        val city = cityInput.trim()
        if (city.isEmpty()) throw IOException("Cidade não configurada. Abra Configurações e informe sua cidade.")
        if (!force) loadCache(city)?.let { return@withContext it }
        val (lat, lon, display) = geocode(city)
        val url = "https://api.open-meteo.com/v1/forecast?latitude=" +
            String.format(Locale.US, "%.4f", lat) + "&longitude=" + String.format(Locale.US, "%.4f", lon) +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code" +
            "&timezone=auto&forecast_days=3"
        val forecast = JSONObject(httpGet(url))
        val current = forecast.optJSONObject("current") ?: throw IOException("Resposta do clima sem dados atuais.")
        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (temp.isNaN()) throw IOException("Temperatura indisponível.")
        val code = current.optInt("weather_code", -1)
        val days = ArrayList<WeatherDay>()
        forecast.optJSONObject("daily")?.let { d ->
            val times = d.optJSONArray("time")
            val maxs = d.optJSONArray("temperature_2m_max")
            val mins = d.optJSONArray("temperature_2m_min")
            val rains = d.optJSONArray("precipitation_probability_max")
            val codes = d.optJSONArray("weather_code")
            for (i in 0 until (times?.length() ?: 0)) {
                val dc = codes?.optInt(i, -1) ?: -1
                val rain = rains?.optDouble(i, 0.0)?.takeIf { !it.isNaN() }?.toInt() ?: 0
                days.add(
                    WeatherDay(
                        date = times?.optString(i, "") ?: "",
                        maxC = Math.round(maxs?.optDouble(i, 0.0) ?: 0.0).toInt(),
                        minC = Math.round(mins?.optDouble(i, 0.0) ?: 0.0).toInt(),
                        rainProb = rain, code = dc, description = describeWmo(dc)
                    )
                )
            }
        }
        val info = WeatherInfo(
            city = display,
            tempC = Math.round(temp).toInt(),
            feelsLikeC = Math.round(current.optDouble("apparent_temperature", temp)).toInt(),
            description = describeWmo(code),
            humidity = current.optDouble("relative_humidity_2m", 0.0).toInt(),
            windKmh = current.optDouble("wind_speed_10m", 0.0).toInt(),
            code = code,
            isDay = current.optInt("is_day", 1) != 0,
            days = days
        )
        saveCache(city, info)
        info
    }

    private fun geocode(city: String): Triple<Double, Double, String> {
        val raw = city.trim()
        val parts = raw.split(",", " - ").map { it.trim() }.filter { it.isNotEmpty() }
        val name = parts.firstOrNull() ?: raw
        val stateHint = parts.drop(1).firstOrNull()?.let { normalize(it) }
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" + enc(name) +
            "&count=5&language=pt&format=json&countryCode=BR"
        val results = JSONObject(httpGet(url)).optJSONArray("results")
        if (results == null || results.length() == 0) throw IOException("Não encontrei \"$raw\" no Brasil.")
        var chosen: JSONObject? = null
        if (stateHint != null) {
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val admin = normalize(o.optString("admin1", ""))
                val code = normalize(o.optString("admin1", "")) + " " + normalize(o.optString("country", ""))
                if (admin.contains(stateHint) || stateHint.contains(admin) || code.contains(stateHint)) { chosen = o; break }
            }
        }
        val place = chosen ?: results.optJSONObject(0) ?: throw IOException("Não encontrei \"$raw\" no Brasil.")
        val lat = place.optDouble("latitude", Double.NaN)
        val lon = place.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) throw IOException("Cidade sem coordenadas.")
        val resolved = place.optString("name", name).ifBlank { name }
        val admin = place.optString("admin1", "")
        val display = if (admin.isNotBlank() && !admin.equals(resolved, true)) "$resolved, $admin" else resolved
        return Triple(lat, lon, display)
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 12_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LOOI-Android/3.0")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Clima indisponível agora (HTTP $code).")
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun saveCache(query: String, info: WeatherInfo) {
        try {
            val o = JSONObject().apply {
                put("time", System.currentTimeMillis()); put("city", info.city); put("temp", info.tempC)
                put("feels", info.feelsLikeC); put("desc", info.description); put("humidity", info.humidity)
                put("wind", info.windKmh); put("code", info.code); put("isDay", info.isDay)
                put("days", JSONArray().apply {
                    info.days.forEach { d ->
                        put(JSONObject().apply {
                            put("date", d.date); put("max", d.maxC); put("min", d.minC); put("rain", d.rainProb); put("code", d.code); put("desc", d.description)
                        })
                    }
                })
            }
            prefs.edit().putString("cache_" + key(query), o.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadCache(query: String): WeatherInfo? {
        return try {
        val raw = prefs.getString("cache_" + key(query), null) ?: return null
        val o = JSONObject(raw)
        val age = System.currentTimeMillis() - o.optLong("time", 0L)
        if (age !in 0..CACHE_MS) return null
        val days = ArrayList<WeatherDay>()
        o.optJSONArray("days")?.let { a ->
            for (i in 0 until a.length()) {
                val d = a.optJSONObject(i) ?: continue
                days.add(WeatherDay(d.optString("date"), d.optInt("max"), d.optInt("min"), d.optInt("rain"), d.optInt("code", -1), d.optString("desc", describeWmo(d.optInt("code", -1)))))
            }
        }
        WeatherInfo(
            o.optString("city"), o.optInt("temp"), o.optInt("feels"), o.optString("desc", "tempo variável"),
            o.optInt("humidity"), o.optInt("wind"), o.optInt("code", -1), o.optBoolean("isDay", true), days
        )
    } catch (_: Exception) {
        null
    }
    }

    private fun key(s: String) = enc(normalize(s)).take(80)
    private fun normalize(s: String) = s.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object { private const val CACHE_MS = 30 * 60_000L }
}
