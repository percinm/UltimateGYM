package com.percin.ultimategym.ui.screens

import androidx.compose.runtime.*
import com.percin.ultimategym.audio.AudioPlayer
import com.percin.ultimategym.data.AppCache
import com.percin.ultimategym.data.AppSettings
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.health.HeartRateReader
import com.percin.ultimategym.notification.WorkoutNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import com.percin.ultimategym.util.toWeightOrNull
import com.percin.ultimategym.util.toWeightText
import kotlinx.coroutines.Job

/** [id] ProgramExercise kimligidir; ayni hareket bir gunde birden cok kez bulunabilir. */
@Immutable
data class WorkoutExerciseUiModel(
    val id: Long,
    val name: String,
    val exerciseId: Long,
    val sets: Int
)

@Immutable
data class SetLogData(
    val isCompleted: Boolean = false,
    val weight: String = "",
    val reps: String = ""
)

data class WorkoutSummaryData(
    val durationSeconds: Long,
    val totalVolumeKg: Double,
    val completedExercisesCount: Int
)

class WorkoutState(
    private val scope: CoroutineScope,
    private val audioPlayer: AudioPlayer,
    private val notificationManager: WorkoutNotificationManager? = null,
    private val settings: AppSettings? = null,
    private val heartRateReader: HeartRateReader? = null
) {
    var repository: UltimateGymRepository? = null
    var currentSessionId by mutableStateOf<Long?>(null)

    var isWorkoutActive  by mutableStateOf(false)
    var workoutStartTime by mutableStateOf<Long?>(null)
    var workoutEndTime   by mutableStateOf<Long?>(null)

    var isResting   by mutableStateOf(false)
    var restEndTime by mutableStateOf(0L)

    var restMinutes     by mutableStateOf(settings?.getRestMinutes() ?: 2)
    var restSeconds     by mutableStateOf(settings?.getRestSeconds() ?: 30)
    var pickerResetKey  by mutableStateOf(0)

    val exercises   = mutableStateListOf<WorkoutExerciseUiModel>()
    /** Listeler degistirilmez, her duzenlemede yenisi konur: degismeyen kartlar yeniden cizilmez. */
    val setProgress = mutableStateMapOf<Long, List<SetLogData>>()
    var activeExerciseIndex by mutableStateOf(0)

    var showWorkoutSummary  by mutableStateOf(false)
    var lastWorkoutSummary  by mutableStateOf<WorkoutSummaryData?>(null)

    var loadedForDate    by mutableStateOf("")
    var loadedForVersion by mutableStateOf(-1)
    val skippedExerciseIds  = mutableStateSetOf<Long>()
    private val originalPositions = mutableMapOf<Long, Int>()
    var restStartHr by mutableStateOf<Int?>(null)
    var restEndHr   by mutableStateOf<Int?>(null)

    private var restTimerJob: Job? = null

    private companion object {
        const val RESUME_LIMIT_MS = 6L * 60 * 60 * 1000   // son aktiviteden sonra 6 saat
    }

    private fun firstIncompleteIndexOrNull(): Int? = exercises.indexOfFirst { exercise ->
        exercise.id !in skippedExerciseIds && setProgress[exercise.id]?.any { !it.isCompleted } == true
    }.takeIf { it != -1 }

    private fun firstIncompleteIndex(): Int =
        firstIncompleteIndexOrNull() ?: exercises.lastIndex.coerceAtLeast(0)

    /** Karti acar; antrenmanda acik karta dokunulursa ilk tamamlanmamis egzersize gecer. */
    fun selectExercise(index: Int) {
        activeExerciseIndex = if (isWorkoutActive && index == activeExerciseIndex) {
            firstIncompleteIndexOrNull() ?: index
        } else index
    }

    /** Tek bir seti degistirir ve egzersizin yeni set listesini dondurur; set yoksa null. */
    private inline fun updateSet(exerciseId: Long, setIndex: Int, change: (SetLogData) -> SetLogData): List<SetLogData>? {
        val sets = setProgress[exerciseId] ?: return null
        if (setIndex !in sets.indices) return null
        return sets.toMutableList()
            .also { it[setIndex] = change(it[setIndex]) }
            .also { setProgress[exerciseId] = it }
    }

    fun skipExercise(exerciseId: Long) {
        val currentIndex = exercises.indexOfFirst { it.id == exerciseId }
        if (currentIndex == -1) return

        if (exerciseId !in originalPositions) originalPositions[exerciseId] = currentIndex

        exercises.add(exercises.removeAt(currentIndex))
        skippedExerciseIds.add(exerciseId)

        scope.launch {
            delay(50.milliseconds)
            activeExerciseIndex = firstIncompleteIndex()
        }
    }

    fun unskipExercise(exerciseId: Long) {
        val currentIndex = exercises.indexOfFirst { it.id == exerciseId }
        if (currentIndex == -1) return

        val originalIndex = originalPositions[exerciseId] ?: return

        val exercise    = exercises.removeAt(currentIndex)
        val targetIndex = originalIndex.coerceIn(0, exercises.size)
        exercises.add(targetIndex, exercise)

        skippedExerciseIds.remove(exerciseId)
        originalPositions.remove(exerciseId)

        activeExerciseIndex = targetIndex
    }

    suspend fun initializeExercises(newExercises: List<WorkoutExerciseUiModel>) {
        // Once oku, sonra tek seferde goster (launch yok): devam ettirme verisi arkadan gelen yuklemeyle ezilmesin.
        val savedSets = if (newExercises.isEmpty()) emptyMap()
        else repository?.getProgramExerciseSets(newExercises.map { it.id }).orEmpty()

        exercises.clear()
        exercises.addAll(newExercises)
        setProgress.clear()
        showWorkoutSummary = false
        skippedExerciseIds.clear()
        originalPositions.clear()

        newExercises.forEach { exercise ->
            val saved = savedSets[exercise.id].orEmpty()
            setProgress[exercise.id] = List(exercise.sets) { i -> saved.getOrNull(i).let { loggedSet(it?.weight, it?.reps) } }
        }
        activeExerciseIndex = firstIncompleteIndex()
    }

    private fun loggedSet(weight: Double?, reps: Long?, isCompleted: Boolean = false) =
        SetLogData(isCompleted, weight?.toWeightText().orEmpty(), reps?.toString().orEmpty())

    /** Uygulama kapanirken yarim kalan antrenman varsa (sureyi asmadiysa) kaldigi yerden surdurur. */
    suspend fun tryResume(todayStr: String) {
        if (isWorkoutActive || exercises.isEmpty()) return
        val resumable = repository?.findResumableSession(todayStr, RESUME_LIMIT_MS) ?: return

        val logsByPe = resumable.logs.groupBy { it.programExerciseId }

        exercises.forEach { ex ->
            val logs = logsByPe[ex.id] ?: return@forEach
            val sets = (setProgress[ex.id] ?: return@forEach).toMutableList()
            val latestBySet = logs.associateBy { it.setNumber.toInt() }

            val maxSet = latestBySet.keys.max()
            while (sets.size < maxSet) {
                sets.add(sets.lastOrNull()?.copy(isCompleted = false) ?: SetLogData())
            }
            latestBySet.forEach { (n, log) ->
                if (n >= 1) sets[n - 1] = loggedSet(log.weight, log.reps, isCompleted = true)
            }
            setProgress[ex.id] = sets
        }

        currentSessionId    = resumable.session.id
        workoutStartTime    = resumable.session.startTime
        workoutEndTime      = null
        isWorkoutActive     = true
        showWorkoutSummary  = false
        pickerResetKey++
        activeExerciseIndex = firstIncompleteIndex()
    }

    fun updateSetWeight(exerciseId: Long, setIndex: Int, weight: String) {
        updateSet(exerciseId, setIndex) { it.copy(weight = weight) }
    }

    fun updateSetReps(exerciseId: Long, setIndex: Int, reps: String) {
        updateSet(exerciseId, setIndex) { it.copy(reps = reps) }
    }

    fun toggleSet(exerciseId: Long, setIndex: Int, isChecked: Boolean) {
        val updated = updateSet(exerciseId, setIndex) { it.copy(isCompleted = isChecked) } ?: return

        if (isChecked && skippedExerciseIds.contains(exerciseId)) {
            unskipExercise(exerciseId)
        }

        if (isChecked) {
            val setData = updated[setIndex]
            scope.launch {
                val sessionId        = currentSessionId ?: return@launch
                val actualExerciseId = exercises.find { it.id == exerciseId }?.exerciseId
                if (actualExerciseId != null) {
                    repository?.logSet(
                        sessionId            = sessionId,
                        exerciseId           = actualExerciseId,
                        programExerciseId    = exerciseId,
                        setNumber            = setIndex + 1,
                        weight               = setData.weight.toWeightOrNull(),
                        reps                 = setData.reps.toIntOrNull(),
                        performanceIndicator = 0,
                        timestamp            = Clock.System.now().toEpochMilliseconds()
                    )
                }
            }

            if (isWorkoutActive && !isResting && settings?.getAutoStartRest() != false) {
                startRest()
            }
        } else {
            // Isaret geri alindi: logu da sil, yoksa devam ettirmede set tamamlanmis gorunur.
            scope.launch {
                val sessionId = currentSessionId ?: return@launch
                repository?.deleteSetLog(sessionId, exerciseId, setIndex + 1)
            }
        }

        scope.launch {
            delay(300.milliseconds)
            activeExerciseIndex = if (isChecked && updated.all { it.isCompleted }) {
                firstIncompleteIndex()
            } else {
                exercises.indexOfFirst { it.id == exerciseId }.takeIf { it != -1 }
                    ?: activeExerciseIndex
            }
        }
    }

    fun startWorkout() {
        pickerResetKey++
        val startTime      = Clock.System.now().toEpochMilliseconds()
        isWorkoutActive    = true
        workoutStartTime   = startTime
        workoutEndTime     = null
        showWorkoutSummary = false

        scope.launch { currentSessionId = repository?.startSession(startTime, null) }
    }

    fun stopWorkout() {
        stopRest()

        val duration = getElapsedWorkoutTime()
        val endTime  = Clock.System.now().toEpochMilliseconds()
        val finished = exercises.mapNotNull { exercise ->
            setProgress[exercise.id]?.filter { it.isCompleted }?.takeIf { it.isNotEmpty() }?.let { sets ->
                UltimateGymRepository.FinishedExercise(
                    exercise.id,
                    sets.map { UltimateGymRepository.FinishedSet(it.weight.toWeightOrNull(), it.reps.toIntOrNull()) }
                )
            }
        }
        val totalVolume = finished.sumOf { exercise -> exercise.sets.sumOf { (it.weight ?: 0.0) * (it.reps ?: 0) } }

        lastWorkoutSummary = WorkoutSummaryData(duration, totalVolume, finished.size)
        showWorkoutSummary = true
        isWorkoutActive    = false
        workoutEndTime     = endTime

        scope.launch {
            repository?.finishWorkout(currentSessionId, endTime, finished)
            currentSessionId = null
            AppCache.invalidateTodayExercises()
        }
    }

    fun startRest() {
        val durationSeconds = (restMinutes * 60) + restSeconds
        if (durationSeconds <= 0) return

        restTimerJob?.cancel()

        restEndTime = Clock.System.now().toEpochMilliseconds() + (durationSeconds * 1000L)
        isResting   = true

        restEndHr = null
        scope.launch {
            restStartHr = heartRateReader?.getLatestHeartRate()
        }

        notificationManager?.setOnSkipRest { stopRest() }

        if (settings?.getRestNotificationEnabled() != false) {
            notificationManager?.startRestNotification(restEndTime)
        }

        restTimerJob = scope.launch {
            while (isResting) {
                val remaining = restEndTime - Clock.System.now().toEpochMilliseconds()
                if (remaining <= 0) {
                    if (settings?.getRestSoundEnabled() != false) {
                        audioPlayer.playSound()
                    }
                    isResting = false
                    notificationManager?.stopRestNotification()
                    break
                }
                // Tek uzun bekleme yapilmaz: telefon uyurken gecikme durur, kalan sure saatten okunmali.
                delay(remaining.coerceAtMost(500L).milliseconds)
            }
        }
    }

    fun stopRest() {
        restTimerJob?.cancel()
        restTimerJob = null
        isResting = false
        scope.launch {
            restEndHr = heartRateReader?.getLatestHeartRate()
        }
        notificationManager?.stopRestNotification()
    }

    fun getElapsedWorkoutTime(): Long {
        val start = workoutStartTime ?: return 0L
        val end   = if (isWorkoutActive) Clock.System.now().toEpochMilliseconds() else (workoutEndTime ?: start)
        return (end - start) / 1000
    }

    fun getRemainingRestTime(): Long {
        if (!isResting) return 0L
        return ((restEndTime - Clock.System.now().toEpochMilliseconds()) / 1000).coerceAtLeast(0L)
    }

    fun addSet(exerciseId: Long) {
        val sets = setProgress[exerciseId] ?: return
        setProgress[exerciseId] = sets + (sets.lastOrNull()?.copy(isCompleted = false) ?: SetLogData())
    }

    fun removeLastSet(exerciseId: Long) {
        val sets = setProgress[exerciseId] ?: return
        if (sets.size <= 1 || sets.last().isCompleted) return
        setProgress[exerciseId] = sets.dropLast(1)
    }
}