package com.percin.ultimategym.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class ObservableAppSettings(private val settings: AppSettings) {

    var restMinutes     by mutableStateOf(settings.getRestMinutes())
        private set
    var restSeconds     by mutableStateOf(settings.getRestSeconds())
        private set
    var autoStartRest   by mutableStateOf(settings.getAutoStartRest())
        private set
    var restNotif       by mutableStateOf(settings.getRestNotificationEnabled())
        private set
    var restSound       by mutableStateOf(settings.getRestSoundEnabled())
        private set
    var language        by mutableStateOf(settings.getLanguage())
        private set
    var theme           by mutableStateOf(settings.getTheme())
        private set

    fun updateRestMinutes(v: Int)      { settings.setRestMinutes(v);             restMinutes   = v }
    fun updateRestSeconds(v: Int)      { settings.setRestSeconds(v);             restSeconds   = v }
    fun updateAutoStartRest(v: Boolean){ settings.setAutoStartRest(v);           autoStartRest = v }
    fun updateRestNotif(v: Boolean)    { settings.setRestNotificationEnabled(v); restNotif     = v }
    fun updateRestSound(v: Boolean)    { settings.setRestSoundEnabled(v);        restSound     = v }
    fun updateLanguage(v: String)      { settings.setLanguage(v);                language      = v }
    fun updateTheme(v: String)         { settings.setTheme(v);                   theme         = v }
}