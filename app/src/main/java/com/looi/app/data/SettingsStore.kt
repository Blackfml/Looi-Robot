package com.looi.app.data

import android.content.Context
import android.content.SharedPreferences
import com.looi.app.model.EconomyMode
import com.looi.app.model.LiveModel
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

    private val prefs: SharedPreferences = SecurePrefs.open(context, "looi_settings_secure").also { secure ->
        SecurePrefs.migrateLegacy(context, "looi_settings", "looi_settings_secure", secure, setOf(KEY_API))
    }

    fun load(): LooiSettings = LooiSettings(
        apiKey = prefs.getString(KEY_API, "") ?: "",
        userName = prefs.getString(KEY_NAME, "") ?: "",
        charonVoice = prefs.getBoolean(KEY_CHARON, true),
        voiceName = prefs.getString(KEY_VOICE_NAME, "Charon") ?: "Charon",
        aiEnabled = prefs.getBoolean(KEY_AI, true),
        proactivity = prefs.getBoolean(KEY_PROACTIVE, true),
        economy = EconomyMode.fromName(prefs.getString(KEY_ECONOMY, null)),
        textModel = prefs.getString(KEY_TEXT_MODEL, LooiSettings.MODEL_FAST)
            ?: LooiSettings.MODEL_FAST,
        neverGoogleVoice = prefs.getBoolean(KEY_NEVER_GOOGLE, true),
        keepScreenOn = prefs.getBoolean(KEY_KEEP_ON, true),
        city = prefs.getString(KEY_CITY, "") ?: "",
        backstory = prefs.getString(KEY_BACKSTORY, "") ?: "",
        affection = prefs.getFloat(KEY_AFFECTION, 0.7f),
        sarcasm = prefs.getFloat(KEY_SARCASM, 0.3f),
        talkativeness = prefs.getFloat(KEY_TALKATIVE, 0.6f),
        energy = prefs.getFloat(KEY_ENERGY, 0.5f),
        continuousConversation = prefs.getBoolean(KEY_CONTINUOUS, true),
        bargeIn = prefs.getBoolean(KEY_BARGE_IN, true),
        nightMode = prefs.getBoolean(KEY_NIGHT, false),
        discreetMode = prefs.getBoolean(KEY_DISCREET, false),
        soundEffects = prefs.getBoolean(KEY_SFX, true),
        wakeWordEnabled = prefs.getBoolean(KEY_WAKE, false),
        cameraEnabled = prefs.getBoolean(KEY_CAMERA, true),
        notificationAlerts = prefs.getBoolean(KEY_ALERTS, false),
        remoteSkillsEnabled = prefs.getBoolean(KEY_SKILLS_ON, false),
        skillsUrl = prefs.getString(KEY_SKILLS_URL, "") ?: "",
        lightNews = prefs.getBoolean(KEY_LIGHT_NEWS, true),
        briefingEnabled = prefs.getBoolean(KEY_BRIEFING_ON, true),
        briefingTime = prefs.getString(KEY_BRIEFING_TIME, "08:00") ?: "08:00",
        bedtime = prefs.getString(KEY_BEDTIME, "22:30") ?: "22:30",
        birthday = prefs.getString(KEY_BIRTHDAY, "") ?: "",
        onboardingDone = prefs.getBoolean(KEY_ONBOARDED, false),
        liveModel = LiveModel.fromId(prefs.getString(KEY_LIVE_MODEL, LooiSettings.MODEL_LIVE)).id,
        liveVideo = prefs.getBoolean("live_video", false),
        fullscreen = prefs.getBoolean(KEY_FULLSCREEN, true),
        wellnessReminders = prefs.getBoolean(KEY_WELLNESS, true),
        floatingButton = prefs.getBoolean(KEY_FLOATING, false),
        looiName = prefs.getString(KEY_LOOI_NAME, "LOOI") ?: "LOOI"
    )

    fun save(settings: LooiSettings) {
        prefs.edit()
            .putString(KEY_API, settings.apiKey.trim())
            .putString(KEY_NAME, settings.userName.trim())
            .putBoolean(KEY_CHARON, settings.charonVoice)
            .putString(KEY_VOICE_NAME, settings.voiceName.trim().ifBlank { "Charon" })
            .putBoolean(KEY_AI, settings.aiEnabled)
            .putBoolean(KEY_PROACTIVE, settings.proactivity)
            .putString(KEY_ECONOMY, settings.economy.name)
            .putString(KEY_TEXT_MODEL, settings.textModel)
            .putBoolean(KEY_NEVER_GOOGLE, settings.neverGoogleVoice)
            .putBoolean(KEY_KEEP_ON, settings.keepScreenOn)
            .putString(KEY_CITY, settings.city.trim())
            .putString(KEY_BACKSTORY, settings.backstory.trim())
            .putFloat(KEY_AFFECTION, settings.affection.coerceIn(0f, 1f))
            .putFloat(KEY_SARCASM, settings.sarcasm.coerceIn(0f, 1f))
            .putFloat(KEY_TALKATIVE, settings.talkativeness.coerceIn(0f, 1f))
            .putFloat(KEY_ENERGY, settings.energy.coerceIn(0f, 1f))
            .putBoolean(KEY_CONTINUOUS, settings.continuousConversation)
            .putBoolean(KEY_BARGE_IN, settings.bargeIn)
            .putBoolean(KEY_NIGHT, settings.nightMode)
            .putBoolean(KEY_DISCREET, settings.discreetMode)
            .putBoolean(KEY_SFX, settings.soundEffects)
            .putBoolean(KEY_WAKE, settings.wakeWordEnabled)
            .putBoolean(KEY_CAMERA, settings.cameraEnabled)
            .putBoolean(KEY_ALERTS, settings.notificationAlerts)
            .putBoolean(KEY_SKILLS_ON, settings.remoteSkillsEnabled)
            .putString(KEY_SKILLS_URL, settings.skillsUrl.trim())
            .putBoolean(KEY_LIGHT_NEWS, settings.lightNews)
            .putBoolean(KEY_BRIEFING_ON, settings.briefingEnabled)
            .putString(KEY_BRIEFING_TIME, settings.briefingTime)
            .putString(KEY_BEDTIME, settings.bedtime)
            .putString(KEY_BIRTHDAY, settings.birthday)
            .putBoolean(KEY_ONBOARDED, settings.onboardingDone)
            .putString(KEY_LIVE_MODEL, settings.liveModel)
            .putBoolean("live_video", settings.liveVideo)
            .putBoolean(KEY_FULLSCREEN, settings.fullscreen)
            .putBoolean(KEY_WELLNESS, settings.wellnessReminders)
            .putBoolean(KEY_FLOATING, settings.floatingButton)
            .putString(KEY_LOOI_NAME, settings.looiName.trim().ifBlank { "LOOI" }.take(24))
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
            ttsTokensOut = prefs.getInt(KEY_TTS_TOKENS_OUT, 0),
            visionCalls = prefs.getInt(KEY_VISION_CALLS, 0),
            visionTokens = prefs.getInt(KEY_VISION_TOKENS, 0),
            liveCalls = prefs.getInt(KEY_LIVE_CALLS, 0),
            liveSeconds = prefs.getInt(KEY_LIVE_SECONDS, 0),
            pcScreenCalls = prefs.getInt(KEY_PC_SCREEN_CALLS, 0),
            pcScreenTokens = prefs.getInt(KEY_PC_SCREEN_TOKENS, 0)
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
            .putInt(KEY_VISION_CALLS, usage.visionCalls)
            .putInt(KEY_VISION_TOKENS, usage.visionTokens)
            .putInt(KEY_LIVE_CALLS, usage.liveCalls)
            .putInt(KEY_LIVE_SECONDS, usage.liveSeconds)
            .putInt(KEY_PC_SCREEN_CALLS, usage.pcScreenCalls)
            .putInt(KEY_PC_SCREEN_TOKENS, usage.pcScreenTokens)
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
            .putInt(KEY_VISION_CALLS, 0)
            .putInt(KEY_VISION_TOKENS, 0)
            .putInt(KEY_LIVE_CALLS, 0)
            .putInt(KEY_LIVE_SECONDS, 0)
            .putInt(KEY_PC_SCREEN_CALLS, 0)
            .putInt(KEY_PC_SCREEN_TOKENS, 0)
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
        private const val KEY_VOICE_NAME = "tts_voice_name"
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
        private const val KEY_BACKSTORY = "backstory"
        private const val KEY_AFFECTION = "persona_affection"
        private const val KEY_SARCASM = "persona_sarcasm"
        private const val KEY_TALKATIVE = "persona_talkative"
        private const val KEY_ENERGY = "persona_energy"
        private const val KEY_CONTINUOUS = "continuous_conversation"
        private const val KEY_BARGE_IN = "barge_in"
        private const val KEY_NIGHT = "night_mode"
        private const val KEY_DISCREET = "discreet_mode"
        private const val KEY_SFX = "sound_effects"
        private const val KEY_WAKE = "wake_word_enabled"
        private const val KEY_CAMERA = "camera_enabled"
        private const val KEY_ALERTS = "notification_alerts"
        private const val KEY_SKILLS_ON = "remote_skills_enabled"
        private const val KEY_SKILLS_URL = "remote_skills_url"
        private const val KEY_LIGHT_NEWS = "light_news"
        private const val KEY_BRIEFING_ON = "briefing_enabled"
        private const val KEY_BRIEFING_TIME = "briefing_time"
        private const val KEY_BEDTIME = "bedtime"
        private const val KEY_BIRTHDAY = "birthday"
        private const val KEY_ONBOARDED = "onboarding_done"
        private const val KEY_LIVE_MODEL = "live_model"
        private const val KEY_VISION_CALLS = "usage_vision_calls"
        private const val KEY_VISION_TOKENS = "usage_vision_tokens"
        private const val KEY_LIVE_CALLS = "usage_live_calls"
        private const val KEY_LIVE_SECONDS = "usage_live_seconds"
        private const val KEY_PC_SCREEN_CALLS = "usage_pc_screen_calls"
        private const val KEY_PC_SCREEN_TOKENS = "usage_pc_screen_tokens"
        private const val KEY_FULLSCREEN = "fullscreen"
        private const val KEY_WELLNESS = "wellness_reminders"
        private const val KEY_FLOATING = "floating_button"
        private const val KEY_LOOI_NAME = "looi_name"
    }
}
