package com.percin.ultimategym.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

actual class AppSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    actual fun getRestMinutes()              = prefs.getInt("rest_minutes", 2)
    actual fun setRestMinutes(value: Int)    { prefs.edit { putInt("rest_minutes", value) } }
    actual fun getRestSeconds()              = prefs.getInt("rest_seconds", 30)
    actual fun setRestSeconds(value: Int)    { prefs.edit { putInt("rest_seconds", value) } }
    actual fun getAutoStartRest()            = prefs.getBoolean("auto_start_rest", true)
    actual fun setAutoStartRest(value: Boolean) { prefs.edit().putBoolean("auto_start_rest", value).apply() }
    actual fun getRestNotificationEnabled()  = prefs.getBoolean("rest_notif", true)
    actual fun setRestNotificationEnabled(value: Boolean) { prefs.edit { putBoolean("rest_notif", value) } }
    actual fun getRestSoundEnabled()         = prefs.getBoolean("rest_sound", true)
    actual fun setRestSoundEnabled(value: Boolean) { prefs.edit { putBoolean("rest_sound", value) } }
    actual fun getLanguage()                 = prefs.getString("language", "tr") ?: "tr"
    actual fun setLanguage(value: String)    { prefs.edit { putString("language", value) } }
    actual fun getTheme()                    = prefs.getString("theme", "system") ?: "system"
    actual fun setTheme(value: String)       { prefs.edit { putString("theme", value) } }
}