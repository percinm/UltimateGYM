package com.percin.ultimategym.ui.components.backup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.AppCache
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.data.backup.QrExercise
import com.percin.ultimategym.data.backup.QrProgram
import com.percin.ultimategym.data.backup.QrProgramDay
import com.percin.ultimategym.data.backup.QrSetData
import com.percin.ultimategym.data.backup.toQrString
import com.percin.ultimategym.i18n.LocalStrings
import io.github.alexzhirkevich.qrose.options.*
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import kotlinx.coroutines.launch

@Composable
fun ProgramQrDialog(
    programId: Long,
    programName: String,
    repository: UltimateGymRepository,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val scope    = rememberCoroutineScope()
    var qrString by remember { mutableStateOf<String?>(null) }
    var loading  by remember { mutableStateOf(true) }
    var trimmed  by remember { mutableStateOf(false) }

    LaunchedEffect(programId) {
        scope.launch {
            val days = repository.getProgramDays(programId)
            val allExercises = repository.getAllExercisesOnce().associateBy { it.id }

            val qrDays = days.map { day ->
                val exercises = repository.getProgramExercises(day.id)
                QrProgramDay(
                    n = day.dayName,
                    e = exercises.mapNotNull { pe ->
                        val name    = allExercises[pe.exerciseId]?.name ?: return@mapNotNull null
                        val peSets = repository.getProgramExerciseSets(pe.id)
                        QrExercise(
                            n = name,
                            s = peSets.takeIf { it.isNotEmpty() }
                                ?.map { QrSetData(w = it.weight, r = it.reps?.toInt()) }
                        )
                    }
                )
            }

            val qrProgram = QrProgram(n = programName, d = qrDays)
            var encoded   = qrProgram.toQrString()
            // Cok buyuk veri QR'i asiri yogun yapar ve okunmaz hale getirir.
            if (encoded.length > 1800) {
                encoded = qrProgram.copy(
                    d = qrDays.map { day -> day.copy(e = day.e.map { it.copy(s = null) }) }
                ).toQrString()
                trimmed = true
            }
            qrString = encoded
            loading  = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor   = MaterialTheme.colorScheme.surface,
        shape            = RoundedCornerShape(20.dp),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("📤", fontSize = 28.sp)
                Spacer(Modifier.height(4.dp))
                Text(programName, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
            }
        },
        text = {
            Column(
                modifier            = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp))
                } else {
                    val data = qrString
                    if (data != null) {
                        val painter = rememberQrCodePainter(
                            data    = data,
                            // Yuvarlatilmis sekiller okunabilirligi dusurdugu icin varsayilan (kare) sekiller
                            colors  = QrColors(
                                dark = QrBrush.solid(Color(0xFF1A1A2E))
                            )
                        )

                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .background(Color.White, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter            = painter,
                                contentDescription = "Program QR Kodu",
                                modifier           = Modifier.fillMaxSize()
                            )
                        }

                        Text(
                            s.scanQrInfo,
                            style     = MaterialTheme.typography.bodySmall,
                            color     = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (trimmed) {
                            Text(
                                s.qrSetsOmitted,
                                style     = MaterialTheme.typography.labelSmall,
                                color     = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Text(s.qrError, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )
}

@Composable
fun QrImportDialog(
    qrProgram: QrProgram,
    repository: UltimateGymRepository,
    onDismiss: () -> Unit,
    onImported: () -> Unit
) {
    val s = LocalStrings.current
    val scope   = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var name    by remember { mutableStateOf(qrProgram.n) }

    var existingNames by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(Unit) {
        existingNames = repository.getAllProgramsOnce().map { it.name.trim().lowercase() }.toSet()
    }

    val isDuplicate = name.trim().lowercase() in existingNames

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor   = MaterialTheme.colorScheme.surface,
        shape            = RoundedCornerShape(20.dp),
        title = { Text(s.importProgram, fontWeight = FontWeight.Bold) },
        text  = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "${qrProgram.d.size} ${s.daysProgram}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                qrProgram.d.forEach { day ->
                    Text(
                        "• ${day.n}",
                        style      = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    day.e.forEach { ex ->
                        val setInfo = ex.s?.let { sets ->
                            val count  = sets.size
                            val weight = sets.mapNotNull { it.w }.lastOrNull()?.let { " · ${it.toInt()}kg" } ?: ""
                            val reps   = sets.mapNotNull { it.r }.lastOrNull()?.let { " · ${it}tk" } ?: ""
                            "  $count set$weight$reps"
                        } ?: ""
                        Text(
                            "  – ${ex.n}$setInfo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value         = name,
                    onValueChange = { name = it },
                    label         = { Text(s.programNameLabel) },
                    singleLine    = true,
                    isError       = isDuplicate,
                    supportingText = if (isDuplicate) {
                        { Text(s.duplicateName, color = MaterialTheme.colorScheme.error) }
                    } else null,
                    modifier      = Modifier.fillMaxWidth(),
                    shape         = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        repository.importQrProgram(qrProgram.copy(n = name.trim().ifBlank { qrProgram.n }))
                        AppCache.invalidateTodayExercises()
                        AppCache.programsLoaded = false
                        loading = false
                        onImported()
                    }
                },
                enabled = name.isNotBlank() && !isDuplicate && !loading,
                shape   = RoundedCornerShape(12.dp)
            ) {
                if (loading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(s.importBtn)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}
