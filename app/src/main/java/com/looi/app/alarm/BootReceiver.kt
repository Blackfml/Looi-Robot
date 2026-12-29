package com.looi.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.looi.app.data.LooiDb
import com.looi.app.data.SettingsStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                val db = LooiDb(context)
                ReminderScheduler.rescheduleAll(context, db.loadReminders())
                val settings = SettingsStore(context).load()
                if (settings.briefingEnabled) ReminderScheduler.scheduleBriefing(context, settings.briefingTime)
                WellnessScheduler.schedule(context)
                NotificationHelper.ensureChannels(context)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }.start()
    }
}
