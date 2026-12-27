package com.percin.ultimategym.notification

expect class NotificationScheduler {
    fun requestPermission()

    fun scheduleDailyReminder(
        id       : Int,
        title    : String,
        body     : String,
        hour     : Int,
        minute   : Int,
        suppId   : Long,
        timeOfDay: String,
        interval : Int,
        /** Verilirse sonraki bildirim tam bu ana kurulur (ornegin "gec alindi" kaydirmasi). */
        triggerAtMs: Long? = null
    )

    fun cancelReminder(id: Int)
}