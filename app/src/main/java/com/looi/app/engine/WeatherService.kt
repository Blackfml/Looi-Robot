package com.looi.app.engine

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class WeatherDay(
    val date: String,
    val maxC: Int,
    val minC: Int,
    val rainProb: Int,
    val code: Int,
    val description: String
)

data class WeatherInfo(
    val city: String,
    val tempC: Int,
    val feelsLikeC: Int,
    val description: String,
    val humidity: Int,
    val windKmh: Int,
    val code: Int,
    val isDay: Boolean = true,
    val days: List<WeatherDay> = emptyList()
) {
    fun spoken(): String {
        val sb = StringBuilder()
        sb.append("Em ").append(city).append(", faz ").append(tempC)
        sb.append(if (tempC == 1 || tempC == -1) " grau Celsius" else " graus Celsius")
        sb.append(", ").append(description).append(".")
        if (kotlin.math.abs(feelsLikeC - tempC) >= 2) {
            sb.append(" Sensação térmica de ").append(feelsLikeC).append(" graus.")
        }
        if (code in 51..67 || code in 80..82 || code in 95..99) {
            sb.append(" Melhor levar um guarda-chuva.")
        }
        return sb.toString()
    }

    fun detailedSpoken(): String {
        val base = spoken()
        val today = days.firstOrNull() ?: return base
        val extra = StringBuilder(base)
        extra.append(" Hoje a máxima é de ").append(today.maxC).append(" graus e a mínima de ")
            .append(today.minC).append(" graus.")
        if (today.rainProb >= 40) extra.append(" Há ").append(today.rainProb).append(" por cento de chance de chuva.")
        val tomorrow = days.getOrNull(1)
        if (tomorrow != null) {
            extra.append(" Amanhã: ").append(tomorrow.description).append(", entre ")
                .append(tomorrow.minC).append(" e ").append(tomorrow.maxC).append(" graus.")
        }
        return extra.toString()
    }
}

fun describeWmo(code: Int): String = when (code) {
    0 -> "céu limpo"
    1 -> "quase limpo"
    2 -> "parcialmente nublado"
    3 -> "nublado"
    45, 48 -> "com névoa"
    51, 53, 55 -> "garoa fraca"
    56, 57 -> "garoa congelante"
    61 -> "chuva fraca"
    63 -> "chuva moderada"
    65 -> "chuva forte"
    66, 67 -> "chuva congelante"
    71, 73, 75 -> "neve"
    77 -> "grãos de neve"
    80, 81, 82 -> "pancadas de chuva"
    85, 86 -> "pancadas de neve"
    95 -> "trovoada"
    96, 99 -> "trovoada com granizo"
    else -> "tempo variável"
}

class WeatherService(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("looi_weather", Context.MODE_PRIVATE)

    suspend fun cityFromLocation(): Pair<String?, String> = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext null to "Permita o acesso à localização aproximada para eu descobrir sua cidade."
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null to "Serviço de localização indisponível neste aparelho."
        val location = try {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { provider ->
                    runCatching { if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null }.getOrNull()
                }
                .filter { System.currentTimeMillis() - it.time < 24 * 60 * 60 * 1000L }
                .maxByOrNull { it.time }
        } catch (_: SecurityException) {
            null
        } ?: return@withContext null to "Não consegui obter uma localização recente. Ative o GPS/rede e tente de novo, ou digite a cidade."
        val city = try {
            @Suppress("DEPRECATION")
            val addresses = Geocoder(appContext, Locale("pt", "BR")).getFromLocation(location.latitude, location.longitude, 1).orEmpty()
            val a = addresses.firstOrNull()
            val locality = a?.locality ?: a?.subAdminArea ?: a?.adminArea
            val uf = a?.adminArea?.takeIf { it.length == 2 }
            if (locality.isNullOrBlank()) null else if (uf != null) "$locality, $uf" else locality
        } catch (_: Exception) {
            null
        }
        if (city.isNullOrBlank()) null to "Não consegui descobrir o nome da cidade. Digite manualmente."
        else city to "Cidade detectada: $city"
    }

    suspend fun get(cityName: String, force: Boolean = false): WeatherInfo = withContext(Dispatchers.IO) {
        val city = cityName.trim()
        if (city.isEmpty()) throw IOException("Cidade não configurada.")
        if (!force) {
            loadCached(city)?.let { return@withContext it }
        }
        val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(city, "UTF-8") + "&count=1&language=pt&format=json"
        val geo = JSONObject(httpGet(geoUrl))
        val results = geo.optJSONArray("results")
        if (results == null || results.length() == 0) {
            throw IOException("Não encontrei a cidade \"$city\".")
        }
        val place = results.optJSONObject(0) ?: throw IOException("Não encontrei a cidade \"$city\".")
        val lat = place.optDouble("latitude", Double.NaN)
        val lon = place.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) throw IOException("Cidade sem coordenadas.")
        val resolvedName = place.optString("name", city).ifBlank { city }
        val admin = place.optString("admin1", "")
        val displayCity = if (admin.isNotBlank() && !admin.equals(resolvedName, ignoreCase = true)) {
            "$resolvedName, $admin"
        } else resolvedName

        val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=" +
            String.format(Locale.US, "%.4f", lat) + "&longitude=" + String.format(Locale.US, "%.4f", lon) +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
        val forecast = JSONObject(httpGet(forecastUrl))
        val current = forecast.optJSONObject("current") ?: throw IOException("Resposta do clima sem dados atuais.")
        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (temp.isNaN()) throw IOException("Temperatura indisponível.")
        val feels = current.optDouble("apparent_temperature", temp)
        val code = current.optInt("weather_code", -1)
        val humidity = current.optDouble("relative_humidity_2m", 0.0).toInt()
        val wind = current.optDouble("wind_speed_10m", 0.0).toInt()
        val info = WeatherInfo(
            city = displayCity,
            tempC = Math.round(temp).toInt(),
            feelsLikeC = Math.round(if (feels.isNaN()) temp else feels).toInt(),
            description = describe(code),
            humidity = humidity,
            windKmh = wind,
            code = code
        )
        saveCache(info)
        info
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LOOI-Android/2.3")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Clima HTTP $code")
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun describe(code: Int): String = when (code) {
        0 -> "céu limpo"
        1 -> "quase limpo"
        2 -> "parcialmente nublado"
        3 -> "nublado"
        45, 48 -> "com névoa"
        51, 53, 55 -> "garoa fraca"
        56, 57 -> "garoa congelante"
        61 -> "chuva fraca"
        63 -> "chuva moderada"
        65 -> "chuva forte"
        66, 67 -> "chuva congelante"
        71, 73, 75 -> "neve"
        77 -> "grãos de neve"
        80, 81, 82 -> "pancadas de chuva"
        85, 86 -> "pancadas de neve"
        95 -> "trovoada"
        96, 99 -> "trovoada com granizo"
        else -> "tempo variável"
    }

    private fun saveCache(info: WeatherInfo) {
        try {
            prefs.edit().putString(KEY_CACHE, JSONObject().apply {
                put("time", System.currentTimeMillis())
                put("city", info.city)
                put("temp", info.tempC)
                put("feels", info.feelsLikeC)
                put("desc", info.description)
                put("humidity", info.humidity)
                put("wind", info.windKmh)
                put("code", info.code)
            }.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun cached(cityName: String): WeatherInfo? = loadCached(cityName.trim())

    private fun loadCached(city: String): WeatherInfo? {
        return try {
            val raw = prefs.getString(KEY_CACHE, null) ?: return null
            val o = JSONObject(raw)
            val age = System.currentTimeMillis() - o.optLong("time", 0L)
            if (age !in 0..CACHE_MS) return null
            val cachedCity = o.optString("city", "")
            if (!cachedCity.equals(city, ignoreCase = true) &&
                !cachedCity.lowercase(Locale.ROOT).startsWith(city.lowercase(Locale.ROOT) + ",")
            ) return null
            WeatherInfo(
                city = cachedCity,
                tempC = o.optInt("temp", 0),
                feelsLikeC = o.optInt("feels", 0),
                description = o.optString("desc", "tempo variável"),
                humidity = o.optInt("humidity", 0),
                windKmh = o.optInt("wind", 0),
                code = o.optInt("code", -1)
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val KEY_CACHE = "weather_cache"
        private const val CACHE_MS = 30 * 60_000L
    }
}
