package com.percin.ultimategym.notification

import android.content.Context
import android.app.AlarmManager
import android.app.PendingIntent
import android.os.Build

/** Tam zamanli alarm izni varsa tam, yoksa yaklasik zamanli kurar. */
internal fun AlarmManager.setAlarm(triggerMs: Long, pending: PendingIntent) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactAlarms()) {
        setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
    } else {
        setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
    }
}

fun Context.isEnglish(): Boolean {
    return getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        .getString("language", "tr") == "en"
}