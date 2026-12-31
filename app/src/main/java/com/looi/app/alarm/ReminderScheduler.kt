package com.looi.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.looi.app.model.Reminder
import java.util.Calendar
import java.util.Locale

object ReminderScheduler {
    const val ACTION_REMINDER_FIRED = "com.looi.app.action.REMINDER_FIRED"
    const val ACTION_REMINDER_STATE = "com.looi.app.action.REMINDER_STATE"
    const val ACTION_BRIEFING_FIRED = "com.looi.app.action.BRIEFING_FIRED"
    private const val BRIEFING_REQUEST = 990001
    private const val SNOOZE_BASE = 700000

    fun canExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    fun schedule(context: Context, reminder: Reminder): String {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return "Sem serviço de alarme"
        val trigger = ReminderParser.nextTrigger(reminder) ?: return "Lembrete concluído ou no passado"
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_FIRED
            putExtra("reminder_id", reminder.id)
        }
        val pi = PendingIntent.getBroadcast(
            context, reminder.id.toInt().coerceAtLeast(1), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            when {
                canExact(context) -> try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                    return "exact"
                } catch (_: SecurityException) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                    return "inexact"
                }
                else -> {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                    return "inexact"
                }
            }
        } else {
            am.set(AlarmManager.RTC_WAKEUP, trigger, pi)
            return "inexact"
        }
    }

    fun cancel(context: Context, id: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REMINDER_FIRED }
        val pi = PendingIntent.getBroadcast(
            context, id.toInt().coerceAtLeast(1), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
        NotificationHelper.cancel(context, 2000 + (id % 100000).toInt())
    }

    fun scheduleSnooze(context: Context, reminderId: Long, title: String, triggerAtMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_FIRED
            putExtra("reminder_id", reminderId)
            putExtra("title", title)
            putExtra("snooze_occurrence", true)
        }
        val requestCode = SNOOZE_BASE + (reminderId % 100000L).toInt()
        val pi = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancelSnooze(context: Context, reminderId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context, SNOOZE_BASE + (reminderId % 100000L).toInt(),
            Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REMINDER_FIRED },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun rescheduleAll(context: Context, reminders: List<Reminder>) {
        val now = System.currentTimeMillis()
        reminders.forEach { r ->
            val next = ReminderParser.nextTrigger(r, now)
            if (next == null) {
                cancel(context, r.id)
                cancelSnooze(context, r.id)
            } else {
                schedule(context, if (r.repeatDaily) r.copy(triggerAtMillis = next) else r)
            }
        }
    }

    fun scheduleBriefing(context: Context, timeHHmm: String = "08:00") {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val parts = timeHHmm.split(":").mapNotNull { it.trim().toIntOrNull() }
        val h = parts.getOrNull(0)?.coerceIn(0, 23) ?: 8
        val m = parts.getOrNull(1)?.coerceIn(0, 59) ?: 0
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val pi = PendingIntent.getBroadcast(
            context, BRIEFING_REQUEST,
            Intent(context, BriefingReceiver::class.java).apply { action = ACTION_BRIEFING_FIRED },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pi)
        }
    }

    fun cancelBriefing(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context, BRIEFING_REQUEST,
            Intent(context, BriefingReceiver::class.java).apply { action = ACTION_BRIEFING_FIRED },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun formatStatus(context: Context): String = if (canExact(context)) "Alarmes exatos liberados" else "Alarmes aproximados (libere Alarme exato nas configurações)"
}
