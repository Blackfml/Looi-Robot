package com.looi.app.data

import android.content.Context
import android.content.SharedPreferences
import com.looi.app.model.EconomyMode
import com.looi.app.model.LooiSettings
import com.looi.app.model.UsageInfo
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

data class ThoughtState(
    val day: String = "",
    val count: Int = 0,
    val lastAtWall: Long = 0L
)

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("looi_settings", Context.MODE_PRIVATE)

    fun load(): LooiSettings = LooiSettings(
        apiKey = prefs.getString(KEY_API, "") ?: "",
        userName = prefs.getString(KEY_NAME, "") ?: "",
        charonVoice = prefs.getBoolean(KEY_CHARON, true),
        aiEnabled = prefs.getBoolean(KEY_AI, true),
        proactivity = prefs.getBoolean(KEY_PROACTIVE, true),
        economy = EconomyMode.fromName(prefs.getString(KEY_ECONOMY, null)),
        textModel = prefs.getString(KEY_TEXT_MODEL, LooiSettings.MODEL_FAST)
            ?: LooiSettings.MODEL_FAST,
        neverGoogleVoice = prefs.getBoolean(KEY_NEVER_GOOGLE, true),
        keepScreenOn = prefs.getBoolean(KEY_KEEP_ON, true),
        city = prefs.getString(KEY_CITY, "") ?: ""
    )

    fun save(settings: LooiSettings) {
        prefs.edit()
            .putString(KEY_API, settings.apiKey.trim())
            .putString(KEY_NAME, settings.userName.trim())
            .putBoolean(KEY_CHARON, settings.charonVoice)
            .putBoolean(KEY_AI, settings.aiEnabled)
            .putBoolean(KEY_PROACTIVE, settings.proactivity)
            .putString(KEY_ECONOMY, settings.economy.name)
            .putString(KEY_TEXT_MODEL, settings.textModel)
            .putBoolean(KEY_NEVER_GOOGLE, settings.neverGoogleVoice)
            .putBoolean(KEY_KEEP_ON, settings.keepScreenOn)
            .putString(KEY_CITY, settings.city.trim())
            .apply()
    }

    fun loadUsageToday(): UsageInfo {
        val today = todayKey()
        val date = prefs.getString(KEY_USAGE_DATE, "") ?: ""
        if (date != today) return UsageInfo(date = today)
        return UsageInfo(
            date = today,
            calls = prefs.getInt(KEY_CALLS, 0),
            tokensIn = prefs.getInt(KEY_TOKENS_IN, 0),
            tokensOut = prefs.getInt(KEY_TOKENS_OUT, 0),
            ttsCalls = prefs.getInt(KEY_TTS_CALLS, 0),
            ttsTokensIn = prefs.getInt(KEY_TTS_TOKENS_IN, 0),
            ttsTokensOut = prefs.getInt(KEY_TTS_TOKENS_OUT, 0)
        )
    }

    fun saveUsage(usage: UsageInfo) {
        prefs.edit()
            .putString(KEY_USAGE_DATE, usage.date)
            .putInt(KEY_CALLS, usage.calls)
            .putInt(KEY_TOKENS_IN, usage.tokensIn)
            .putInt(KEY_TOKENS_OUT, usage.tokensOut)
            .putInt(KEY_TTS_CALLS, usage.ttsCalls)
            .putInt(KEY_TTS_TOKENS_IN, usage.ttsTokensIn)
            .putInt(KEY_TTS_TOKENS_OUT, usage.ttsTokensOut)
            .apply()
    }

    fun resetUsageToday() {
        val today = todayKey()
        prefs.edit()
            .putString(KEY_USAGE_DATE, today)
            .putInt(KEY_CALLS, 0)
            .putInt(KEY_TOKENS_IN, 0)
            .putInt(KEY_TOKENS_OUT, 0)
            .putInt(KEY_TTS_CALLS, 0)
            .putInt(KEY_TTS_TOKENS_IN, 0)
            .putInt(KEY_TTS_TOKENS_OUT, 0)
            .apply()
    }

    fun loadThoughtState(): ThoughtState = ThoughtState(
        day = prefs.getString(KEY_THOUGHT_DAY, "") ?: "",
        count = prefs.getInt(KEY_THOUGHT_COUNT, 0),
        lastAtWall = prefs.getLong(KEY_THOUGHT_LAST, 0L)
    )

    fun saveThoughtState(day: String, count: Int, lastAtWall: Long) {
        prefs.edit()
            .putString(KEY_THOUGHT_DAY, day)
            .putInt(KEY_THOUGHT_COUNT, count)
            .putLong(KEY_THOUGHT_LAST, lastAtWall)
            .apply()
    }

    fun todayKey(): String = try {
        LocalDate.now().toString()
    } catch (_: Exception) {
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        } catch (_: Exception) {
            "1970-01-01"
        }
    }

    companion object {
        private const val KEY_API = "api_key"
        private const val KEY_NAME = "user_name"
        private const val KEY_CHARON = "charon_voice"
        private const val KEY_AI = "ai_enabled"
        private const val KEY_PROACTIVE = "proactivity"
        private const val KEY_ECONOMY = "economy_mode"
        private const val KEY_TEXT_MODEL = "text_model"
        private const val KEY_NEVER_GOOGLE = "never_google_voice"
        private const val KEY_KEEP_ON = "keep_screen_on"
        private const val KEY_CITY = "city"
        private const val KEY_USAGE_DATE = "usage_date"
        private const val KEY_CALLS = "usage_calls"
        private const val KEY_TOKENS_IN = "usage_tokens_in"
        private const val KEY_TOKENS_OUT = "usage_tokens_out"
        private const val KEY_TTS_CALLS = "usage_tts_calls"
        private const val KEY_TTS_TOKENS_IN = "usage_tts_tokens_in"
        private const val KEY_TTS_TOKENS_OUT = "usage_tts_tokens_out"
        private const val KEY_THOUGHT_DAY = "thought_day"
        private const val KEY_THOUGHT_COUNT = "thought_count"
        private const val KEY_THOUGHT_LAST = "thought_last_wall"
    }
}
