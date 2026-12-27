package com.percin.ultimategym.health

expect class HeartRateReader {
    fun isAvailable(): Boolean
    suspend fun getLatestHeartRate(): Int?
}