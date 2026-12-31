package com.looi.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.looi.app.data.LooiDb
import com.looi.app.data.SettingsStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                val db = LooiDb(appContext)
                try {
                    ReminderScheduler.rescheduleAll(appContext, db.loadReminders())
                } finally {
                    db.close()
                }
                val settings = SettingsStore(appContext).load()
                if (settings.briefingEnabled) ReminderScheduler.scheduleBriefing(appContext, settings.briefingTime)
                else ReminderScheduler.cancelBriefing(appContext)
                WellnessScheduler.schedule(appContext)
                NotificationHelper.ensureChannels(appContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }.start()
    }
}
