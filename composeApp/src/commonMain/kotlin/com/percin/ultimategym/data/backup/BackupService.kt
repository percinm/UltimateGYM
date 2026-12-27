package com.percin.ultimategym.data.backup

import com.percin.ultimategym.data.AppCache
import com.percin.ultimategym.data.UltimateGymRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import com.percin.ultimategym.util.twoDigits
import com.percin.ultimategym.data.SupplementInput
import kotlinx.coroutines.NonCancellable

class BackupService(
    private val repository: UltimateGymRepository,
    private val fileSharingHandler: FileSharingHandler
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    // The handler is called on the caller's (main) thread because it presents system UI.
    suspend fun exportAndShare(deviceName: String, shareTitle: String) =
        fileSharingHandler.shareJsonFile(backupFileName(), encodeBackup(deviceName), shareTitle)

    /** Returns false if the user cancels the file browser. */
    suspend fun exportToFile(deviceName: String): Boolean =
        fileSharingHandler.saveJsonFile(backupFileName(), encodeBackup(deviceName))

    private suspend fun encodeBackup(deviceName: String): String = withContext(Dispatchers.IO) {
        json.encodeToString(buildBackup(deviceName))
    }

    private fun backupFileName(): String {
        val now   = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val stamp = "${now.year}${now.month.number.twoDigits()}${now.day.twoDigits()}_" +
                "${now.hour.twoDigits()}${now.minute.twoDigits()}"
        return "ultimategym_backup_$stamp.json"
    }

    private suspend fun buildBackup(deviceName: String): FullBackup {
        val exercises   = repository.getAllExercisesOnce()
        val programs    = repository.getAllProgramsOnce()
        val supplements = repository.getAllSupplementsOnce()

        return FullBackup(
            version    = 2,
            exportedAt = Clock.System.now().toEpochMilliseconds(),
            deviceName = deviceName,
            exercises  = exercises.map { BackupExercise(it.id, it.name) },
            programs   = programs.map { prog ->
                val days = repository.getProgramDays(prog.id)
                BackupProgram(
                    id       = prog.id,
                    name     = prog.name,
                    isActive = prog.isActive != 0L,
                    days     = days.map { day ->
                        BackupProgramDay(
                            id          = day.id,
                            programId   = day.programId,
                            dayName     = day.dayName,
                            dayOrder    = day.dayOrder.toInt(),
                            isCompleted = day.isCompleted != 0L,
                            exercises = repository.getProgramExercises(day.id).map { pe ->
                                val peSets = repository.getProgramExerciseSets(pe.id)
                                BackupProgramExercise(
                                    id           = pe.id,
                                    programDayId = pe.programDayId,
                                    exerciseId   = pe.exerciseId,
                                    orderIndex   = pe.orderIndex.toInt(),
                                    lastSets     = peSets.takeIf { it.isNotEmpty() }
                                        ?.map { BackupSetData(it.weight, it.reps?.toInt()) }
                                )
                            }
                        )
                    }
                )
            },
            supplements = supplements.map { s ->
                BackupSupplement(
                    id             = s.id,             name           = s.name,
                    dosage         = s.dosage,         unit           = s.unit,
                    colorTag       = s.colorTag,       morning        = s.morning != 0L,
                    noon           = s.noon != 0L,     evening        = s.evening != 0L,
                    repeatType     = s.repeatType,
                    notes          = s.notes,          isActive       = s.isActive != 0L,
                    reminderHour   = s.reminderHour?.toInt(),
                    reminderMinute = s.reminderMinute?.toInt()
                )
            }
        )
    }

    suspend fun pickAndParseBackup(fileNotSelectedMsg: String): Result<FullBackup> = runCatching {
        val text = fileSharingHandler.pickJsonFile() ?: error(fileNotSelectedMsg)
        withContext(Dispatchers.IO) {
            json.decodeFromString<FullBackup>(text)
        }
    }

    /**
     * [scheduleReminder] is called for each restored supplement. Not cancellable: leaving the
     * screen midway must not leave supplements in the database without their reminders.
     */
    suspend fun restore(
        backup: FullBackup,
        programNames: Map<Long, String>,
        includeSupplements: Boolean,
        scheduleReminder: (supplementId: Long, SupplementInput) -> Unit
    ): Result<Unit> = runCatching {
        withContext(NonCancellable + Dispatchers.IO) {
            val restored = repository.mergeBackup(backup, programNames, includeSupplements)
            AppCache.invalidateTodayExercises()
            AppCache.programsLoaded = false
            restored.forEach { (id, input) -> scheduleReminder(id, input) }
        }
    }
}