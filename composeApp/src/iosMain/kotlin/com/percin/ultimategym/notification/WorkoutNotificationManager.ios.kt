package com.percin.ultimategym.notification

import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.time.Clock

actual class WorkoutNotificationManager {

    actual fun startRestNotification(restEndTimeMs: Long) {
        val secondsLeft = ((restEndTimeMs - Clock.System.now().toEpochMilliseconds()) / 1000)
            .coerceAtLeast(1L)

        val isEn = platform.Foundation.NSUserDefaults.standardUserDefaults
            .stringForKey("language") == "en"

        val content = UNMutableNotificationContent().apply {
            setTitle(if (isEn) "Rest Done!" else "Dinlenme Bitti!")
            setSound(null)
        }
        val trigger = UNTimeIntervalNotificationTrigger
            .triggerWithTimeInterval(secondsLeft.toDouble(), repeats = false)
        val request = UNNotificationRequest
            .requestWithIdentifier("rest_done", content, trigger)

        UNUserNotificationCenter.currentNotificationCenter()
            .addNotificationRequest(request) { _ -> }
    }

    actual fun stopRestNotification() {
        UNUserNotificationCenter.currentNotificationCenter()
            .removePendingNotificationRequestsWithIdentifiers(listOf("rest_done"))
        UNUserNotificationCenter.currentNotificationCenter()
            .removeDeliveredNotificationsWithIdentifiers(listOf("rest_done"))
    }

    actual fun setOnSkipRest(callback: (() -> Unit)?) { }
}