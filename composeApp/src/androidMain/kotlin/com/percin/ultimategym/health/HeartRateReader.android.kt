package com.percin.ultimategym.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

actual class HeartRateReader(private val context: Context) {

    private val client by lazy {
        runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
    }

    actual fun isAvailable(): Boolean {
        return runCatching {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
        }.getOrDefault(false)
    }

    actual suspend fun getLatestHeartRate(): Int? {
        val c = client ?: return null
        return runCatching {
            val now   = Instant.now()
            val start = now.minusSeconds(300)
            val request = ReadRecordsRequest(
                recordType      = HeartRateRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, now)
            )
            val response = c.readRecords(request)
            response.records.lastOrNull()
                ?.samples?.lastOrNull()
                ?.beatsPerMinute?.toInt()
        }.getOrNull()
    }
}