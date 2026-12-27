package com.percin.ultimategym.util

import android.os.Build

actual fun deviceName(): String = Build.MODEL

actual object DeviceInfo {
    actual fun platform()     = "Android"
    actual fun osVersion()    = Build.VERSION.RELEASE
    actual fun deviceModel()  = "${Build.MANUFACTURER} ${Build.MODEL}"
    actual fun appVersion()   = try {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        info.versionName ?: "?"
    } catch (e: Exception) { "?" }
}