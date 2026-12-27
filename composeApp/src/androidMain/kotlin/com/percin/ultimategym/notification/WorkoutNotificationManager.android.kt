package com.percin.ultimategym.notification

import android.content.Context

actual class WorkoutNotificationManager(private val context: Context) {

    actual fun startRestNotification(restEndTimeMs: Long) {
        WorkoutRestService.start(context, restEndTimeMs)
    }

    actual fun stopRestNotification() {
        WorkoutRestService.stop(context)
    }

    actual fun setOnSkipRest(callback: (() -> Unit)?) {
        RestStateHolder.onSkipRest = callback
    }
}