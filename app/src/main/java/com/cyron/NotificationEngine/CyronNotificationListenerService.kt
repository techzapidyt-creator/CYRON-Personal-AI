package com.cyron.NotificationEngine

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.cyron.CyronApplication
import com.cyron.LoggingEngine.LogCategory

/**
 * Reads notifications only after the owner grants Notification access.
 * Contents stay in [NotificationFeed], an in-memory list.
 */
class CyronNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        (application as? CyronApplication)?.container?.loggingEngine
            ?.log(LogCategory.SYSTEM, "Notification access granted")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.packageName == packageName) return
        val extras = notification.notification?.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            )?.toString().orEmpty()

        if (title.isBlank() && text.isBlank()) return

        val appLabel = runCatching {
            val info = packageManager.getApplicationInfo(notification.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(notification.packageName)

        NotificationFeed.add(
            CyronNotification(
                key = notification.key ?: "${notification.packageName}:${notification.id}",
                packageName = notification.packageName,
                appLabel = appLabel,
                title = title,
                text = text,
                postedAt = notification.postTime,
                isOngoing = notification.isOngoing,
            ),
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let(NotificationFeed::remove)
    }
}
