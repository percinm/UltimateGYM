package com.percin.ultimategym.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.AppCache
import com.percin.ultimategym.data.CalendarStatus
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.i18n.LocalStrings
import com.percin.ultimategym.ui.components.RestDurationWheels
import com.percin.ultimategym.ui.theme.appColors
import com.percin.ultimategym.util.formatClock
import com.percin.ultimategym.util.formatDuration
import com.percin.ultimategym.util.todayDate
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.percin.ultimategym.util.withDecimalSeparator

@Composable
fun WorkoutScreen(
    repository: UltimateGymRepository?,
    workoutState: WorkoutState
) {
    val s = LocalStrings.current
    val colors      = appColors()
    val scope       = rememberCoroutineScope()

    workoutState.repository = repository

    val activeProgramFlow = remember(repository) { repository?.getActiveProgram() }
    val activeProgram     = activeProgramFlow?.collectAsState(initial = null)?.value

    val todayStr = remember { todayDate().toString() }

    val currentProgramVersion = AppCache.programVersion

    var activeDayName    by remember { mutableStateOf("") }
    var isLoading        by remember { mutableStateOf(false) }
    var todayCompleted   by remember { mutableStateOf<Boolean?>(null) }

    val completeCurrentDay: () -> Unit = {
        scope.launch {
            repository?.setCalendarEntryStatus(todayStr, CalendarStatus.COMPLETED)
            todayCompleted = true
            AppCache.invalidateStats()
            AppCache.invalidateTodayExercises()
        }
    }

    LaunchedEffect(activeProgram?.id, todayStr, currentProgramVersion) {
        if (activeProgram == null) return@LaunchedEffect

        repository?.markMissedDaysAsRest()

        val currentVersion = AppCache.programVersion
        if (workoutState.showWorkoutSummary) return@LaunchedEffect

        if (workoutState.loadedForDate == todayStr &&
            workoutState.loadedForVersion == currentVersion &&
            (workoutState.isWorkoutActive || workoutState.workoutEndTime != null)
        ) return@LaunchedEffect

        isLoading = true

        val todayEntry = repository?.getCalendarEntryByDate(todayStr)

        if (todayEntry != null && todayEntry.status != CalendarStatus.SKIPPED) {
            todayCompleted = todayEntry.status == CalendarStatus.COMPLETED
            val todayProgramDay = repository.getTodayProgramDay(todayStr)

            if (todayProgramDay != null) {
                val isRest = todayProgramDay.dayName.trim().lowercase() == "rest"
                activeDayName = todayProgramDay.dayName

                if (isRest) {
                    workoutState.initializeExercises(emptyList())
                } else {
                    val rows = repository.getTodayExercisesForProgram(todayStr)
                    workoutState.initializeExercises(rows.map { row ->
                        WorkoutExerciseUiModel(
                            id         = row.programExerciseId,
                            name       = row.exerciseName,
                            exerciseId = row.exerciseId,
                            sets       = row.sets.toInt()
                        )
                    })
                    if (todayEntry.status == CalendarStatus.PLANNED) workoutState.tryResume(todayStr)
                }
            }
        } else {
            activeDayName  = if (todayEntry?.status == CalendarStatus.SKIPPED) s.restDay else s.noActiveProgram
            todayCompleted = false
            workoutState.initializeExercises(emptyList())
        }

        workoutState.loadedForDate    = todayStr
        workoutState.loadedForVersion = currentVersion
        isLoading        = false
    }

    LaunchedEffect(workoutState.isWorkoutActive) {
        if (!workoutState.isWorkoutActive && workoutState.workoutEndTime != null) {
            val entry = repository?.getCalendarEntryByDate(todayStr)
            todayCompleted = entry?.status == CalendarStatus.COMPLETED
        }
    }

    Column(
        modifier            = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        WorkoutHeader(if (activeProgram != null) activeDayName else null, workoutState)

        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (workoutState.exercises.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when {
                        activeProgram == null ->
                            Text(s.goToPrograms, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        todayCompleted == true ->
                            Text(s.todayCompleted, style = MaterialTheme.typography.titleMedium, color = colors.emerald)
                        todayCompleted == null ->
                            Unit
                        else ->
                            Text(s.noWorkoutToday, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            } else {
                ExerciseList(workoutState)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(
                visible = workoutState.isWorkoutActive,
                enter   = fadeIn() + expandVertically(),
                exit    = fadeOut() + shrinkVertically()
            ) {
                RestCard(workoutState)
            }

            if ((todayCompleted == false && workoutState.exercises.isNotEmpty()) || workoutState.isWorkoutActive) {
                if (workoutState.isWorkoutActive) {
                    SwipeToConfirmButton(
                        onConfirmed = {
                            workoutState.stopWorkout()
                            completeCurrentDay()
                        }
                    )
                } else {
                    Button(
                        onClick  = { if (workoutState.exercises.isNotEmpty()) workoutState.startWorkout() },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors   = ButtonDefaults.buttonColors(
                            containerColor = colors.emerald,
                            contentColor   = Color.White
                        )
                    ) {
                        Text(s.startWorkout, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (workoutState.showWorkoutSummary) {
        workoutState.lastWorkoutSummary?.let { summary ->
            WorkoutSummaryDialog(
                summary   = summary,
                onDismiss = { workoutState.showWorkoutSummary = false }
            )
        }
    }
}

/** Gun adi ile baslangic, bitis ve gecen sure. [dayName] aktif program yoksa null'dur. */
@Composable
private fun WorkoutHeader(dayName: String?, workoutState: WorkoutState) {
    val s = LocalStrings.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (dayName != null) {
            Text(
                text  = dayName,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Text(s.noActiveProgram, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TimestampColumn(s.workoutStart, workoutState.workoutStartTime.toClockText())
            TimestampColumn(s.workoutEnd,   workoutState.workoutEndTime.toClockText())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.workoutDuration, style = MaterialTheme.typography.labelMedium)
                LiveDurationText(
                    workoutState = workoutState,
                    style        = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

private fun Long?.toClockText(): String = this?.let(::formatClock) ?: "--:--"

@Composable
private fun ExerciseList(workoutState: WorkoutState) {
    val listState          = rememberLazyListState()
    val expandedSkippedIds = remember { mutableStateSetOf<Long>() }

    LaunchedEffect(workoutState.activeExerciseIndex) {
        if (workoutState.exercises.isNotEmpty()) {
            listState.animateScrollToItem(workoutState.activeExerciseIndex)
        }
    }

    LazyColumn(
        state               = listState,
        modifier            = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(
            items = workoutState.exercises,
            key   = { _, exercise -> exercise.id }
        ) { index, exercise ->
            val id        = exercise.id
            val isSkipped = id in workoutState.skippedExerciseIds
            val sets      = workoutState.setProgress[id].orEmpty()

            ExerciseCard(
                exercise        = exercise,
                isExpanded      = if (isSkipped) id in expandedSkippedIds else index == workoutState.activeExerciseIndex,
                isSkipped       = isSkipped,
                isWorkoutActive = workoutState.isWorkoutActive,
                sets            = sets,
                onSetToggle     = { i, checked -> workoutState.toggleSet(id, i, checked) },
                onWeightChange  = { i, weight -> workoutState.updateSetWeight(id, i, weight) },
                onRepsChange    = { i, reps -> workoutState.updateSetReps(id, i, reps) },
                onExpandClick   = {
                    if (!isSkipped) workoutState.selectExercise(index)
                    else if (!expandedSkippedIds.remove(id)) expandedSkippedIds.add(id)
                },
                onSkip          = if (workoutState.isWorkoutActive && !isSkipped && sets.any { !it.isCompleted }) {
                    { workoutState.skipExercise(id) }
                } else null,
                onAddSet        = { workoutState.addSet(id) },
                onRemoveSet     = { workoutState.removeLastSet(id) }
            )
        }
    }
}

/** Dinlenirken geri sayim ve nabiz, degilken sure secici. */
@Composable
private fun RestCard(workoutState: WorkoutState) {
    val s      = LocalStrings.current
    val colors = appColors()
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape    = RoundedCornerShape(16.dp)
    ) {
        if (workoutState.isResting) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LiveRestTimerText(
                        workoutState = workoutState,
                        style        = MaterialTheme.typography.headlineMedium.copy(
                            fontSize   = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    IconButton(onClick = { workoutState.stopRest() }) {
                        Icon(
                            imageVector        = Icons.Default.Close,
                            contentDescription = s.skipRest,
                            tint               = MaterialTheme.colorScheme.error
                        )
                    }
                }

                val startHr = workoutState.restStartHr
                val endHr   = workoutState.restEndHr

                if (startHr != null) {
                    HrRestRow(startHr = startHr, endHr = endHr)
                }
            }
        } else {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                key(workoutState.pickerResetKey) {
                    RestDurationWheels(
                        minutes         = workoutState.restMinutes,
                        seconds         = workoutState.restSeconds,
                        onMinutesChange = { workoutState.restMinutes = it },
                        onSecondsChange = { workoutState.restSeconds = it }
                    )
                }

                IconButton(
                    onClick  = { workoutState.startRest() },
                    modifier = Modifier
                        .size(48.dp)
                        .background(colors.emerald, CircleShape)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = s.restStart, tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun WorkoutSummaryDialog(
    summary: WorkoutSummaryData,
    onDismiss: () -> Unit
) {
    val s      = LocalStrings.current
    val colors = appColors()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor   = MaterialTheme.colorScheme.surface,
        shape            = RoundedCornerShape(20.dp),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("💪", fontSize = 36.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    s.workoutFinishedTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize   = 18.sp,
                    color      = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(
                modifier            = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryRow(emoji = "⏱", label = s.summaryDuration,        value = formatDuration(summary.durationSeconds))
                SummaryRow(emoji = "🏋️", label = s.summaryVolume,         value = "${summary.totalVolumeKg.roundToInt()} kg")
                SummaryRow(emoji = "📊", label = s.summaryExercises,      value = "${summary.completedExercisesCount} ${s.summaryCompletedSuffix}")
            }
        },
        confirmButton = {
            Button(
                onClick  = onDismiss,
                colors   = ButtonDefaults.buttonColors(
                    containerColor = colors.emerald,
                    contentColor   = Color.White
                ),
                shape    = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(s.workoutFinishedButton, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun SummaryRow(emoji: String, label: String, value: String) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 16.sp)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Surukleme durumu yalnizca yerlesim ve cizimde okunur; parmak hareket ederken yeniden kurulmaz. */
@Composable
private fun SwipeToConfirmButton(onConfirmed: () -> Unit) {
    val s                  = LocalStrings.current
    val startColor         = MaterialTheme.colorScheme.error
    val endColor           = appColors().emerald
    val currentOnConfirmed by rememberUpdatedState(onConfirmed)
    val thumbSize          = 48.dp
    val thumbSizePx        = with(LocalDensity.current) { thumbSize.toPx() }
    var trackWidth         by remember { mutableFloatStateOf(0f) }
    var dragOffset         by remember { mutableFloatStateOf(0f) }

    fun maxDrag(): Float = (trackWidth - thumbSizePx - 8f).coerceAtLeast(0f)
    fun trackColor(): Color {
        val max = maxDrag()
        return lerp(startColor, endColor, if (max > 0f) (dragOffset / max).coerceIn(0f, 1f) else 0f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .onSizeChanged { trackWidth = it.width.toFloat() }
            .drawBehind {
                val color = trackColor()
                drawRect(color.copy(alpha = 0.18f))
                drawRoundRect(
                    color        = color.copy(alpha = 0.12f),
                    size         = Size(dragOffset + thumbSizePx + 8f, size.height),
                    cornerRadius = CornerRadius(26.dp.toPx())
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text       = s.swipeToFinish,
            modifier   = Modifier.fillMaxWidth(),
            textAlign  = TextAlign.Center,
            color      = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            fontSize   = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .padding(start = 4.dp)
                .offset { IntOffset(dragOffset.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .drawBehind { drawRect(trackColor()) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd        = { dragOffset = 0f },
                        onDragCancel     = { dragOffset = 0f },
                        onHorizontalDrag = { _, delta ->
                            val max    = maxDrag()
                            dragOffset = (dragOffset + delta).coerceIn(0f, max)
                            if (max > 0f && dragOffset >= max) {
                                dragOffset = 0f
                                currentOnConfirmed()
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ExerciseCard(
    exercise: WorkoutExerciseUiModel,
    isExpanded: Boolean,
    isSkipped: Boolean,
    isWorkoutActive: Boolean,
    sets: List<SetLogData>,
    onSetToggle: (Int, Boolean) -> Unit,
    onWeightChange: (Int, String) -> Unit,
    onRepsChange: (Int, String) -> Unit,
    onExpandClick: () -> Unit,
    onSkip: (() -> Unit)?,
    onAddSet: () -> Unit,
    onRemoveSet: () -> Unit
) {
    val s = LocalStrings.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .alpha(if (isSkipped) 0.5f else 1f),
        colors    = CardDefaults.cardColors(
            containerColor = when {
                isSkipped   -> MaterialTheme.colorScheme.surfaceVariant
                isExpanded  -> MaterialTheme.colorScheme.primaryContainer
                else        -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSkipped) 0.dp else 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier              = Modifier.fillMaxWidth().clickable { onExpandClick() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSkipped) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                        )
                        if (isSkipped) {
                            Text(
                                text  = s.skipped,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!isExpanded) {
                        val done = sets.count { it.isCompleted }
                        Text(
                            "$done/${sets.size} ${s.setsCompleted}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (onSkip != null) {
                        IconButton(
                            onClick  = onSkip,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector        = Icons.Default.SkipNext,
                                contentDescription = s.skipRest,
                                tint               = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier           = Modifier.size(20.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector        = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = "Expand",
                        tint               = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                SetTableHeader(modifier = Modifier.padding(bottom = 4.dp), endSpace = 48.dp)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sets.forEachIndexed { index, set ->
                        SetRow(
                            number          = index + 1,
                            set             = set,
                            isWorkoutActive = isWorkoutActive,
                            onToggle        = { onSetToggle(index, !set.isCompleted) },
                            onWeightChange  = { onWeightChange(index, it) },
                            onRepsChange    = { onRepsChange(index, it) }
                        )
                    }
                }

                if (isWorkoutActive) {
                    SetCountControls(
                        count     = sets.size,
                        canRemove = sets.size > 1 && !sets.last().isCompleted,
                        onAdd     = onAddSet,
                        onRemove  = onRemoveSet
                    )
                }
            }
        }
    }
}

/** Ayri bir composable: bir sete yazarken karttaki diger satirlar yeniden cizilmez. */
@Composable
private fun SetRow(
    number: Int,
    set: SetLogData,
    isWorkoutActive: Boolean,
    onToggle: () -> Unit,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit
) {
    val s        = LocalStrings.current
    val colors   = appColors()
    val keyboard = LocalSoftwareKeyboardController.current

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text       = "$number",
            modifier   = Modifier.width(36.dp),
            style      = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color      = if (set.isCompleted) colors.emerald else MaterialTheme.colorScheme.onSurface
        )
        SetNumberField(set.weight, onWeightChange, KeyboardType.Decimal, readOnly = !isWorkoutActive)
        SetNumberField(set.reps, onRepsChange, KeyboardType.Number, readOnly = !isWorkoutActive)
        if (isWorkoutActive) {
            IconButton(onClick = { keyboard?.hide(); onToggle() }, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector        = Icons.Default.Check,
                    contentDescription = if (set.isCompleted) s.undoDone else s.markDone,
                    tint               = if (set.isCompleted) MaterialTheme.colorScheme.error else colors.emerald
                )
            }
        } else {
            Spacer(modifier = Modifier.size(40.dp))
        }
    }
}

/** Set ekleme ve cikarma dugmeleri. */
@Composable
private fun SetCountControls(count: Int, canRemove: Boolean, onAdd: () -> Unit, onRemove: () -> Unit) {
    val s = LocalStrings.current
    Spacer(modifier = Modifier.height(8.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    Spacer(modifier = Modifier.height(4.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onRemove,
            enabled = canRemove,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = s.decrease,
                tint = if (canRemove)
                    MaterialTheme.colorScheme.onSurface
                else
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            "$count ${s.sets}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        IconButton(
            onClick = onAdd,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = s.increase,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Set tablosunun baslik satiri: set / kg / tekrar. */
@Composable
fun SetTableHeader(modifier: Modifier = Modifier, endSpace: Dp = 0.dp) {
    val s     = LocalStrings.current
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = Modifier.fillMaxWidth().then(modifier), verticalAlignment = Alignment.CenterVertically) {
        Text(s.setLabel,  modifier = Modifier.width(36.dp), style = style, color = color)
        Text(s.kgLabel,   modifier = Modifier.weight(1f),   style = style, color = color)
        Text(s.repsLabel, modifier = Modifier.weight(1f),   style = style, color = color)
        Spacer(modifier = Modifier.width(endSpace))
    }
}

/** Set tablosundaki agirlik ve tekrar hucresi. */
/**
 * Ondalikli alanda klavyede nokta da olsa virgul de olsa dilin ayiricisi gorunur:
 * bazi sayi klavyelerinde yalnizca biri bulunur.
 */
@Composable
fun RowScope.SetNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
    readOnly: Boolean = false
) {
    val separator = LocalStrings.current.decimalSeparator
    OutlinedTextField(
        value           = if (keyboardType == KeyboardType.Decimal) value.withDecimalSeparator(separator) else value,
        onValueChange   = onValueChange,
        modifier        = Modifier.weight(1f).padding(end = 4.dp),
        singleLine      = true,
        readOnly        = readOnly,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle       = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun TimestampColumn(label: String, time: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(time,  style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LiveDurationText(workoutState: WorkoutState, style: TextStyle) {
    var duration by remember { mutableStateOf(workoutState.getElapsedWorkoutTime()) }
    LaunchedEffect(workoutState.isWorkoutActive) {
        if (workoutState.isWorkoutActive) {
            while (true) { duration = workoutState.getElapsedWorkoutTime(); delay(500.milliseconds) }
        } else {
            duration = workoutState.getElapsedWorkoutTime()
        }
    }
    Text(text = formatDuration(duration), style = style)
}

@Composable
private fun LiveRestTimerText(workoutState: WorkoutState, style: TextStyle) {
    var remaining by remember { mutableStateOf(workoutState.getRemainingRestTime()) }

    LaunchedEffect(workoutState.isResting) {
        if (workoutState.isResting) {
            while (true) {
                remaining = workoutState.getRemainingRestTime()
                if (remaining <= 0L) break
                delay(200.milliseconds)
            }
        }
    }

    Text(
        text  = formatDuration(remaining),
        style = style.copy(
            color      = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
    )
}

@Composable
private fun HrValue(label: String, bpm: Int, color: Color) {
    val labelStyle = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = labelStyle, color = labelColor)
        Text("$bpm", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
        Text("bpm", style = labelStyle, color = labelColor)
    }
}

@Composable
private fun HrRestRow(startHr: Int, endHr: Int?) {
    val s      = LocalStrings.current
    val colors = appColors()

    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val heartScale by animateFloatAsState(
            targetValue   = if (endHr == null) 1.15f else 1f,
            animationSpec = if (endHr == null)
                infiniteRepeatable(
                    animation  = tween(600, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                )
            else tween(300),
            label = "heart"
        )

        Text(
            "♥",
            fontSize = 16.sp,
            color    = Color(0xFFE24B4A),
            modifier = Modifier.graphicsLayer { scaleX = heartScale; scaleY = heartScale }
        )

        HrValue(s.hrAtStart, startHr, Color(0xFFE24B4A))

        if (endHr != null) {
            val diff = startHr - endHr
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier            = Modifier.weight(1f)
            ) {
                Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                Text(
                    "↓$diff bpm",
                    fontSize   = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color      = colors.emerald
                )
            }

            HrValue(s.hrAtEnd, endHr, colors.emerald)
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}