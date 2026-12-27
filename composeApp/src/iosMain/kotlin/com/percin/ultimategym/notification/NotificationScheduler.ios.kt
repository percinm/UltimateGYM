package com.percin.ultimategym.notification

import com.percin.ultimategym.data.SupplementRepository
import com.percin.ultimategym.database.IOSDatabaseDriverFactory
import com.percin.ultimategym.database.UGDatabase
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSinceNow
import platform.UserNotifications.*
import platform.darwin.NSObject
import kotlin.time.Clock
import com.percin.ultimategym.util.todayDate

const val CATEGORY_SUPPLEMENT   = "SUPPLEMENT_REMINDER"
const val ACTION_MARK_TAKEN_IOS = "MARK_TAKEN"
const val ACTION_SHIFT_IOS      = "MARK_TAKEN_SHIFT"
const val USER_INFO_SUPP_ID     = "suppId"
const val USER_INFO_TIME_OF_DAY = "timeOfDay"
const val USER_INFO_INTERVAL    = "interval"
const val USER_INFO_HOUR        = "hour"
const val USER_INFO_MINUTE      = "minute"
const val USER_INFO_TITLE       = "title"
const val USER_INFO_BODY        = "body"
const val USER_INFO_NOTIF_ID    = "notifId"

private fun isEnglish(): Boolean {
    val prefs = platform.Foundation.NSUserDefaults.standardUserDefaults
    return prefs.stringForKey("language") == "en"
}

actual class NotificationScheduler {

    actual fun requestPermission() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val markTitle = if (isEnglish()) "✓ Taken" else "✓ Alındı"
        val markAction = UNNotificationAction.actionWithIdentifier(
            identifier = ACTION_MARK_TAKEN_IOS,
            title      = markTitle,
            options    = UNNotificationActionOptionNone
        )
        val shiftAction = UNNotificationAction.actionWithIdentifier(
            identifier = ACTION_SHIFT_IOS,
            title      = if (isEnglish()) "⏱ Taken, shift next" else "⏱ Alındı, kaydır",
            options    = UNNotificationActionOptionNone
        )
        val category   = UNNotificationCategory.categoryWithIdentifier(identifier = CATEGORY_SUPPLEMENT, actions = listOf(markAction, shiftAction), intentIdentifiers = emptyList<Any>(), options = UNNotificationCategoryOptionNone)
        center.setNotificationCategories(setOf(category))
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { _, _ -> }
    }

    actual fun scheduleDailyReminder(
        id       : Int,
        title    : String,
        body     : String,
        hour     : Int,
        minute   : Int,
        suppId   : Long,
        timeOfDay: String,
        interval : Int,
        triggerAtMs: Long?
    ) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removePendingNotificationRequestsWithIdentifiers(listOf("reminder_$id"))

        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(body)
            setSound(UNNotificationSound.defaultSound())
            setCategoryIdentifier(CATEGORY_SUPPLEMENT)
            setUserInfo(mapOf(
                USER_INFO_SUPP_ID     to suppId,
                USER_INFO_TIME_OF_DAY to timeOfDay,
                USER_INFO_INTERVAL    to interval,
                USER_INFO_HOUR        to hour,
                USER_INFO_MINUTE      to minute,
                USER_INFO_TITLE       to title,
                USER_INFO_BODY        to body,
                USER_INFO_NOTIF_ID    to id
            ))
        }

        center.addNotificationRequest(
            UNNotificationRequest.requestWithIdentifier("reminder_$id", content, if (triggerAtMs != null) timeTrigger(triggerAtMs) else intervalTrigger(hour, minute, interval))
        ) { _ -> }
    }

    actual fun cancelReminder(id: Int) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removePendingNotificationRequestsWithIdentifiers(listOf("reminder_$id"))
        center.removeDeliveredNotificationsWithIdentifiers(listOf("reminder_$id"))
    }

    private fun timeTrigger(atMs: Long): UNTimeIntervalNotificationTrigger {
        val target = NSDate.dateWithTimeIntervalSince1970(atMs / 1000.0)
        return UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(target.timeIntervalSinceNow().coerceAtLeast(60.0), repeats = false)
    }

    private fun intervalTrigger(hour: Int, minute: Int, daysFromNow: Int): UNTimeIntervalNotificationTrigger {
        val cal    = NSCalendar.currentCalendar()
        val now    = NSDate()
        val comps  = cal.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, fromDate = now).apply {
            setHour(hour.toLong()); setMinute(minute.toLong()); setSecond(0)
        }
        val base   = cal.dateFromComponents(comps) ?: now
        val target = cal.dateByAddingUnit(NSCalendarUnitDay, value = daysFromNow.toLong(), toDate = base, options = 0u) ?: now
        return UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(target.timeIntervalSinceNow().coerceAtLeast(60.0), repeats = false)
    }
}

private fun supplementRepository() =
    SupplementRepository(UGDatabase(IOSDatabaseDriverFactory().createDriver()))

private fun Map<Any?, *>.long(key: String): Long? = (this[key] as? platform.Foundation.NSNumber)?.longValue
private fun Map<Any?, *>.int(key: String): Int? = long(key)?.toInt()

class SupplementNotificationDelegate(
    private val onMarkTaken: (suppId: Long, timeOfDay: String) -> Unit
) : NSObject(), UNUserNotificationCenterDelegateProtocol {

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit
    ) {
        val userInfo = willPresentNotification.request.content.userInfo
        val suppId   = userInfo.long(USER_INFO_SUPP_ID) ?: -1L
        val notifId  = userInfo.int(USER_INFO_NOTIF_ID) ?: suppId.toInt()

        MainScope().launch {
            val supp = supplementRepository().getAllSupplementsOnce().find { it.id == suppId }

            if (supp == null || supp.reminderHour == null) {
                NotificationScheduler().cancelReminder(notifId)
                withCompletionHandler(UNNotificationPresentationOptionNone)
            } else {
                withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionSound)
            }
        }
    }

    override fun userNotificationCenter(center: UNUserNotificationCenter, didReceiveNotificationResponse: UNNotificationResponse, withCompletionHandler: () -> Unit) {
        val userInfo  = didReceiveNotificationResponse.notification.request.content.userInfo
        val suppId    = userInfo.long(USER_INFO_SUPP_ID) ?: -1L
        val timeOfDay = (userInfo[USER_INFO_TIME_OF_DAY] as? String) ?: ""

        val actionId = didReceiveNotificationResponse.actionIdentifier
        if (actionId == ACTION_MARK_TAKEN_IOS || actionId == ACTION_SHIFT_IOS) {
            if (suppId != -1L && timeOfDay.isNotBlank()) {
                MainScope().launch {
                    val nowMs = Clock.System.now().toEpochMilliseconds()
                    supplementRepository().markTakenFromReminder(suppId, todayDate().toString(), timeOfDay, nowMs)
                    center.removeDeliveredNotificationsWithIdentifiers(listOf(didReceiveNotificationResponse.notification.request.identifier))

                    val notifId  = userInfo.int(USER_INFO_NOTIF_ID) ?: suppId.toInt()
                    val hour     = userInfo.int(USER_INFO_HOUR) ?: 8
                    val minute   = userInfo.int(USER_INFO_MINUTE) ?: 0
                    val title    = (userInfo[USER_INFO_TITLE]    as? String) ?: if (isEnglish()) "Supplement Time" else "Takviye Zamanı"
                    val body     = (userInfo[USER_INFO_BODY]     as? String) ?: if (isEnglish()) "Don't forget your supplement!" else "Takviyeni almayı unutma!"
                    val interval = userInfo.int(USER_INFO_INTERVAL) ?: 1
                    val shiftAt = if (actionId == ACTION_SHIFT_IOS) nowMs + interval.coerceAtLeast(1) * 86_400_000L else null
                    NotificationScheduler().scheduleDailyReminder(notifId, title, body, hour, minute, suppId, timeOfDay, interval, shiftAt)

                    withCompletionHandler()
                }
            } else {
                withCompletionHandler()
            }
        } else {
            withCompletionHandler()
        }
    }
}