package com.percin.ultimategym.notification

expect class WorkoutNotificationManager {
    fun startRestNotification(restEndTimeMs: Long)
    fun stopRestNotification()
    fun setOnSkipRest(callback: (() -> Unit)?)
}