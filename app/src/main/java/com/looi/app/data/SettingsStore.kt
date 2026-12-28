package com.looi.app.data

import android.content.Context
import android.content.SharedPreferences
import com.looi.app.model.EconomyMode
import com.looi.app.model.LooiSettings
import com.looi.app.model.UsageInfo
import java.time.LocalDate

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("looi_settings", Context.MODE_PRIVATE)

    fun load(): LooiSettings = LooiSettings(
        apiKey = prefs.getString(KEY_API, "") ?: "",
        userName = prefs.getString(KEY_NAME, "") ?: "",
        charonVoice = prefs.getBoolean(KEY_CHARON, true),
        aiEnabled = prefs.getBoolean(KEY_AI, true),
        proactivity = prefs.getBoolean(KEY_PROACTIVE, true),
        economy = EconomyMode.fromName(prefs.getString(KEY_ECONOMY, null))
    )

    fun save(settings: LooiSettings) {
        prefs.edit()
            .putString(KEY_API, settings.apiKey.trim())
            .putString(KEY_NAME, settings.userName.trim())
            .putBoolean(KEY_CHARON, settings.charonVoice)
            .putBoolean(KEY_AI, settings.aiEnabled)
            .putBoolean(KEY_PROACTIVE, settings.proactivity)
            .putString(KEY_ECONOMY, settings.economy.name)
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
            tokensOut = prefs.getInt(KEY_TOKENS_OUT, 0)
        )
    }

    fun saveUsage(usage: UsageInfo) {
        prefs.edit()
            .putString(KEY_USAGE_DATE, usage.date)
            .putInt(KEY_CALLS, usage.calls)
            .putInt(KEY_TOKENS_IN, usage.tokensIn)
            .putInt(KEY_TOKENS_OUT, usage.tokensOut)
            .apply()
    }

    fun resetUsageToday() {
        val today = todayKey()
        prefs.edit()
            .putString(KEY_USAGE_DATE, today)
            .putInt(KEY_CALLS, 0)
            .putInt(KEY_TOKENS_IN, 0)
            .putInt(KEY_TOKENS_OUT, 0)
            .apply()
    }

    private fun todayKey(): String = try {
        LocalDate.now().toString()
    } catch (_: Exception) {
        ""
    }

    companion object {
        private const val KEY_API = "api_key"
        private const val KEY_NAME = "user_name"
        private const val KEY_CHARON = "charon_voice"
        private const val KEY_AI = "ai_enabled"
        private const val KEY_PROACTIVE = "proactivity"
        private const val KEY_ECONOMY = "economy_mode"
        private const val KEY_USAGE_DATE = "usage_date"
        private const val KEY_CALLS = "usage_calls"
        private const val KEY_TOKENS_IN = "usage_tokens_in"
        private const val KEY_TOKENS_OUT = "usage_tokens_out"
    }
}
