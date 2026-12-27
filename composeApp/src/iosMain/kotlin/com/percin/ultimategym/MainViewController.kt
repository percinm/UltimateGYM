package com.percin.ultimategym

import androidx.compose.runtime.*
import androidx.compose.ui.window.ComposeUIViewController
import com.percin.ultimategym.data.AppSettings
import com.percin.ultimategym.data.backup.FileSharingHandler
import com.percin.ultimategym.database.IOSDatabaseDriverFactory
import com.percin.ultimategym.health.HeartRateReader
import com.percin.ultimategym.notification.NotificationScheduler
import com.percin.ultimategym.notification.SupplementNotificationDelegate
import com.percin.ultimategym.notification.WorkoutNotificationManager
import platform.UserNotifications.UNUserNotificationCenter

fun MainViewController() = ComposeUIViewController {
    val scheduler = remember { NotificationScheduler() }

    var markTakenSuppId    by remember { mutableStateOf(-1L) }
    var markTakenTimeOfDay by remember { mutableStateOf("") }
    val notifManager = remember { WorkoutNotificationManager() }
    val settings = remember { AppSettings() }
    val fileSharingHandler  = remember { FileSharingHandler() }
    val driverFactory = remember { IOSDatabaseDriverFactory() }
    val heartRateReader = remember { HeartRateReader() }

    val notifDelegate = remember {
        SupplementNotificationDelegate { suppId, timeOfDay ->
            markTakenSuppId    = suppId
            markTakenTimeOfDay = timeOfDay
        }
    }

    DisposableEffect(notifDelegate) {
        scheduler.requestPermission()
        HeartRateReader().requestAuthorization()
        UNUserNotificationCenter.currentNotificationCenter().delegate = notifDelegate
        onDispose {
            UNUserNotificationCenter.currentNotificationCenter().delegate = null
        }
    }

    App(
        driverFactory      = driverFactory,
        scheduler          = scheduler,
        markTakenSuppId    = markTakenSuppId,
        markTakenTimeOfDay = markTakenTimeOfDay,
        notificationManager = notifManager,
        appSettings = settings,
        fileSharingHandler  = fileSharingHandler,
        heartRateReader = heartRateReader
    )
}