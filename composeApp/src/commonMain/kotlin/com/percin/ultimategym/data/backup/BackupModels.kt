package com.percin.ultimategym.data.backup

import kotlinx.serialization.Serializable
import com.percin.ultimategym.data.SupplementInput

@Serializable
data class BackupSetData(
    val weight: Double?,
    val reps: Int?
)

@Serializable
data class BackupExercise(val id: Long, val name: String)

@Serializable
data class BackupProgramExercise(
    val id: Long, val programDayId: Long, val exerciseId: Long,
    val orderIndex: Int,
    val lastSets: List<BackupSetData>? = null
)

@Serializable
data class BackupProgramDay(
    val id: Long, val programId: Long, val dayName: String,
    val dayOrder: Int, val isCompleted: Boolean,
    val exercises: List<BackupProgramExercise>
)

@Serializable
data class BackupProgram(
    val id: Long, val name: String, val isActive: Boolean,
    val days: List<BackupProgramDay>
)

@Serializable
data class BackupSupplement(
    val id: Long, val name: String, val dosage: String?,
    val unit: String?, val colorTag: String,
    val morning: Boolean, val noon: Boolean, val evening: Boolean,
    val repeatType: String, val notes: String?,
    val isActive: Boolean, val reminderHour: Int?, val reminderMinute: Int?
) {
    /** Dosya elle degistirilmis olabilir: gecersiz saat hatirlaticisiz, gecersiz aralik her gun sayilir. */
    fun toInput(): SupplementInput {
        val hour = reminderHour?.takeIf { it in 0..23 }
        return SupplementInput(
            name           = name,
            dosage         = dosage,
            unit           = unit,
            colorTag       = colorTag,
            morning        = morning,
            noon           = noon,
            evening        = evening,
            intervalDays   = repeatType.toIntOrNull()?.takeIf { it in 1..365 } ?: 1,
            notes          = notes,
            reminderHour   = hour,
            reminderMinute = if (hour == null) null else reminderMinute?.takeIf { it in 0..59 } ?: 0
        )
    }
}

@Serializable
data class FullBackup(
    val version: Int = 2,
    val exportedAt: Long,
    val deviceName: String,
    val exercises: List<BackupExercise>,
    val programs: List<BackupProgram>,
    val supplements: List<BackupSupplement>
)