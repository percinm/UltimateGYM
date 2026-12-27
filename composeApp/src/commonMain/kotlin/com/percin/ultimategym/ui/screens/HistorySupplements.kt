package com.percin.ultimategym.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.SupplementRepository
import com.percin.ultimategym.database.Supplement
import com.percin.ultimategym.database.SupplementLog
import com.percin.ultimategym.i18n.AppStrings
import com.percin.ultimategym.i18n.LocalStrings
import com.percin.ultimategym.notification.NotificationScheduler
import com.percin.ultimategym.ui.theme.appColors
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import kotlin.time.Clock
import com.percin.ultimategym.util.formatHourMinute
import com.percin.ultimategym.util.todayDate
import androidx.compose.foundation.lazy.LazyListScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import com.percin.ultimategym.data.SupplementInput

val PRESET_COLORS = listOf(
    "#4CAF93", "#5B8DD9", "#E07B5A", "#9B72CF",
    "#E8B84B", "#56B4A0", "#D95B7A", "#7BAF5B"
)

enum class TimeOfDay(val key: String) {
    MORNING("morning"),
    NOON("noon"),
    EVENING("evening")
}

/** Takviyenin bugunku dozlari: yalnizca secili ogunler ve alinip alinmadiklari. */
data class SupplementDoseState(
    val supplement: Supplement,
    val takenByTime: Map<TimeOfDay, Boolean>
)

private fun Supplement.isPlannedAt(tod: TimeOfDay): Boolean = when (tod) {
    TimeOfDay.MORNING -> morning
    TimeOfDay.NOON    -> noon
    TimeOfDay.EVENING -> evening
} == 1L

/** repeatType alani gun araligini metin olarak tutar; okunamazsa her gun sayilir. */
private fun intervalDaysOf(repeatType: String): Int = repeatType.toIntOrNull() ?: 1

/** Hatirlatma saatinin dustugu ogun; saat yoksa aksam. */
private fun reminderTimeOfDay(hour: Int?): TimeOfDay = when {
    hour != null && hour < 11 -> TimeOfDay.MORNING
    hour != null && hour < 16 -> TimeOfDay.NOON
    else                      -> TimeOfDay.EVENING
}

/** "500 mg" gibi doz metni; doz girilmemisse null. */
private fun doseText(dosage: String?, unit: String?): String? = when {
    dosage.isNullOrBlank() -> null
    unit.isNullOrBlank()   -> dosage
    else                   -> "$dosage $unit"
}

internal fun nameWithDose(name: String, dosage: String?, unit: String?): String =
    listOfNotNull(name, doseText(dosage, unit)).joinToString(" · ")

/** Takviyenin hatirlaticisini kurar; hatirlatma saati yoksa bir sey yapmaz. */
internal fun NotificationScheduler.scheduleReminder(suppId: Long, input: SupplementInput, strings: AppStrings) {
    val hour   = input.reminderHour ?: return
    val minute = input.reminderMinute ?: return
    scheduleReminder(suppId, input.name, input.dosage, input.unit, hour, minute, input.intervalDays, strings)
}

private fun NotificationScheduler.scheduleReminder(
    suppId: Long, name: String, dosage: String?, unit: String?,
    hour: Int, minute: Int, intervalDays: Int, strings: AppStrings, triggerAtMs: Long? = null
) {
    scheduleDailyReminder(
        suppId.toInt(), "💊 ${nameWithDose(name, dosage, unit)}", "$name ${strings.supplementTimeBody}",
        hour, minute, suppId, reminderTimeOfDay(hour).key, intervalDays, triggerAtMs
    )
}

fun Supplement.isScheduledForDate(date: LocalDate, lastTakenDate: LocalDate?): Boolean =
    lastTakenDate == null || lastTakenDate == date ||
            lastTakenDate.daysUntil(date) >= intervalDaysOf(repeatType)

@Composable
fun intervalLabel(repeatType: String): String {
    val s = LocalStrings.current
    return when (val n = intervalDaysOf(repeatType)) {
        1    -> s.everyDay
        7    -> s.onceAWeek
        14   -> s.everyTwoWeeks
        30   -> s.onceAMonth
        else -> s.everyNDaysLabel(n)
    }
}

/** Bugunun takviyeleri, acik takviye pencereleri ve hatirlaticilar. */
@Stable
class SupplementsState(
    private val repository: SupplementRepository?,
    private val scheduler: NotificationScheduler?,
    private val scope: CoroutineScope,
    private val strings: AppStrings,
    all: State<List<Supplement>>,
    todayLogs: State<List<SupplementLog>>,
    lastTaken: State<Map<Long, LocalDate>?>
) {
    val today = todayDate()
    private val todayStr = today.toString()

    val all by all
    private val todayLogs by todayLogs
    /** Yuklenene kadar null. */
    val lastTaken by lastTaken

    /** Araligina gore bugun alinmasi gerekenler. */
    val dueToday: List<Supplement> by derivedStateOf {
        this.all.filter { it.isScheduledForDate(today, this.lastTaken?.get(it.id)) }
    }

    val doses: List<SupplementDoseState> by derivedStateOf {
        val logs = this.todayLogs.associateBy { it.supplementId to it.timeOfDay }
        dueToday.map { supp ->
            SupplementDoseState(
                supp,
                TimeOfDay.entries.filter { supp.isPlannedAt(it) }.associateWith { logs[supp.id to it.key]?.takenAt != null }
            )
        }
    }

    val canPostpone: Boolean get() = scheduler != null

    var showManageSheet by mutableStateOf(false)
    var showForm        by mutableStateOf(false)
        private set
    var editing         by mutableStateOf<Supplement?>(null)
        private set
    var deleteTarget    by mutableStateOf<Supplement?>(null)
    var postponeTarget  by mutableStateOf<Pair<Supplement, TimeOfDay>?>(null)

    fun openForm(existing: Supplement?) { editing = existing; showForm = true }
    fun closeForm() { showForm = false; editing = null }

    suspend fun ensureTodayLogs() {
        repository?.ensureSupplementLogsForDate(todayStr, dueToday)
    }

    fun toggle(supp: Supplement, tod: TimeOfDay, taken: Boolean) {
        scope.launch {
            if (taken) repository?.unmarkSupplementTaken(supp.id, todayStr, tod.key)
            else markTaken(supp, tod)
        }
    }

    fun save(input: SupplementInput) {
        val existing = editing
        scope.launch {
            val id = if (existing != null) {
                repository?.updateSupplement(existing.id, input)
                scheduler?.cancelReminder(existing.id.toInt())
                existing.id
            } else {
                repository?.insertSupplement(input)
                repository?.getLastInsertedSupplementId()
            }
            if (id != null) scheduler?.scheduleReminder(id, input, strings)
            closeForm()
        }
    }

    fun delete(supp: Supplement) {
        scope.launch {
            scheduler?.cancelReminder(supp.id.toInt())
            repository?.deleteSupplement(supp.id)
            deleteTarget = null
        }
    }

    /** Sonraki bildirimi secilen ana erteler; istenirse takviyeyi simdi alindi olarak da isaretler. */
    fun postpone(supp: Supplement, tod: TimeOfDay, targetMs: Long, markTaken: Boolean) {
        scope.launch {
            if (markTaken) markTaken(supp, tod)
            supp.reminderHour?.let { hour ->
                val interval = intervalDaysOf(supp.repeatType).coerceAtLeast(1)
                scheduler?.scheduleReminder(supp.id, supp.name, supp.dosage, supp.unit, hour.toInt(), supp.reminderMinute?.toInt() ?: 0, interval, strings, targetMs)
            }
            postponeTarget = null
        }
    }

    private suspend fun markTaken(supp: Supplement, tod: TimeOfDay) {
        repository?.markSupplementTaken(supp.id, todayStr, tod.key, Clock.System.now().toEpochMilliseconds())
    }
}

@Composable
fun rememberSupplementsState(repository: SupplementRepository?, scheduler: NotificationScheduler?): SupplementsState {
    val scope    = rememberCoroutineScope()
    val s        = LocalStrings.current
    val todayStr = remember { todayDate().toString() }

    val all = remember(repository) { repository?.getAllSupplements() ?: flowOf(emptyList()) }
        .collectAsState(initial = emptyList())
    val todayLogs = remember(repository) { repository?.getSupplementLogsForDateFlow(todayStr) ?: flowOf(emptyList()) }
        .collectAsState(initial = emptyList())
    val lastTaken = remember(repository) { repository?.getLastTakenDates() ?: flowOf(emptyMap()) }
        .collectAsState(initial = null)

    val state = remember(repository, scheduler, s) {
        SupplementsState(repository, scheduler, scope, s, all, todayLogs, lastTaken)
    }

    // Son alinma gunleri bilinmeden hangi takviyenin bugune dustugu belli degildir.
    LaunchedEffect(state, state.dueToday, state.lastTaken != null) {
        if (state.lastTaken != null) state.ensureTodayLogs()
    }
    return state
}

fun LazyListScope.supplementItems(state: SupplementsState) {
    item {
        val s = LocalStrings.current
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.supplements, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            IconButton(onClick = { state.showManageSheet = true }) { Icon(Icons.AutoMirrored.Filled.List, contentDescription = s.manageSupplements) }
        }
    }
    if (state.doses.isEmpty()) {
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                EmptySupplementsHint(hasAny = state.all.isNotEmpty(), onManage = { state.showManageSheet = true }, accentColor = appColors().suppGreen)
            }
        }
        return
    }
    TimeOfDay.entries.forEach { tod ->
        val doses = state.doses.filter { tod in it.takenByTime }
        if (doses.isEmpty()) return@forEach
        item(key = tod.key + "_header") { Box(modifier = Modifier.padding(horizontal = 16.dp)) { TimeOfDayHeader(tod) } }
        items(doses, key = { it.supplement.id.toString() + tod.key }) { dose ->
            val supp  = dose.supplement
            val taken = dose.takenByTime[tod] == true
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                SupplementDoseCard(
                    supp       = supp,
                    taken      = taken,
                    onToggle   = { state.toggle(supp, tod, taken) },
                    onPostpone = if (supp.reminderHour != null && state.canPostpone) ({ state.postponeTarget = supp to tod }) else null
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupplementDialogs(state: SupplementsState) {
    val s          = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    if (state.showManageSheet) {
        ModalBottomSheet(onDismissRequest = { state.showManageSheet = false }, sheetState = sheetState, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            SupplementManageSheetContent(
                allSupplements = state.all, lastTakenMap = state.lastTaken ?: emptyMap(), today = state.today, accentGreen = appColors().suppGreen,
                onAdd    = { state.openForm(null) },
                onEdit   = { state.openForm(it) },
                onDelete = { state.deleteTarget = it }
            )
        }
    }

    if (state.showForm) {
        SupplementFormDialog(existing = state.editing, onDismiss = state::closeForm, onSave = state::save)
    }

    state.postponeTarget?.let { (supp, tod) ->
        PostponeSheet(
            supplement = supp,
            accent     = hexToColor(supp.colorTag),
            onDismiss  = { state.postponeTarget = null },
            onConfirm  = { targetMs, markTaken -> state.postpone(supp, tod, targetMs, markTaken) }
        )
    }

    state.deleteTarget?.let { supp ->
        AlertDialog(
            onDismissRequest = { state.deleteTarget = null },
            title   = { Text(s.deleteSupplementTitle) },
            text    = { Text(s.deleteSupplementConfirm(supp.name)) },
            confirmButton = { TextButton(onClick = { state.delete(supp) }) { Text(s.delete, color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { state.deleteTarget = null }) { Text(s.cancel) } }
        )
    }
}

@Composable
fun EmptySupplementsHint(hasAny: Boolean, onManage: () -> Unit, accentColor: Color) {

    val s = LocalStrings.current

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("💊", fontSize = 48.sp)
        Text(if (hasAny) s.noSupplementsToday else s.noSupplementsYet, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(if (hasAny) s.checkInterval else s.startTracking, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onManage, colors = ButtonDefaults.filledTonalButtonColors(containerColor = accentColor.copy(alpha = 0.15f), contentColor = accentColor)) {
            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (hasAny) s.manageSupplementsBtn else s.addSupplementBtn)
        }
    }
}

@Composable
fun TimeOfDayHeader(tod: TimeOfDay) {
    val s = LocalStrings.current
    val icon = when (tod) { TimeOfDay.MORNING -> "☀️"; TimeOfDay.NOON -> "🌤"; TimeOfDay.EVENING -> "🌙" }
    val label = when (tod) { TimeOfDay.MORNING -> s.morning; TimeOfDay.NOON -> s.noon; TimeOfDay.EVENING -> s.evening }
    Row(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(icon, fontSize = 16.sp)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant))
        HorizontalDivider(modifier = Modifier.weight(1f).padding(start = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    }
}

@Composable
fun SupplementDoseCard(supp: Supplement, taken: Boolean, onToggle: () -> Unit, onPostpone: (() -> Unit)? = null) {
    val s = LocalStrings.current
    val accentColor = remember(supp.colorTag) { hexToColor(supp.colorTag) }
    val bgAlpha    by animateFloatAsState(if (taken) 0.12f else 0.05f, label = "bg")
    val checkScale by animateFloatAsState(targetValue = if (taken) 1f else 0.85f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "check")

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = bgAlpha)), elevation = CardDefaults.cardElevation(0.dp), border = if (taken) BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)) else null) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(4.dp, 40.dp).background(accentColor, RoundedCornerShape(2.dp)))
            Column(Modifier.weight(1f)) {
                Text(supp.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, textDecoration = if (taken) TextDecoration.LineThrough else null, color = if (taken) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface))
                doseText(supp.dosage, supp.unit)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = accentColor.copy(alpha = if (taken) 0.5f else 0.9f)) }
            }
            if (onPostpone != null) {
                IconButton(onClick = onPostpone, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Update, contentDescription = s.markTakenShift, tint = accentColor, modifier = Modifier.size(22.dp))
                }
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(44.dp).scale(checkScale).background(if (taken) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), CircleShape)) {
                Icon(if (taken) Icons.Default.Check else Icons.Outlined.CheckCircle, contentDescription = if (taken) s.undoDone else s.markDone, tint = if (taken) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun SupplementManageSheetContent(allSupplements: List<Supplement>, lastTakenMap: Map<Long, LocalDate>, today: LocalDate, accentGreen: Color, onAdd: () -> Unit, onEdit: (Supplement) -> Unit, onDelete: (Supplement) -> Unit) {
    val s = LocalStrings.current
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.supplements, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Button(onClick = onAdd, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), colors = ButtonDefaults.buttonColors(containerColor = accentGreen, contentColor = MaterialTheme.colorScheme.onPrimary)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(s.add, style = MaterialTheme.typography.labelMedium)
            }
        }
        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
        if (allSupplements.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("💊", fontSize = 36.sp); Text(s.noSupplementsInList, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, bottom = 16.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 480.dp)) {
                items(allSupplements, key = { it.id }) { supp ->
                    SupplementManageCard(supplement = supp, lastTakenDate = lastTakenMap[supp.id], today = today, onEdit = { onEdit(supp) }, onDelete = { onDelete(supp) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupplementFormDialog(
    existing: Supplement?,
    onDismiss: () -> Unit,
    onSave: (SupplementInput) -> Unit
) {
    val s = LocalStrings.current

    val colors = appColors()

    var name           by remember { mutableStateOf(existing?.name     ?: "") }
    var dosage         by remember { mutableStateOf(existing?.dosage   ?: "") }
    var unit           by remember { mutableStateOf(existing?.unit     ?: "") }
    var color          by remember { mutableStateOf(existing?.colorTag ?: PRESET_COLORS[0]) }
    var morning        by remember { mutableStateOf(existing?.morning  == 1L) }
    var noon           by remember { mutableStateOf(existing?.noon     == 1L) }
    var evening        by remember { mutableStateOf(existing?.evening  == 1L) }
    var intervalStr    by remember { mutableStateOf(existing?.repeatType?.toIntOrNull()?.toString() ?: "1") }
    var notes          by remember { mutableStateOf(existing?.notes ?: "") }
    var reminderEnabled by remember { mutableStateOf(existing?.reminderHour != null) }
    var reminderHour   by remember { mutableStateOf(existing?.reminderHour?.toInt()   ?: 8) }
    var reminderMinute by remember { mutableStateOf(existing?.reminderMinute?.toInt() ?: 0) }
    var showTimePicker by remember { mutableStateOf(false) }

    val intervalDays = intervalStr.toIntOrNull() ?: 0
    val isValid      = name.isNotBlank() && (morning || noon || evening) && intervalDays >= 1

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) s.editSupplement else s.addSupplement) },
        text  = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(s.supplementName) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                val unitOptions  = listOf("mg", "mcg", "g", "ml", "IU", "kapsül/tablet")
                var unitExpanded by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dosage, onValueChange = { dosage = it }, label = { Text(s.dose) }, singleLine = true, modifier = Modifier.weight(1.6f))
                    ExposedDropdownMenuBox(expanded = unitExpanded, onExpandedChange = { unitExpanded = it }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = unit, onValueChange = {}, readOnly = true, label = { Text(s.unit) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) }, singleLine = true, modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true))
                        ExposedDropdownMenu(expanded = unitExpanded, onDismissRequest = { unitExpanded = false }) {
                            unitOptions.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { unit = option; unitExpanded = false }) }
                        }
                    }
                }

                Text("${s.timeOfDay} *", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("☀️ ${s.morning}" to morning, "🌤 ${s.noon}" to noon, "🌙 ${s.evening}" to evening).forEachIndexed { idx, (label, checked) ->
                        FilterChip(selected = checked, onClick = { when (idx) { 0 -> morning = !morning; 1 -> noon = !noon; 2 -> evening = !evening } }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f))
                    }
                }
                if (!morning && !noon && !evening) Text(s.atLeastOneTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value           = intervalStr,
                        onValueChange   = { v -> if (v.length <= 3) intervalStr = v.filter { it.isDigit() } },
                        label           = { Text("${s.everyNDays} *") },
                        singleLine      = true,
                        isError         = intervalDays < 1,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier        = Modifier.weight(1f),
                        suffix          = { Text(s.dayUnit) }
                    )
                    if (intervalDays >= 1) {
                        Text(intervalLabel(intervalStr), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                Text(s.color, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESET_COLORS.forEach { hex ->
                        val c = remember(hex) { hexToColor(hex) }
                        Box(modifier = Modifier.size(28.dp).background(c, CircleShape).border(if (color == hex) 2.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape).clickable { color = hex })
                    }
                }

                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(s.notes) }, maxLines = 3, modifier = Modifier.fillMaxWidth())

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(s.reminder, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (reminderEnabled) Text(formatHourMinute(reminderHour, reminderMinute), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (reminderEnabled) OutlinedButton(onClick = { showTimePicker = true }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) { Text(s.changeTime, fontSize = 12.sp) }
                        Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        SupplementInput(
                            name           = name.trim(),
                            dosage         = dosage.trim().ifBlank { null },
                            unit           = unit.trim().ifBlank { null },
                            colorTag       = color,
                            morning        = morning,
                            noon           = noon,
                            evening        = evening,
                            intervalDays   = intervalDays,
                            notes          = notes.trim().ifBlank { null },
                            reminderHour   = if (reminderEnabled) reminderHour else null,
                            reminderMinute = if (reminderEnabled) reminderMinute else null
                        )
                    )
                },
                colors  = ButtonDefaults.buttonColors(containerColor = colors.suppGreen, contentColor = MaterialTheme.colorScheme.onPrimary),
                enabled = isValid
            ) { Text(if (existing != null) s.update else s.add) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(initialHour = reminderHour, initialMinute = reminderMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title   = { Text(s.reminderTime) },
            text    = { TimePicker(state = timePickerState) },
            confirmButton = { TextButton(onClick = { reminderHour = timePickerState.hour; reminderMinute = timePickerState.minute; showTimePicker = false }) { Text(s.ok) } },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(s.cancel) } }
        )
    }
}

fun hexToColor(hex: String): Color {
    return try {
        val clean = hex.trimStart('#')
        when (clean.length) {
            6 -> Color(red = clean.substring(0, 2).toInt(16) / 255f, green = clean.substring(2, 4).toInt(16) / 255f, blue = clean.substring(4, 6).toInt(16) / 255f)
            8 -> Color(alpha = clean.substring(0, 2).toInt(16) / 255f, red = clean.substring(2, 4).toInt(16) / 255f, green = clean.substring(4, 6).toInt(16) / 255f, blue = clean.substring(6, 8).toInt(16) / 255f)
            else -> Color.Gray
        }
    } catch (e: Exception) { Color.Gray }
}

@Composable
fun SupplementManageCard(supplement: Supplement, lastTakenDate: LocalDate?, today: LocalDate, onEdit: () -> Unit, onDelete: () -> Unit) {
    val s            = LocalStrings.current
    val accentColor  = remember(supplement.colorTag) { hexToColor(supplement.colorTag) }
    val timeBadges   = buildList { if (supplement.morning == 1L) add("☀️"); if (supplement.noon == 1L) add("🌤"); if (supplement.evening == 1L) add("🌙") }
    val interval     = intervalDaysOf(supplement.repeatType)
    val daysSince    = lastTakenDate?.daysUntil(today)
    val daysLeft     = if (daysSince != null) (interval - daysSince).coerceAtLeast(0) else 0
    val nextInfo     = when { lastTakenDate == null -> null; daysLeft == 0 -> "${s.canTakeToday} ✓"; else -> s.daysUntilNext(daysLeft) }

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.07f)), elevation = CardDefaults.cardElevation(0.dp)) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(4.dp, 36.dp).background(accentColor, RoundedCornerShape(2.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(supplement.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    doseText(supplement.dosage, supplement.unit)?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = accentColor)
                        Text("·", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(timeBadges.joinToString(" "), style = MaterialTheme.typography.labelMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔁 ${intervalLabel(supplement.repeatType)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    if (nextInfo != null) {
                        Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                        Text(nextInfo, style = MaterialTheme.typography.labelSmall, color = if (nextInfo.contains("✓")) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                }
            }
            IconButton(onClick = onEdit,   modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Edit,   contentDescription = s.edit, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Delete, contentDescription = s.delete,     modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)) }
        }
    }
}
