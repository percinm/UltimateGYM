package com.percin.ultimategym.data

expect class AppSettings {
    fun getRestMinutes(): Int
    fun setRestMinutes(value: Int)
    fun getRestSeconds(): Int
    fun setRestSeconds(value: Int)
    fun getAutoStartRest(): Boolean
    fun setAutoStartRest(value: Boolean)
    fun getRestNotificationEnabled(): Boolean
    fun setRestNotificationEnabled(value: Boolean)
    fun getRestSoundEnabled(): Boolean
    fun setRestSoundEnabled(value: Boolean)
    fun getLanguage(): String
    fun setLanguage(value: String)
    fun getTheme(): String
    fun setTheme(value: String)
}