package com.percin.ultimategym.data

import com.percin.ultimategym.database.UGDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import com.percin.ultimategym.util.todayDate

@androidx.compose.runtime.Immutable
data class ExerciseWeightPoint(
    val date: LocalDate,
    val maxWeight: Double
)

@androidx.compose.runtime.Immutable
data class ExerciseWeightSeries(
    val exerciseId: Long,
    val exerciseName: String,
    val points: List<ExerciseWeightPoint>
)

@androidx.compose.runtime.Immutable
data class WeeklyWorkoutPoint(
    val weeksAgo: Int,
    val count: Int
)

@androidx.compose.runtime.Immutable
data class StatsData(
    val totalWorkouts: Int,
    val avgDurationMinutes: Double,
    val currentStreak: Int,
    val longestStreak: Int,
    val totalMinutes: Long,
    val weeklyWorkouts: List<WeeklyWorkoutPoint>,
    val exerciseOptions: List<Pair<Long, String>>,
    val weightSeriesMap: Map<Long, ExerciseWeightSeries>,
    val completedDates: Set<LocalDate>
)

class StatsRepository(db: UGDatabase) {
    private val queries = db.ultimateGymQueries

    suspend fun loadStats(): StatsData = withContext(Dispatchers.IO) {
        val tz    = TimeZone.currentSystemDefault()
        val today = todayDate()

        AppCache.checkAndEvict()
        AppCache.stats?.let { return@withContext it }

        val sessions = queries.getCompletedSessions().executeAsList()

        val totalWorkouts = sessions.size

        val durations = sessions.mapNotNull { s ->
            val diff = (s.endTime - s.startTime) / 60_000L
            if (diff > 0) diff else null
        }
        val avgDurationMinutes = if (durations.isNotEmpty()) durations.average() else 0.0
        val totalMinutes       = durations.sum()

        val completedDateStrings = queries.getCompletedCalendarEntries().executeAsList()
        val completedDates: Set<LocalDate> = completedDateStrings
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .toSet()

        val completedDatesSorted = completedDates.sortedDescending()

        var currentStreak = 0
        var longestStreak = 0
        var tempStreak    = 0

        completedDatesSorted.forEachIndexed { idx, date ->
            if (idx == 0) {
                val diff = today.toEpochDays() - date.toEpochDays()
                currentStreak = if (diff <= 1L) 1 else 0
                tempStreak    = 1
            } else {
                val prev = completedDatesSorted[idx - 1]
                val gap  = prev.toEpochDays() - date.toEpochDays()
                if (gap == 1L) {
                    tempStreak++
                    if (idx < currentStreak + 1) currentStreak = tempStreak
                } else {
                    tempStreak = 1
                }
            }
            if (tempStreak > longestStreak) longestStreak = tempStreak
        }

        val nowEpochDays = today.toEpochDays()
        val weeklyMap    = mutableMapOf<Int, Int>()

        completedDatesSorted.forEach { date ->
            val daysAgo   = (nowEpochDays - date.toEpochDays()).toInt()
            val weekIndex = daysAgo / 7
            if (weekIndex < 8) weeklyMap[weekIndex] = (weeklyMap[weekIndex] ?: 0) + 1
        }

        val weeklyWorkouts = (7 downTo 0).map { wIdx ->
            WeeklyWorkoutPoint(
                weeksAgo = wIdx,
                count    = weeklyMap[wIdx] ?: 0
            )
        }

        val exerciseOptions = queries.getExercisesWithLogs().executeAsList()
            .map { it.id to it.name }

        val rawRows = queries.getSetLogsGroupedByExercise().executeAsList()

        val weightSeriesMap: Map<Long, ExerciseWeightSeries> = rawRows
            .groupBy { it.exerciseId }
            .mapValues { (_, rows) ->
                val name   = rows.first().exerciseName
                val points = rows.mapNotNull { row ->
                    val date = runCatching {
                        Instant.fromEpochMilliseconds(row.timestamp)
                            .toLocalDateTime(tz)
                            .date
                    }.getOrNull() ?: return@mapNotNull null
                    val weight = row.maxWeight ?: return@mapNotNull null
                    ExerciseWeightPoint(date, weight)
                }
                ExerciseWeightSeries(rows.first().exerciseId, name, points)
            }

        val result = StatsData(
            totalWorkouts      = totalWorkouts,
            avgDurationMinutes = avgDurationMinutes,
            currentStreak      = currentStreak,
            longestStreak      = longestStreak,
            totalMinutes       = totalMinutes,
            weeklyWorkouts     = weeklyWorkouts,
            exerciseOptions    = exerciseOptions,
            weightSeriesMap    = weightSeriesMap,
            completedDates     = completedDates
        )

        AppCache.stats = result
        result
    }
}