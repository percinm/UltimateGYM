package com.percin.ultimategym.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.AppCache
import com.percin.ultimategym.data.SupplementRepository
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.database.CalendarEntry
import com.percin.ultimategym.database.ProgramDay
import com.percin.ultimategym.database.Supplement
import com.percin.ultimategym.database.SupplementLog
import com.percin.ultimategym.database.WorkoutSession
import com.percin.ultimategym.i18n.AppStrings
import com.percin.ultimategym.i18n.LocalStrings
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import com.percin.ultimategym.data.isRestDay
import com.percin.ultimategym.util.formatClock
import com.percin.ultimategym.util.formatDuration
import com.percin.ultimategym.util.monthKey
import com.percin.ultimategym.util.todayDate
import androidx.compose.foundation.lazy.LazyListScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import com.percin.ultimategym.data.CalendarStatus
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope

internal fun calendarColors() = CalColors(
    completed = Color(0xFF00A878),
    planned   = Color(0xFF1E88E5),
    today     = Color(0xFFE8A000),
    rest      = Color(0xFF9575CD)
)

/** Bir gun hucresinde gosterilen en fazla takviye noktasi; tamami gun penceresinde yazar. */
private const val MAX_SUPPLEMENT_DOTS = 4

data class CalColors(
    val completed: Color,
    val planned  : Color,
    val today    : Color,
    val rest     : Color,
)

/** Gosterilen ay, o ayin kayitlari ve acik takvim pencereleri. */
@Stable
class CalendarState(
    private val repository: UltimateGymRepository?,
    private val scope: CoroutineScope,
    programDays: State<List<ProgramDay>>
) {
    val today = todayDate()

    var monthStart by mutableStateOf(LocalDate(today.year, today.month, 1))
        private set
    private var entries by mutableStateOf(AppCache.calendarCache[monthKey(today.year, today.month)] ?: emptyList())

    var selectedDate   by mutableStateOf<LocalDate?>(null)
    var swapSourceDate by mutableStateOf<LocalDate?>(null)

    val programDays by programDays
    private val entryByDate by derivedStateOf { entries.associateBy { it.date } }
    private val dayById     by derivedStateOf { this.programDays.associateBy { it.id } }

    /** Gune gore alinan takviyelerin renkleri. */
    private var takenColors by mutableStateOf<Map<String, List<Color>>>(emptyMap())

    private var knownDayIds: Set<Long>? = null

    fun entryOn(date: LocalDate): CalendarEntry? = entryByDate[date.toString()]
    fun supplementDotsOn(date: LocalDate): List<Color> = takenColors[date.toString()].orEmpty()
    fun programDayOf(entry: CalendarEntry?): ProgramDay? = entry?.let { dayById[it.programDayId] }

    suspend fun sessionsOn(date: LocalDate): List<WorkoutSession> =
        repository?.getCompletedSessionsForDate(date) ?: emptyList()

    fun showPreviousMonth() { monthStart = monthStart.minus(1, DateTimeUnit.MONTH) }
    fun showNextMonth()     { monthStart = monthStart.plus(1, DateTimeUnit.MONTH) }

    /** Gosterilen ayda alinan takviyeleri izler; takviye isaretlenince noktalar kendiliginden yenilenir. */
    suspend fun observeTakenSupplements(supplements: SupplementRepository) {
        supplements.getTakenColors(monthStart, monthStart.plus(1, DateTimeUnit.MONTH)).collect { byDate ->
            takenColors = byDate.mapValues { (_, tags) -> tags.take(MAX_SUPPLEMENT_DOTS).map(::hexToColor) }
        }
    }

    /** Gosterilen ayin eksik gunlerini uretir; program degistiyse gelecek plani bastan kurar. */
    suspend fun sync(programId: Long, programVersion: Int) {
        if (programDays.isEmpty()) return
        val month      = monthStart
        val currentIds = programDays.map { it.id }.toSet()
        val rebuild    = (knownDayIds != null && currentIds != knownDayIds) ||
                AppCache.calendarBuiltForVersion != programVersion ||
                AppCache.calendarBuiltForProgramId != programId

        if (rebuild) repository?.regenerateCalendarFromDate(programId, month.year, month.month.number)
        else repository?.generateCalendarForMonth(programId, month.year, month.month.number)
        val loaded = loadEntries(month)

        knownDayIds = currentIds
        AppCache.calendarBuiltForVersion   = programVersion
        AppCache.calendarBuiltForProgramId = programId
        showEntries(month, loaded)
    }

    fun setStatus(date: LocalDate, status: Long) = update {
        when (status) {
            CalendarStatus.SKIPPED -> repository?.markDayAsRestAndShift(date.toString())
            CalendarStatus.PLANNED -> repository?.revertDayToPlanned(date.toString())
            else                   -> repository?.setCalendarEntryStatus(date.toString(), status)
        }
    }

    fun assignDay(date: LocalDate, programDayId: Long) = update {
        repository?.assignDayToDate(date.toString(), programDayId)
        AppCache.invalidateTodayExercises()
    }

    /** Degisikligi yazar, ayi yeniden okur ve acik pencereyi kapatir. */
    private fun update(write: suspend () -> Unit) {
        scope.launch {
            write()
            val month = monthStart
            showEntries(month, loadEntries(month))
            selectedDate   = null
            swapSourceDate = null
        }
    }

    private suspend fun loadEntries(month: LocalDate): List<CalendarEntry> =
        repository?.getCalendarEntriesForMonth(monthKey(month.year, month.month)) ?: emptyList()

    private fun showEntries(month: LocalDate, loaded: List<CalendarEntry>) {
        entries = loaded
        AppCache.calendarCache += (monthKey(month.year, month.month) to loaded)
    }
}

@Composable
fun rememberCalendarState(repository: UltimateGymRepository?, supplementRepository: SupplementRepository?): CalendarState {
    val scope = rememberCoroutineScope()

    val activeProgram by remember(repository) { repository?.getActiveProgram() ?: flowOf(null) }
        .collectAsState(initial = null)
    val programId = activeProgram?.id

    val programDays = remember(repository, activeProgram) {
        if (repository != null && programId != null) repository.getProgramDaysFlow(programId)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val state   = remember(repository) { CalendarState(repository, scope, programDays) }
    val version = AppCache.programVersion

    LaunchedEffect(state, state.monthStart, activeProgram, programDays.value, version) {
        if (programId != null) state.sync(programId, version)
    }
    LaunchedEffect(state, state.monthStart, supplementRepository) {
        if (supplementRepository != null) state.observeTakenSupplements(supplementRepository)
    }
    return state
}

fun LazyListScope.calendarItems(state: CalendarState) {
    item { MonthHeader(state) }
    item { WeekdayRow() }
    item { MonthGrid(state) }
    item { Spacer(modifier = Modifier.height(12.dp)); LegendRow(calendarColors()); Spacer(modifier = Modifier.height(12.dp)) }
}

@Composable
private fun MonthHeader(state: CalendarState) {
    val s = LocalStrings.current
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = state::showPreviousMonth) { Icon(Icons.Default.ChevronLeft, contentDescription = "Önceki ay") }
        Text("${monthName(state.monthStart.month, s)} ${state.monthStart.year}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        IconButton(onClick = state::showNextMonth) { Icon(Icons.Default.ChevronRight, contentDescription = "Sonraki ay") }
    }
}

@Composable
private fun WeekdayRow() {
    val s = LocalStrings.current
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        listOf(s.monday, s.tuesday, s.wednesday, s.thursday, s.friday, s.saturday, s.sunday).forEach { day ->
            Text(day, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun MonthGrid(state: CalendarState) {
    val calColors   = calendarColors()
    val monthStart  = state.monthStart
    val leading     = monthStart.dayOfWeek.ordinal
    val daysInMonth = monthStart.daysUntil(monthStart.plus(1, DateTimeUnit.MONTH))
    val rows        = (leading + daysInMonth + 6) / 7

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(rows) { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { col ->
                    val day = row * 7 + col - leading + 1
                    Box(modifier = Modifier.weight(1f)) {
                        if (day in 1..daysInMonth) {
                            val date  = LocalDate(monthStart.year, monthStart.month, day)
                            val entry = state.entryOn(date)
                            CalendarDayCell(
                                date       = date,
                                isToday    = date == state.today,
                                entry      = entry,
                                programDay = state.programDayOf(entry),
                                calColors  = calColors,
                                dots       = state.supplementDotsOn(date),
                                onClick    = { if (date <= state.today) state.selectedDate = date }
                            )
                        } else {
                            Box(modifier = Modifier.aspectRatio(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CalendarDialogs(state: CalendarState, supplementRepository: SupplementRepository?, allSupplements: List<Supplement>) {
    var logs     by remember { mutableStateOf<List<SupplementLog>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<WorkoutSession>>(emptyList()) }

    LaunchedEffect(state.selectedDate) {
        val date = state.selectedDate
        sessions = date?.let { state.sessionsOn(it) } ?: emptyList()
        logs     = date?.let { supplementRepository?.getSupplementLogsForDate(it.toString()) } ?: emptyList()
    }

    state.selectedDate?.let { date ->
        val entry      = state.entryOn(date)
        val programDay = state.programDayOf(entry)
        DayDetailDialog(
            date            = date,
            entry           = entry,
            programDay      = programDay,
            isRest          = entry?.status == CalendarStatus.SKIPPED || programDay?.isRestDay == true,
            isToday         = date == state.today,
            calColors       = calendarColors(),
            supplementLogs  = logs,
            sessions        = sessions,
            allSupplements  = allSupplements,
            onDismiss       = { state.selectedDate = null },
            onMarkCompleted = { state.setStatus(date, CalendarStatus.COMPLETED) },
            onMarkSkipped   = { state.setStatus(date, CalendarStatus.SKIPPED) },
            onMarkPlanned   = { state.setStatus(date, CalendarStatus.PLANNED) },
            onSwap          = { state.swapSourceDate = date; state.selectedDate = null }
        )
    }

    state.swapSourceDate?.let { date ->
        SwapDayDialog(
            sourceDate          = date,
            programDays         = state.programDays,
            currentProgramDayId = state.entryOn(date)?.programDayId,
            onDismiss           = { state.swapSourceDate = null },
            onSelectDay         = { state.assignDay(date, it.id) }
        )
    }
}

@Composable
fun CalendarDayCell(date: LocalDate, isToday: Boolean, entry: CalendarEntry?, programDay: ProgramDay?, calColors: CalColors, dots: List<Color>, onClick: () -> Unit) {
    val status = entry?.status
    val isRest = programDay?.isRestDay == true
    val bgColor = when {
        isToday && status == CalendarStatus.COMPLETED -> calColors.completed
        isToday                -> calColors.today
        status == CalendarStatus.SKIPPED -> calColors.rest
        isRest                  -> calColors.rest
        status == CalendarStatus.COMPLETED -> calColors.completed
        status == CalendarStatus.PLANNED && programDay != null -> calColors.planned
        else                     -> MaterialTheme.colorScheme.surfaceVariant
    }
    Box(
        modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(bgColor)
            .then(if (isToday) Modifier.border(2.5.dp, calColors.today, RoundedCornerShape(6.dp)) else Modifier)
            .drawBehind { drawSupplementDots(dots) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, modifier = Modifier.padding(2.dp)) {
            Text(text = date.day.toString(), style = MaterialTheme.typography.labelSmall, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal, color = Color.White)
            if (programDay != null) {
                val label = if (status == CalendarStatus.SKIPPED || isRest) "rest" else programDay.dayName.take(4)
                Text(text = label, fontSize = 7.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/**
 * Noktalari hucrenin alt kenarina ortalar. Yerlesime girmeyip yalnizca cizildigi icin hucre
 * boyutunu ve yazilari etkilemez. Beyaz cerceve, noktayi ayni renkteki zeminden ayirir.
 */
private fun DrawScope.drawSupplementDots(colors: List<Color>) {
    if (colors.isEmpty()) return
    val radius = 2.dp.toPx()
    val outer  = radius + 0.75.dp.toPx()
    val step   = outer * 2 + 1.5.dp.toPx()
    val y      = size.height - 3.dp.toPx() - outer
    val startX = (size.width - step * (colors.size - 1)) / 2
    colors.forEachIndexed { i, color ->
        val center = Offset(startX + step * i, y)
        drawCircle(Color.White, outer, center)
        drawCircle(color, radius, center)
    }
}

@Composable
fun DayDetailDialog(
    date: LocalDate,
    entry: CalendarEntry?,
    programDay: ProgramDay?,
    isRest: Boolean,
    isToday: Boolean,
    calColors: CalColors,
    supplementLogs: List<SupplementLog>,
    sessions: List<WorkoutSession> = emptyList(),
    allSupplements: List<Supplement>,
    onDismiss: () -> Unit,
    onMarkCompleted: () -> Unit,
    onMarkSkipped: () -> Unit,
    onMarkPlanned: () -> Unit,
    onSwap: () -> Unit
) {
    val s = LocalStrings.current

    val suppById = remember(allSupplements) { allSupplements.associateBy { it.id } }

    val takenLogs = remember(supplementLogs) {
        supplementLogs.filter { it.takenAt != null }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${date.day} ${monthName(date.month, s)} ${date.year}") },
        text  = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (programDay != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(2.dp)).background(if (isRest) calColors.rest else calColors.planned))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(programDay.dayName, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(s.outsideProgramDay, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(when (entry?.status) { CalendarStatus.COMPLETED -> s.statusCompleted; CalendarStatus.SKIPPED -> s.statusSkipped; CalendarStatus.PLANNED -> s.statusPlanned; else -> "—" }, style = MaterialTheme.typography.bodySmall)

                if (entry?.status == CalendarStatus.COMPLETED && sessions.isNotEmpty()) {
                    val startMs = sessions.minOf { it.startTime }
                    val endMs   = sessions.maxOf { it.endTime ?: it.startTime }
                    val totalSec = sessions.sumOf { ((it.endTime ?: it.startTime) - it.startTime) / 1000 }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf(
                            s.workoutStart    to formatClock(startMs),
                            s.workoutEnd      to formatClock(endMs),
                            s.workoutDuration to formatDuration(totalSec)
                        ).forEach { (label, value) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (takenLogs.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Text(
                        s.takenSupplements,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val grouped = takenLogs.groupBy { it.supplementId }
                    grouped.forEach { (suppId, logs) ->
                        val supp = suppById[suppId] ?: return@forEach
                        val times = logs.mapNotNull { it.takenAt }.sorted().joinToString(", ") { formatClock(it) }
                        val accentColor = hexToColor(supp.colorTag)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(Modifier.size(6.dp).background(accentColor, CircleShape))
                            Column(Modifier.weight(1f)) {
                                Text(supp.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                if (times.isNotEmpty()) {
                                    Text(times, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("✓", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (entry?.status != CalendarStatus.COMPLETED && !isRest) TextButton(onClick = onMarkCompleted) { Text(s.markCompleted) }
                if (isToday && !isRest && entry?.status != CalendarStatus.SKIPPED) TextButton(onClick = onMarkSkipped) { Text(s.markSkipped, color = MaterialTheme.colorScheme.error) }
                if (entry?.status != CalendarStatus.PLANNED) TextButton(onClick = onMarkPlanned) { Text(s.revertPlanned) }
                if (entry != null && entry.status != CalendarStatus.COMPLETED) TextButton(onClick = onSwap) { Text(s.swapDay) }
                TextButton(onClick = onDismiss) { Text(s.cancel) }
            }
        },
        dismissButton = {}
    )
}

@Composable
fun LegendRow(calColors: CalColors) {
    val s = LocalStrings.current
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        listOf(
            calColors.completed to s.legendCompleted,
            calColors.planned   to s.legendPlanned,
            calColors.rest      to s.legendRest,
            calColors.today     to s.legendToday
        ).forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(color))
                Spacer(modifier = Modifier.width(4.dp))
                Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SwapDayDialog(sourceDate: LocalDate, programDays: List<ProgramDay>, currentProgramDayId: Long?, onDismiss: () -> Unit, onSelectDay: (ProgramDay) -> Unit) {

    val s = LocalStrings.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.whichDayDidYouDo, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${sourceDate.day} ${monthName(sourceDate.month, s)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                programDays.forEach { day ->
                    val isCurrent = day.id == currentProgramDayId
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(enabled = !isCurrent) { onSelectDay(day) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(day.dayName, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal, color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        if (isCurrent) Text(s.currentDay, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

fun monthName(month: Month, s: AppStrings): String = when (month) {
    Month.JANUARY   -> s.january;  Month.FEBRUARY  -> s.february
    Month.MARCH     -> s.march;    Month.APRIL     -> s.april
    Month.MAY       -> s.may;      Month.JUNE      -> s.june
    Month.JULY      -> s.july;     Month.AUGUST    -> s.august
    Month.SEPTEMBER -> s.september; Month.OCTOBER  -> s.october
    Month.NOVEMBER  -> s.november; Month.DECEMBER  -> s.december
}
