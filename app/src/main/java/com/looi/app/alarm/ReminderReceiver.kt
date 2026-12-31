package com.looi.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.looi.app.data.LooiDb

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                handle(appContext, intent)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun handle(context: Context, intent: Intent) {
        val id = intent.getLongExtra("reminder_id", intent.getLongExtra("reminderId", -1L))
        if (id <= 0) return
        val db = LooiDb(context)
        try {
            val snoozeOccurrence = intent.getBooleanExtra("snooze_occurrence", false)
            val reminder = db.loadReminder(id) ?: return
            when (intent.action) {
                NotificationHelper.ACTION_REMINDER_COMPLETE -> {
                    if (!snoozeOccurrence) {
                        db.updateReminder(reminder.copy(completed = true, spoken = true))
                        ReminderScheduler.cancel(context, id)
                    }
                    ReminderScheduler.cancelSnooze(context, id)
                    NotificationHelper.cancel(context, 2000 + (id % 100000).toInt())
                    context.sendBroadcast(Intent(ReminderScheduler.ACTION_REMINDER_STATE).setPackage(context.packageName).putExtra("id", id))
                }
                NotificationHelper.ACTION_REMINDER_SNOOZE -> {
                    val next = System.currentTimeMillis() + 10 * 60_000L
                    if (reminder.repeatDaily || snoozeOccurrence) {
                        ReminderScheduler.scheduleSnooze(context, id, reminder.title, next)
                    } else {
                        val updated = reminder.copy(triggerAtMillis = next, completed = false, repeatDaily = false, spoken = false)
                        db.updateReminder(updated)
                        ReminderScheduler.schedule(context, updated)
                    }
                    NotificationHelper.cancel(context, 2000 + (id % 100000).toInt())
                    context.sendBroadcast(Intent(ReminderScheduler.ACTION_REMINDER_STATE).setPackage(context.packageName).putExtra("id", id))
                }
                ReminderScheduler.ACTION_REMINDER_FIRED -> {
                    if (reminder.completed) return
                    val title = intent.getStringExtra("title") ?: reminder.title
                    val shown = reminder.copy(title = title)
                    NotificationHelper.notifyReminder(context, shown, snoozeOccurrence = snoozeOccurrence)
                    AlarmSpeechService.speakText(context, "Lembrando: $title", AlarmSpeechService.KIND_ALARM)
                    context.sendBroadcast(
                        Intent(ReminderScheduler.ACTION_REMINDER_FIRED).setPackage(context.packageName)
                            .putExtra("id", id).putExtra("text", title)
                            .putExtra("repeat", reminder.repeatDaily)
                            .putExtra("spoken", true)
                    )
                    if (snoozeOccurrence) {
                        // O adiamento é um alarme único; a série diária (se existir) continua intacta.
                    } else if (reminder.repeatDaily) {
                        val next = ReminderParser.nextDailyOccurrence(reminder.triggerAtMillis, System.currentTimeMillis() + 60_000L)
                        val updated = reminder.copy(triggerAtMillis = next, spoken = false, completed = false)
                        db.updateReminder(updated)
                        ReminderScheduler.schedule(context, updated)
                    } else {
                        db.updateReminder(reminder.copy(spoken = true))
                    }
                }
            }
        } finally {
            db.close()
        }
    }
}
