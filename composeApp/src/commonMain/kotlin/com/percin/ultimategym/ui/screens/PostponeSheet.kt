package com.percin.ultimategym.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.database.Supplement
import com.percin.ultimategym.i18n.AppStrings
import com.percin.ultimategym.i18n.LocalStrings
import kotlinx.datetime.*
import kotlin.time.Clock
import kotlin.time.Instant
import com.percin.ultimategym.util.formatHourMinute

enum class PostponeUnit(val key: String) { HOUR("hour"), DAY("day"), WEEK("week"), MONTH("month") }

private class PostponeChoice(val id: String, val n: Int, val unit: PostponeUnit)

/**
 * Ertelenen bildirimin zamani.
 * Saat: simdiden itibaren n saat (5 dakikaya yukari yuvarlanir).
 * Gun / hafta / ay: n birim sonraki gun, takviyenin bildirim saatinde.
 */
fun postponeTargetMs(nowMs: Long, tz: TimeZone, n: Int, unit: PostponeUnit, hour: Int, minute: Int): Long {
    if (unit == PostponeUnit.HOUR) {
        val raw = nowMs + n * 3_600_000L
        return (raw + 299_999L) / 300_000L * 300_000L
    }
    val today = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(tz).date
    val target = when (unit) {
        PostponeUnit.DAY   -> today.plus(n, DateTimeUnit.DAY)
        PostponeUnit.WEEK  -> today.plus(n, DateTimeUnit.WEEK)
        else               -> today.plus(n, DateTimeUnit.MONTH)
    }
    return target.atStartOfDayIn(tz).toEpochMilliseconds() + (hour * 60L + minute) * 60_000L
}

private fun formatTarget(targetMs: Long, nowMs: Long, tz: TimeZone, s: AppStrings): String {
    val dt   = Instant.fromEpochMilliseconds(targetMs).toLocalDateTime(tz)
    val now  = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(tz).date
    val time = formatHourMinute(dt.hour, dt.minute)
    return when (now.daysUntil(dt.date)) {
        0    -> "${s.postponeToday} $time"
        1    -> "${s.postponeTomorrow} $time"
        else -> "${dt.date.day} ${monthName(dt.date.month, s)} $time"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostponeSheet(
    supplement: Supplement,
    accent: Color,
    onDismiss: () -> Unit,
    onConfirm: (targetMs: Long, markTaken: Boolean) -> Unit
) {
    val s     = LocalStrings.current
    val tz    = remember { TimeZone.currentSystemDefault() }
    val nowMs = remember { Clock.System.now().toEpochMilliseconds() }
    val hour   = supplement.reminderHour?.toInt() ?: 8
    val minute = supplement.reminderMinute?.toInt() ?: 0

    val choices = remember {
        listOf(
            PostponeChoice("h1", 1, PostponeUnit.HOUR),
            PostponeChoice("h3", 3, PostponeUnit.HOUR),
            PostponeChoice("d1", 1, PostponeUnit.DAY),
            PostponeChoice("d2", 2, PostponeUnit.DAY),
            PostponeChoice("w1", 1, PostponeUnit.WEEK),
            PostponeChoice("m1", 1, PostponeUnit.MONTH)
        )
    }

    var selId       by remember { mutableStateOf("d1") }
    var customN     by remember { mutableIntStateOf(3) }
    var customUnit  by remember { mutableStateOf(PostponeUnit.DAY) }
    var markTaken   by remember { mutableStateOf(false) }

    fun choiceLabel(c: PostponeChoice) = if (c.id == "d1") s.postponeTomorrow else s.postponeDuration(c.n, c.unit.key)

    val current  = choices.firstOrNull { it.id == selId }
    val curN     = current?.n ?: customN
    val curUnit  = current?.unit ?: customUnit
    val curLabel = if (current != null) choiceLabel(current) else s.postponeDuration(customN, customUnit.key)
    val targetMs = postponeTargetMs(nowMs, tz, curN, curUnit, hour, minute)

    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape            = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor   = MaterialTheme.colorScheme.surface,
        tonalElevation   = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(s.postponeTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
            Text(nameWithDose(supplement.name, supplement.dosage, supplement.unit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp))
            Spacer(Modifier.height(4.dp))

            choices.forEach { c ->
                PostponeRow(
                    label    = choiceLabel(c),
                    result   = formatTarget(postponeTargetMs(nowMs, tz, c.n, c.unit, hour, minute), nowMs, tz, s),
                    selected = selId == c.id,
                    accent   = accent,
                    onClick  = { selId = c.id }
                )
            }

            PostponeRow(
                label    = s.postponeCustom,
                result   = formatTarget(postponeTargetMs(nowMs, tz, customN, customUnit, hour, minute), nowMs, tz, s),
                selected = selId == "custom",
                accent   = accent,
                onClick  = { selId = "custom" }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalIconButton(onClick = { selId = "custom"; customN = (customN - 1).coerceAtLeast(1) }) {
                        Icon(Icons.Default.Remove, contentDescription = "−")
                    }
                    Text(customN.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 36.dp))
                    FilledTonalIconButton(onClick = { selId = "custom"; customN = (customN + 1).coerceAtMost(99) }) {
                        Icon(Icons.Default.Add, contentDescription = "+")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    PostponeUnit.entries.forEach { u ->
                        FilterChip(
                            selected = selId == "custom" && customUnit == u,
                            onClick  = { selId = "custom"; customUnit = u },
                            label    = { Text(s.postponeUnitLabel(u.key), maxLines = 1, fontSize = 13.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.postponeMarkTaken, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(checked = markTaken, onCheckedChange = { markTaken = it }, colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = onAccent))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text(s.cancel) }
                Button(
                    onClick  = { onConfirm(targetMs, markTaken) },
                    modifier = Modifier.weight(2f).height(52.dp),
                    colors   = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent)
                ) {
                    Text("${if (markTaken) s.postponeTakenBtn else s.postponeBtn} · $curLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PostponeRow(
    label: String,
    result: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    extra: (@Composable ColumnScope.() -> Unit)? = null
) {
    Surface(
        shape    = RoundedCornerShape(14.dp),
        color    = if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border   = if (selected) BorderStroke(1.dp, accent) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = accent))
                Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(result, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (extra != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 46.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = extra
                )
            }
        }
    }
}
