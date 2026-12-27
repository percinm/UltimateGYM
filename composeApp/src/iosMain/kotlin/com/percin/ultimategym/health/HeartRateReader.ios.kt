package com.percin.ultimategym.health

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSSortDescriptor
import platform.HealthKit.*
import kotlin.coroutines.resume

actual class HeartRateReader {

    private val store = HKHealthStore()

    actual fun isAvailable(): Boolean {
        return HKHealthStore.isHealthDataAvailable()
    }

    actual suspend fun getLatestHeartRate(): Int? {
        if (!isAvailable()) return null

        val type = HKQuantityType.quantityTypeForIdentifier(
            HKQuantityTypeIdentifierHeartRate
        ) ?: return null

        return suspendCancellableCoroutine { cont ->
            val sort = NSSortDescriptor(
                key = HKSampleSortIdentifierEndDate,
                ascending = false
            )
            val query = HKSampleQuery(
                sampleType      = type,
                predicate       = null,
                limit           = 1u,
                sortDescriptors = listOf(sort)
            ) { _, samples, _ ->
                val sample = samples?.firstOrNull() as? HKQuantitySample
                val bpm = sample?.quantity
                    ?.doubleValueForUnit(HKUnit.countUnit().unitDividedByUnit(HKUnit.minuteUnit()))
                    ?.toInt()
                cont.resume(bpm)
            }
            store.executeQuery(query)
        }
    }

    fun requestAuthorization() {
        if (!isAvailable()) return
        val type = HKQuantityType.quantityTypeForIdentifier(
            HKQuantityTypeIdentifierHeartRate
        ) ?: return
        store.requestAuthorizationToShareTypes(
            typesToShare = emptySet<Any>(),
            readTypes    = setOf(type)
        ) { _, _ -> }
    }

}