package com.percin.ultimategym.util

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

fun todayDate(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

fun Number.twoDigits(): String = toString().padStart(2, '0')

fun formatHourMinute(hour: Int, minute: Int): String = "${hour.twoDigits()}:${minute.twoDigits()}"

/** Zaman damgasini yerel saatle "SS:dd" olarak yazar. */
fun formatClock(epochMs: Long): String {
    val t = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return formatHourMinute(t.hour, t.minute)
}

/** Saniyeyi "dd:ss", bir saati gecerse "SS:dd:ss" olarak yazar. */
fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val rest  = "${((seconds % 3600) / 60).twoDigits()}:${(seconds % 60).twoDigits()}"
    return if (hours > 0) "${hours.twoDigits()}:$rest" else rest
}

/** Takvim sorgularinda kullanilan "YYYY-AA" ay anahtari. */
fun monthKey(year: Int, month: Month): String = "$year-${month.number.twoDigits()}"
