package com.percin.ultimategym.util

import platform.Foundation.NSBundle
import platform.UIKit.UIDevice

actual fun deviceName(): String = UIDevice.currentDevice.name

actual object DeviceInfo {
    actual fun platform()    = "iOS"
    actual fun osVersion()   = UIDevice.currentDevice.systemVersion
    actual fun deviceModel() = UIDevice.currentDevice.model
    actual fun appVersion()  = NSBundle.mainBundle.infoDictionary
        ?.get("CFBundleShortVersionString") as? String ?: "?"
}