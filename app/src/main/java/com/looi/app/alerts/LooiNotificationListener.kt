package com.looi.app.alerts

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap

class LooiNotificationListener : NotificationListenerService() {

    private val lastSeen = ConcurrentHashMap<String, Long>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val sbn = sbn ?: return
        val label = PACKAGE_LABELS[sbn.packageName] ?: return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (sbn.isOngoing) return
        val now = System.currentTimeMillis()
        val prev = lastSeen[sbn.packageName] ?: 0L
        if (now - prev < 2500L) return
        lastSeen[sbn.packageName] = now
        val i = Intent(ACTION_NOTIFICATION_ALERT)
            .setPackage(packageName)
            .putExtra(EXTRA_APP_LABEL, label)
        sendBroadcast(i)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    companion object {
        const val ACTION_NOTIFICATION_ALERT = "com.looi.app.NOTIFICATION_ALERT"
        const val EXTRA_APP_LABEL = "app_label"
        private val PACKAGE_LABELS = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "org.telegram.messenger.web" to "Telegram",
            "com.google.android.apps.messaging" to "Mensagens",
            "com.samsung.android.messaging" to "Mensagens",
            "com.android.mms" to "Mensagens",
            "com.microsoft.teams" to "Teams",
            "com.discord" to "Discord",
            "com.instagram.android" to "Instagram"
        )

        fun isEnabled(context: android.content.Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val cn = ComponentName(context, LooiNotificationListener::class.java)
            return flat.split(":").any { it.contains(cn.flattenToString()) || it.contains(cn.flattenToShortString()) }
        }
    }
}
