package com.percin.ultimategym.util

expect fun deviceName(): String

expect object DeviceInfo {
    fun platform(): String
    fun osVersion(): String
    fun deviceModel(): String
    fun appVersion(): String
}