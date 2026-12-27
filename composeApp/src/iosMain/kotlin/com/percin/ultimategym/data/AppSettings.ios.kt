package com.percin.ultimategym.data

import platform.Foundation.NSUserDefaults

actual class AppSettings {
    private val defaults = NSUserDefaults.standardUserDefaults

    actual fun getRestMinutes()              = defaults.integerForKey("rest_minutes").toInt().takeIf { it > 0 } ?: 2
    actual fun setRestMinutes(value: Int)    { defaults.setInteger(value.toLong(), "rest_minutes") }
    actual fun getRestSeconds()              = defaults.integerForKey("rest_seconds").toInt().takeIf { it >= 0 } ?: 30
    actual fun setRestSeconds(value: Int)    { defaults.setInteger(value.toLong(), "rest_seconds") }
    actual fun getAutoStartRest()            = if (defaults.objectForKey("auto_start_rest") == null) true else defaults.boolForKey("auto_start_rest")
    actual fun setAutoStartRest(value: Boolean) { defaults.setBool(value, "auto_start_rest") }
    actual fun getRestNotificationEnabled()  = if (defaults.objectForKey("rest_notif") == null) true else defaults.boolForKey("rest_notif")
    actual fun setRestNotificationEnabled(value: Boolean) { defaults.setBool(value, "rest_notif") }
    actual fun getRestSoundEnabled()         = if (defaults.objectForKey("rest_sound") == null) true else defaults.boolForKey("rest_sound")
    actual fun setRestSoundEnabled(value: Boolean) { defaults.setBool(value, "rest_sound") }
    actual fun getLanguage()                 = defaults.stringForKey("language") ?: "tr"
    actual fun setLanguage(value: String)    { defaults.setObject(value, "language") }
    actual fun getTheme()                    = defaults.stringForKey("theme") ?: "system"
    actual fun setTheme(value: String)       { defaults.setObject(value, "theme") }
}