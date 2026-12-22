package com.vector.mibandnav.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Listens exclusively to ongoing Google Maps navigation notifications and publishes
 * parsed [com.vector.mibandnav.protocol.NavigationInstruction] to [ActiveNavigationStore] (AC-203, AC-206).
 */
class NavigationNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        if (statusBarNotification.packageName != GoogleMapsNotificationParser.GOOGLE_MAPS_PACKAGE) {
            return
        }

        val notification = statusBarNotification.notification ?: return
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!isOngoing) {
            return
        }

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val parsed = GoogleMapsNotificationParser.parse(
            title = title,
            text = text,
            subText = subText,
            asciiFallback = ActiveNavigationStore.asciiRoadNameFallback
        )
        if (parsed != null) {
            ActiveNavigationStore.updateInstruction(parsed)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        if (statusBarNotification.packageName != GoogleMapsNotificationParser.GOOGLE_MAPS_PACKAGE) {
            return
        }
        val notification = statusBarNotification.notification
        val wasOngoing = notification != null &&
            (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (wasOngoing) {
            // Immediately clear stale turn arrow when Google Maps navigation ends (AC-206).
            ActiveNavigationStore.clear()
        }
    }
}
