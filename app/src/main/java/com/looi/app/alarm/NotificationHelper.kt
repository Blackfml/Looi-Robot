package com.looi.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.looi.app.MainActivity
import com.looi.app.R
import com.looi.app.model.Reminder

object NotificationHelper {
    const val CHANNEL_REMINDERS = "looi_reminders"
    const val CHANNEL_BRIEFING = "looi_briefing"
    const val CHANNEL_ALERTS = "looi_alerts"
    const val CHANNEL_WAKE = "looi_wake"
    const val ACTION_REMINDER_COMPLETE = "com.looi.app.action.REMINDER_COMPLETE"
    const val ACTION_REMINDER_SNOOZE = "com.looi.app.action.REMINDER_SNOOZE"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(CHANNEL_REMINDERS, "Lembretes do LOOI", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Lembretes falados com a voz do Charon"
                enableVibration(true)
            },
            NotificationChannel(CHANNEL_BRIEFING, "Briefing matinal", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_ALERTS, "Avisos e recados", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_WAKE, "Escuta do LOOI", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Serviço de palavra de ativação (Ei LOOI)"
                setShowBadge(false)
            }
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    fun notifyReminder(context: Context, reminder: Reminder, snoozeOccurrence: Boolean = false) {
        ensureChannels(context)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_tab", "AGENDA")
            putExtra("reminder_text", reminder.title)
        }
        val openPi = PendingIntent.getActivity(context, reminder.id.toInt() + 1000, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val complete = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_COMPLETE
            putExtra("reminder_id", reminder.id)
            putExtra("snooze_occurrence", snoozeOccurrence)
        }
        val completePi = PendingIntent.getBroadcast(context, reminder.id.toInt() + 2000, complete, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_SNOOZE
            putExtra("reminder_id", reminder.id)
            putExtra("snooze_occurrence", snoozeOccurrence)
        }
        val snoozePi = PendingIntent.getBroadcast(context, reminder.id.toInt() + 3000, snooze, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("LOOI lembra você:")
            .setContentText(reminder.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.title + if (reminder.notes.isNotBlank()) "\n${reminder.notes}" else ""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(0, "Concluir", completePi)
            .addAction(0, "Adiar 10 min", snoozePi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(2000 + (reminder.id % 100000).toInt(), notif)
        } catch (_: SecurityException) {
        }
    }

    fun notifyGeneric(context: Context, id: Int, channel: String, title: String, text: String) {
        ensureChannels(context)
        val open = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val pi = PendingIntent.getActivity(context, id + 5000, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(pi).build()
        try {
            NotificationManagerCompat.from(context).notify(id, notif)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(context: Context, id: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(id)
        } catch (_: Exception) {
        }
    }
}
