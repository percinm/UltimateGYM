package com.percin.ultimategym.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.percin.ultimategym.database.*
import com.percin.ultimategym.data.backup.FullBackup
import com.percin.ultimategym.data.backup.QrProgram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.*
import kotlin.time.Clock
import kotlin.time.Instant
import com.percin.ultimategym.util.todayDate
import com.percin.ultimategym.data.backup.BackupSupplement

class UltimateGymRepository(private val db: UGDatabase) {
    private val queries = db.ultimateGymQueries

    fun getAllExercises(): Flow<List<Exercise>> {
        return queries.getAllExercises().asFlow().mapToList(Dispatchers.IO)
    }

    /** Yeni egzersizi ekler ve kimligini dondurur. */
    suspend fun insertExercise(name: String): Long = withContext(Dispatchers.IO) {
        db.transactionWithResult {
            queries.insertExercise(name)
            queries.getLastInsertedId().executeAsOne()
        }
    }

    suspend fun deleteExercise(exerciseId: Long) {
        withContext(Dispatchers.IO) {
            db.transaction {
                queries.deleteProgramExercisesByExerciseId(exerciseId)
                queries.deleteExercise(exerciseId)
            }
        }
    }

    suspend fun getAllExercisesOnce(): List<Exercise> = withContext(Dispatchers.IO) {
        queries.getAllExercises().executeAsList()
    }

    suspend fun getAllProgramsOnce() = withContext(Dispatchers.IO) {
        queries.getAllPrograms().executeAsList()
    }

    fun getAllPrograms(): Flow<List<WorkoutProgram>> {
        return queries.getAllPrograms().asFlow().mapToList(Dispatchers.IO)
    }

    fun getActiveProgram(): Flow<WorkoutProgram?> {
        return queries.getActiveProgram().asFlow().mapToOneOrNull(Dispatchers.IO)
    }

    suspend fun setActiveProgram(programId: Long) {
        withContext(Dispatchers.IO) {
            db.transaction {
                queries.deactivateAllPrograms()
                queries.activateProgram(programId)
            }
        }
    }

    suspend fun insertProgram(name: String, isActive: Boolean) {
        withContext(Dispatchers.IO) {
            queries.insertProgram(name, if (isActive) 1L else 0L)
        }
    }

    suspend fun getProgramName(programId: Long): String? {
        return withContext(Dispatchers.IO) {
            queries.getProgramById(programId).executeAsOneOrNull()?.name
        }
    }

    suspend fun renameProgram(programId: Long, newName: String) {
        withContext(Dispatchers.IO) {
            queries.renameProgram(newName, programId)
        }
    }

    suspend fun deleteProgram(programId: Long) {
        withContext(Dispatchers.IO) {
            queries.deleteProgram(programId)
        }
    }

    suspend fun getProgramDays(programId: Long): List<ProgramDay> {
        return withContext(Dispatchers.IO) {
            queries.getProgramDays(programId).executeAsList()
        }
    }

    fun getProgramDaysFlow(programId: Long): Flow<List<ProgramDay>> {
        return queries.getProgramDays(programId).asFlow().mapToList(Dispatchers.IO)
    }

    suspend fun insertProgramDay(programId: Long, dayName: String, dayOrder: Int) {
        withContext(Dispatchers.IO) {
            queries.insertProgramDay(programId, dayName, dayOrder.toLong())
        }
    }

    suspend fun deleteProgramDay(dayId: Long) {
        withContext(Dispatchers.IO) {
            queries.deleteProgramDay(dayId)
        }
    }

    suspend fun updateDayOrder(dayId: Long, newOrder: Int) {
        withContext(Dispatchers.IO) {
            queries.updateDayOrder(newOrder.toLong(), dayId)
        }
    }

    suspend fun renameProgramDay(dayId: Long, newName: String) {
        withContext(Dispatchers.IO) {
            queries.renameProgramDay(newName, dayId)
        }
    }

    suspend fun getProgramExercises(programDayId: Long): List<ProgramExercise> {
        return withContext(Dispatchers.IO) {
            queries.getProgramExercises(programDayId).executeAsList()
        }
    }

    /** Egzersizleri verilen sirayla gunun sonuna ekler. */
    suspend fun addExercisesToDay(programDayId: Long, exerciseIds: List<Long>, sets: Int = 3) {
        withContext(Dispatchers.IO) {
            db.transaction {
                val last = queries.getProgramExercises(programDayId).executeAsList().maxOfOrNull { it.orderIndex } ?: 0L
                exerciseIds.forEachIndexed { i, exerciseId ->
                    queries.insertProgramExercise(programDayId, exerciseId, last + i + 1, sets.toLong())
                }
            }
        }
    }

    suspend fun updateProgramExercise(id: Long, sets: Int) {
        withContext(Dispatchers.IO) {
            queries.updateProgramExercise(sets.toLong(), id)
        }
    }

    suspend fun deleteProgramExercise(programExerciseId: Long) {
        withContext(Dispatchers.IO) {
            queries.deleteProgramExercise(programExerciseId)
        }
    }

    suspend fun upsertProgramExerciseSet(programExerciseId: Long, setNumber: Int, weight: Double?, reps: Int?) {
        withContext(Dispatchers.IO) {
            queries.upsertProgramExerciseSet(programExerciseId, setNumber.toLong(), weight, reps?.toLong())
        }
    }

    suspend fun getProgramExerciseSets(programExerciseId: Long): List<ProgramExerciseSet> {
        return withContext(Dispatchers.IO) {
            queries.getProgramExerciseSets(programExerciseId).executeAsList()
        }
    }

    /** Birden cok program egzersizinin setlerini tek seferde okur. */
    suspend fun getProgramExerciseSets(programExerciseIds: List<Long>): Map<Long, List<ProgramExerciseSet>> =
        withContext(Dispatchers.IO) {
            db.transactionWithResult {
                programExerciseIds.associateWith { queries.getProgramExerciseSets(it).executeAsList() }
            }
        }

    suspend fun deleteProgramExerciseSets(programExerciseId: Long) {
        withContext(Dispatchers.IO) {
            queries.deleteProgramExerciseSets(programExerciseId)
        }
    }

    suspend fun updateProgramExerciseOrder(programExerciseId: Long, orderIndex: Int) {
        withContext(Dispatchers.IO) {
            queries.updateProgramExerciseOrder(orderIndex.toLong(), programExerciseId)
        }
    }

    /** Yeni oturumu acar ve kimligini dondurur. */
    suspend fun startSession(startTime: Long, note: String?): Long = withContext(Dispatchers.IO) {
        db.transactionWithResult {
            queries.startSession(startTime, note)
            queries.getLastInsertedId().executeAsOne()
        }
    }

    suspend fun endSession(sessionId: Long, endTime: Long) {
        withContext(Dispatchers.IO) {
            queries.endSession(endTime, sessionId)
        }
    }

    data class FinishedExercise(val programExerciseId: Long, val sets: List<FinishedSet>)
    data class FinishedSet(val weight: Double?, val reps: Int?)

    /** Tamamlanan setleri sonraki antrenman icin kaydeder ve seansi kapatir; tek transaction. */
    suspend fun finishWorkout(sessionId: Long?, endTime: Long, exercises: List<FinishedExercise>) {
        withContext(Dispatchers.IO) {
            db.transaction {
                exercises.forEach { ex ->
                    queries.updateProgramExercise(ex.sets.size.toLong(), ex.programExerciseId)
                    ex.sets.forEachIndexed { i, set ->
                        queries.upsertProgramExerciseSet(
                            ex.programExerciseId, (i + 1).toLong(), set.weight, set.reps?.toLong()
                        )
                    }
                }
                if (sessionId != null) queries.endSession(endTime, sessionId)
            }
        }
    }

    suspend fun logSet(
        sessionId: Long,
        exerciseId: Long,
        programExerciseId: Long,
        setNumber: Int,
        weight: Double?,
        reps: Int?,
        performanceIndicator: Int,
        timestamp: Long
    ) {
        withContext(Dispatchers.IO) {
            queries.logSet(
                sessionId, exerciseId, programExerciseId,
                setNumber.toLong(), weight, reps?.toLong(),
                performanceIndicator.toLong(), timestamp
            )
        }
    }

    data class ResumableWorkout(val session: WorkoutSession, val logs: List<WorkoutSetLog>)

    /**
     * Uygulama kapaninca acik (endTime = NULL) kalan antrenmani bulur.
     * Son aktiviteden beri maxAgeMs gecmediyse ve bugun basladiysa devam ettirilir.
     * Digerleri kapatilir: set kaydi yoksa silinir, varsa son setin zamaniyla bitirilir.
     */
    suspend fun findResumableSession(todayStr: String, maxAgeMs: Long): ResumableWorkout? =
        withContext(Dispatchers.IO) {
            val tz  = TimeZone.currentSystemDefault()
            val now = Clock.System.now().toEpochMilliseconds()
            var result: ResumableWorkout? = null

            for ((i, session) in queries.getOpenSessions().executeAsList().withIndex()) {
                val logs = queries.getSetLogsForSession(session.id).executeAsList()
                val lastActivity = maxOf(session.startTime, logs.maxOfOrNull { it.timestamp } ?: 0L)
                val startDate = Instant.fromEpochMilliseconds(session.startTime)
                    .toLocalDateTime(tz).date.toString()
                val resumable = i == 0 && now - lastActivity <= maxAgeMs && startDate == todayStr

                if (resumable) {
                    result = ResumableWorkout(session, logs)
                } else if (logs.isEmpty()) {
                    queries.deleteSession(session.id)
                } else {
                    queries.endSession(lastActivity, session.id)
                }
            }
            result
        }

    /** Verilen gunde baslayip bitmis antrenman seanslari. */
    suspend fun getCompletedSessionsForDate(date: LocalDate): List<WorkoutSession> =
        withContext(Dispatchers.IO) {
            val tz    = TimeZone.currentSystemDefault()
            val start = date.atStartOfDayIn(tz).toEpochMilliseconds()
            val end   = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(tz).toEpochMilliseconds()
            queries.getCompletedSessionsBetween(start, end).executeAsList().map {
                WorkoutSession(it.id, it.startTime, it.endTime, it.note)
            }
        }

    suspend fun deleteSetLog(sessionId: Long, programExerciseId: Long, setNumber: Int) {
        withContext(Dispatchers.IO) {
            queries.deleteSetLog(sessionId, programExerciseId, setNumber.toLong())
        }
    }

    suspend fun getCalendarEntriesForMonth(monthPrefix: String): List<CalendarEntry> {
        return withContext(Dispatchers.IO) {
            queries.getCalendarEntriesForMonth(monthPrefix).executeAsList()
        }
    }

    /** Bu aydan istenen aya kadar eksik gunleri doldurur; mevcut kayitlara dokunmaz. */
    suspend fun generateCalendarForMonth(programId: Long, year: Int, month: Int) =
        buildCalendar(programId, year, month, deleteFirst = false)

    /** Yarindan sonraki planli gunleri siler; istenen aya ve daha once planlanmis son aya kadar yeniden kurar. */
    suspend fun regenerateCalendarFromDate(programId: Long, year: Int, month: Int) =
        buildCalendar(programId, year, month, deleteFirst = true)

    /**
     * Bir kayittan sonraki gunun sirasi. Atlanan gunun antrenmani ertesi gune kalir.
     * Kayit yoksa ya da gunu programda bulunmuyorsa null.
     */
    private fun indexAfter(entry: CalendarEntry?, days: List<ProgramDay>): Int? {
        val index = days.indexOfFirst { it.id == entry?.programDayId }
        return when {
            entry == null || index == -1           -> null
            entry.status == CalendarStatus.SKIPPED -> index
            else                                   -> (index + 1) % days.size
        }
    }

    /** Verilen tarihten sonraki planli gunlere, startIndex'ten baslayarak sirayla antrenman atar. */
    private fun reassignFuturePlanned(date: String, days: List<ProgramDay>, startIndex: Int) {
        queries.getFuturePlannedEntries(date).executeAsList().forEachIndexed { i, entry ->
            queries.setCalendarEntryProgramDay(days[(startIndex + i) % days.size].id, entry.date)
        }
    }

    private suspend fun buildCalendar(programId: Long, year: Int, month: Int, deleteFirst: Boolean) {
        withContext(Dispatchers.IO) {
            db.transaction {
                val days = queries.getProgramDays(programId).executeAsList()
                if (days.isEmpty()) return@transaction

                val today      = todayDate()
                val rangeStart = LocalDate(today.year, today.month, 1)
                var lastMonth  = maxOf(rangeStart, LocalDate(year, month, 1))

                if (deleteFirst) {
                    queries.getFuturePlannedEntries(today.toString()).executeAsList().lastOrNull()?.let {
                        val planned = LocalDate.parse(it.date)
                        lastMonth = maxOf(lastMonth, LocalDate(planned.year, planned.month, 1))
                    }
                    val tomorrow = today.plus(1, DateTimeUnit.DAY)
                    queries.deleteFuturePlannedEntriesFrom(fromDate = tomorrow.toString())
                }
                val rangeEnd = lastMonth.plus(1, DateTimeUnit.MONTH)

                val lastEntry = queries.getLastEntryBeforeDate(programId, rangeStart.toString())
                    .executeAsOneOrNull()

                var dayIndex = indexAfter(lastEntry, days) ?: 0

                var current = rangeStart
                while (current < rangeEnd) {
                    val dateStr  = current.toString()
                    val existing = queries.getCalendarEntryByDate(dateStr).executeAsOneOrNull()
                    if (existing == null) {
                        if (current >= today) {
                            queries.insertCalendarEntry(dateStr, programId, days[dayIndex % days.size].id, CalendarStatus.PLANNED)
                        }
                        dayIndex++
                    } else {
                        dayIndex = indexAfter(existing, days) ?: (dayIndex + 1)
                    }
                    current = current.plus(1, DateTimeUnit.DAY)
                }
            }
        }
    }

    /** status: [CalendarStatus] degerlerinden biri. */
    suspend fun setCalendarEntryStatus(date: String, status: Long) {
        withContext(Dispatchers.IO) {
            queries.setCalendarEntryStatus(status, date)
        }
    }

    suspend fun getCalendarEntryByDate(date: String) = withContext(Dispatchers.IO) {
        queries.getCalendarEntryByDate(date).executeAsOneOrNull()
    }

    suspend fun markDayAsRestAndShift(date: String) {
        withContext(Dispatchers.IO) {
            db.transaction {
                val skippedEntry = queries.getCalendarEntryByDate(date).executeAsOneOrNull()
                    ?: return@transaction
                val programId = skippedEntry.programId
                val allDays   = queries.getProgramDays(programId).executeAsList()
                if (allDays.isEmpty()) return@transaction

                queries.setCalendarEntryStatus(CalendarStatus.SKIPPED, date)

                val thisDayIndex = allDays.indexOfFirst { it.id == skippedEntry.programDayId }
                if (thisDayIndex == -1) return@transaction

                reassignFuturePlanned(date, allDays, thisDayIndex)
            }
        }
    }

    suspend fun revertDayToPlanned(date: String) {
        withContext(Dispatchers.IO) {
            db.transaction {
                val entry = queries.getCalendarEntryByDate(date).executeAsOneOrNull()
                    ?: return@transaction
                val programId = entry.programId
                val allDays   = queries.getProgramDays(programId).executeAsList()
                if (allDays.isEmpty()) return@transaction

                val prevEntry = queries.getLastEntryBeforeDate(programId, date).executeAsOneOrNull()
                val correctDayIndex = indexAfter(prevEntry, allDays) ?: 0

                queries.setCalendarEntryProgramDay(allDays[correctDayIndex].id, date)
                queries.setCalendarEntryStatus(CalendarStatus.PLANNED, date)

                reassignFuturePlanned(date, allDays, correctDayIndex + 1)
            }
        }
    }

    suspend fun getTodayExercisesForProgram(date: String): List<TodayExerciseRow> {
        AppCache.checkAndEvict()
        AppCache.todayExercises?.let { return it }

        val result = withContext(Dispatchers.IO) {
            queries.getTodayExercisesForProgram(date).executeAsList().map { row ->
                TodayExerciseRow(
                    programExerciseId = row.programExerciseId,
                    exerciseId        = row.exerciseId,
                    exerciseName      = row.exerciseName,
                    orderIndex        = row.orderIndex,
                    programDayId      = row.programDayId,
                    dayName           = row.dayName,
                    sets              = row.sets
                )
            }
        }
        AppCache.todayExercises = result
        return result
    }

    suspend fun getTodayProgramDay(date: String) =
        withContext(Dispatchers.IO) {
            queries.getTodayProgramDay(date).executeAsOneOrNull()
        }

    suspend fun assignDayToDate(date: String, newProgramDayId: Long) {
        withContext(Dispatchers.IO) {
            queries.setCalendarEntryProgramDay(newProgramDayId, date)
        }
    }

    /**
     * Gecmiste planli kalan gunleri kapatir: dinlenme gunu tamamlandi, antrenman gunu atlandi olur.
     * Her atlanan gun, sonraki planli gunlerin antrenmanini bir gun kaydirir. Kaydirmalar bellekte
     * birikir; her gune en fazla bir kez, son haliyle yazilir.
     */
    suspend fun markMissedDaysAsRest() {
        withContext(Dispatchers.IO) {
            db.transaction {
                val missed = queries.getPastPlannedEntries(todayDate().toString()).executeAsList()
                if (missed.isEmpty()) return@transaction
                val planned = missed + queries.getFuturePlannedEntries(missed.last().date).executeAsList()

                val daysByProgram = mutableMapOf<Long, List<ProgramDay>>()
                var cycle  = emptyList<ProgramDay>()
                var offset = 0

                planned.forEachIndexed { i, entry ->
                    val dayId = if (cycle.isEmpty()) entry.programDayId else cycle[(i + offset) % cycle.size].id
                    if (dayId != entry.programDayId) queries.setCalendarEntryProgramDay(dayId, entry.date)
                    if (i >= missed.size) return@forEachIndexed

                    if (queries.getProgramDayById(dayId).executeAsOneOrNull()?.isRestDay == true) {
                        queries.setCalendarEntryStatus(CalendarStatus.COMPLETED, entry.date)
                        return@forEachIndexed
                    }
                    val days = daysByProgram.getOrPut(entry.programId) {
                        queries.getProgramDays(entry.programId).executeAsList()
                    }
                    if (days.isEmpty()) return@forEachIndexed
                    queries.setCalendarEntryStatus(CalendarStatus.SKIPPED, entry.date)

                    val index = days.indexOfFirst { it.id == dayId }
                    if (index != -1) {
                        cycle  = days
                        offset = index - (i + 1)
                    }
                }
            }
        }
    }

    suspend fun getAllSupplementsOnce() = withContext(Dispatchers.IO) {
        queries.getAllSupplementsIncludeInactive().executeAsList()
    }

    private class ImportedDay(val name: String, val exercises: List<ImportedExercise?>)
    private class ImportedExercise(val exerciseId: Long, val sets: List<FinishedSet>)

    /** Egzersizi ada gore bulur, yoksa ekler. Transaction icinde cagrilmali. */
    private inner class ExerciseResolver {
        private val ids = queries.getAllExercises().executeAsList()
            .associateTo(mutableMapOf()) { it.name.trim().lowercase() to it.id }

        fun idFor(name: String): Long = ids.getOrPut(name.trim().lowercase()) {
            queries.insertExercise(name.trim())
            queries.getLastInsertedId().executeAsOne()
        }
    }

    /** Pasif bir programi gunleri ve setleriyle ekler. null egzersizler atlanir ama sirada yer tutar. */
    private fun insertProgramTree(name: String, days: List<ImportedDay>) {
        queries.insertProgram(name, isActive = 0L)
        val programId = queries.getLastInsertedId().executeAsOne()

        days.forEachIndexed { dayIndex, day ->
            queries.insertProgramDay(programId, day.name, (dayIndex + 1).toLong())
            val dayId = queries.getLastInsertedId().executeAsOne()

            day.exercises.forEachIndexed exercises@{ exIndex, exercise ->
                if (exercise == null) return@exercises
                val setCount = if (exercise.sets.isEmpty()) 3 else exercise.sets.size
                queries.insertProgramExercise(dayId, exercise.exerciseId, (exIndex + 1).toLong(), setCount.toLong())
                val programExerciseId = queries.getLastInsertedId().executeAsOne()

                exercise.sets.forEachIndexed { setIndex, set ->
                    queries.upsertProgramExerciseSet(
                        programExerciseId, (setIndex + 1).toLong(), set.weight, set.reps?.toLong()
                    )
                }
            }
        }
    }

    /** QR'dan gelen programi ekler; yarida kesilirse hicbir sey yazilmaz. */
    suspend fun importQrProgram(qrProgram: QrProgram) = withContext(Dispatchers.IO) {
        db.transaction {
            val exercises = ExerciseResolver()
            insertProgramTree(qrProgram.n, qrProgram.d.map { day ->
                ImportedDay(day.n, day.e.map { ex ->
                    ImportedExercise(exercises.idFor(ex.n), ex.s.orEmpty().map { FinishedSet(it.w, it.r) })
                })
            })
        }
    }

    /**
     * Yedegi mevcut verilere ekler; yarida kesilirse hicbir sey yazilmaz.
     * Eklenen takviyeleri yeni kimlikleriyle dondurur.
     */
    suspend fun mergeBackup(
        backup: FullBackup,
        programNames: Map<Long, String>,
        includeSupplements: Boolean
    ): Map<Long, SupplementInput> = withContext(Dispatchers.IO) {
        db.transactionWithResult {
            val resolver      = ExerciseResolver()
            val exerciseIdMap = backup.exercises.associate { it.id to resolver.idFor(it.name) }

            backup.programs.forEach { program ->
                val name = programNames[program.id]?.takeIf { it.isNotBlank() } ?: program.name
                insertProgramTree(name, program.days.map { day ->
                    ImportedDay(day.dayName, day.exercises.map { ex ->
                        exerciseIdMap[ex.exerciseId]?.let { id ->
                            ImportedExercise(id, ex.lastSets.orEmpty().map { FinishedSet(it.weight, it.reps) })
                        }
                    })
                })
            }

            if (includeSupplements) insertMissingSupplements(backup.supplements) else emptyMap()
        }
    }

    /** Silinmis takviyeleri ve uygulamada ayni adla zaten bulunanlari atlar. */
    private fun insertMissingSupplements(supplements: List<BackupSupplement>): Map<Long, SupplementInput> {
        val existing = queries.getAllSupplements().executeAsList().map { it.name.trim().lowercase() }.toSet()
        return supplements
            .filter { it.isActive && it.name.trim().lowercase() !in existing }
            .associate { supplement ->
                val input = supplement.toInput()
                queries.insertSupplement(input)
                queries.getLastInsertedId().executeAsOne() to input
            }
    }
}
