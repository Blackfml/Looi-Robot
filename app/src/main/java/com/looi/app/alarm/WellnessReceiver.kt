package com.looi.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.looi.app.data.SettingsStore
import java.util.Calendar

class WellnessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = SettingsStore(context).load()
        if (settings.wellnessReminders && !settings.discreetMode && !settings.nightMode) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val name = settings.userName.trim().takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
            val msg = when {
                hour < 12 -> "Bom dia$name! Bebe uma aguinha e alonga o corpo por um minutinho."
                hour < 18 -> "Ei$name, respira fundo, descansa os olhos da tela e bebe água."
                else -> "Fim de tarde$name! Solta os ombros, bebe água e vai se preparando para descansar."
            }
            NotificationHelper.notifyGeneric(context, 3101, NotificationHelper.CHANNEL_ALERTS, "LOOI cuidando de você", msg)
            AlarmSpeechService.speakText(context, msg, AlarmSpeechService.KIND_ALARM)
        }
        WellnessScheduler.schedule(context)
    }
}
