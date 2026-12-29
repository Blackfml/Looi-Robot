package com.looi.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.looi.app.data.SettingsStore
import java.util.Calendar

object WellnessScheduler {
    private const val REQUEST = 990002

    private fun nextSlotMillis(): Long {
        val now = Calendar.getInstance()
        val c = Calendar.getInstance().apply {
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        var hour = 8
        while (hour <= 22) {
            c.set(Calendar.HOUR_OF_DAY, hour)
            if (c.timeInMillis > now.timeInMillis + 60_000L) return c.timeInMillis
            hour += 2
        }
        c.add(Calendar.DAY_OF_YEAR, 1)
        c.set(Calendar.HOUR_OF_DAY, 8)
        return c.timeInMillis
    }

    fun schedule(context: Context) {
        val settings = SettingsStore(context).load()
        if (!settings.wellnessReminders) {
            cancel(context)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context, REQUEST,
            Intent(context, WellnessReceiver::class.java).setAction("com.looi.app.action.WELLNESS"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextSlotMillis(), pi)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context, REQUEST,
            Intent(context, WellnessReceiver::class.java).setAction("com.looi.app.action.WELLNESS"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }
}
