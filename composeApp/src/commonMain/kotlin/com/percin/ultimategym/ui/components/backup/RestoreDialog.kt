package com.percin.ultimategym.ui.components.backup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.backup.BackupProgram
import com.percin.ultimategym.data.backup.FullBackup
import com.percin.ultimategym.i18n.LocalStrings
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role

@Composable
fun RestoreDialog(
    backup: FullBackup,
    onDismiss: () -> Unit,
    onConfirm: (programNames: Map<Long, String>, includeSupplements: Boolean) -> Unit
) {
    val s = LocalStrings.current
    val nameStates = remember(backup) {
        backup.programs.associate { it.id to mutableStateOf("") }
    }
    val supplementCount    = remember(backup) { backup.supplements.count { it.isActive } }
    var includeSupplements by remember(backup) { mutableStateOf(supplementCount > 0) }

    AlertDialog(
        onDismissRequest  = onDismiss,
        containerColor    = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        shape             = RoundedCornerShape(20.dp),
        title = {
            Column {
                Text(s.importPrograms, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${s.source}: ${backup.deviceName}",
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        },
        text = {
            LazyColumn(
                modifier            = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(backup.programs, key = { it.id }) { program ->
                    ProgramNameField(
                        program   = program,
                        nameState = nameStates[program.id]!!
                    )
                }
                if (supplementCount > 0) {
                    item(key = "supplements") {
                        SupplementsCheckbox(supplementCount, includeSupplements) { includeSupplements = it }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(nameStates.mapValues { (_, s) -> s.value }, includeSupplements) },
                shape   = RoundedCornerShape(12.dp)
            ) {
                Text(s.importBtn, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    )
}

@Composable
private fun SupplementsCheckbox(count: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val s = LocalStrings.current
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column {
            Text(s.restoreSupplements(count), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
            Text(s.restoreSupplementsHint, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ProgramNameField(
    program: BackupProgram,
    nameState: MutableState<String>
) {
    OutlinedTextField(
        value         = nameState.value,
        onValueChange = { nameState.value = it },
        label         = { Text(program.name) },
        placeholder   = { Text(program.name, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
        modifier      = Modifier.fillMaxWidth(),
        singleLine    = true,
        shape         = RoundedCornerShape(12.dp)
    )
}