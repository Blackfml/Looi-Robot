package com.looi.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.looi.app.data.SettingsStore

class BriefingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmSpeechService.speakBriefing(context)
        val settings = SettingsStore(context).load()
        ReminderScheduler.scheduleBriefing(context, settings.briefingTime)
    }
}
