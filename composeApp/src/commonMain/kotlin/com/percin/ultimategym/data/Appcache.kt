package com.percin.ultimategym.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.percin.ultimategym.database.CalendarEntry
import kotlinx.datetime.LocalDate
import kotlin.concurrent.Volatile
import com.percin.ultimategym.util.todayDate

object AppCache {

    @Volatile
    private var cacheDate: LocalDate? = null

    @Volatile
    var stats: StatsData? = null
    @Volatile
    var todayExercises: List<TodayExerciseRow>? = null
    @Volatile
    var activeProgramId: Long? = null
    @Volatile
    var programsLoaded: Boolean = false

    @Volatile
    var calendarCache: Map<String, List<CalendarEntry>> = emptyMap()

    var programVersion by mutableStateOf(0)

    @Volatile
    var calendarBuiltForVersion: Int = -1
    @Volatile
    var calendarBuiltForProgramId: Long? = null

    fun checkAndEvict() {
        val t = todayDate()
        if (cacheDate != t) {
            invalidateAll()
            cacheDate = t
        }
    }

    fun invalidateStats() { stats = null }
    fun invalidateTodayExercises() {
        programVersion++
        todayExercises = null
        calendarCache = emptyMap()
    }

    fun invalidateAll() {
        stats = null
        todayExercises = null
        activeProgramId = null
        programsLoaded = false
        calendarCache = emptyMap()
        calendarBuiltForVersion = -1
        calendarBuiltForProgramId = null
        cacheDate = null
    }
}

data class TodayExerciseRow(
    val programExerciseId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val orderIndex: Long,
    val programDayId: Long,
    val dayName: String,
    val sets: Long
)