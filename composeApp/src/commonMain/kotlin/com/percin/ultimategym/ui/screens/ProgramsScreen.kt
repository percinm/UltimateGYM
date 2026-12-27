package com.percin.ultimategym.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import com.percin.ultimategym.data.backup.toQrProgram
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.AppCache
import com.percin.ultimategym.data.UltimateGymRepository
import com.percin.ultimategym.data.backup.BackupService
import com.percin.ultimategym.data.backup.FileSharingHandler
import com.percin.ultimategym.database.Exercise
import com.percin.ultimategym.database.ProgramDay
import com.percin.ultimategym.database.ProgramExercise
import com.percin.ultimategym.database.ProgramExerciseSet
import com.percin.ultimategym.database.WorkoutProgram
import com.percin.ultimategym.i18n.LocalStrings
import com.percin.ultimategym.ui.components.backup.BackupUiState
import com.percin.ultimategym.ui.components.backup.ProgramQrDialog
import com.percin.ultimategym.ui.components.backup.QrImportDialog
import com.percin.ultimategym.ui.components.backup.RestoreDialog
import com.percin.ultimategym.util.deviceName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.percin.ultimategym.data.isRestDay
import com.percin.ultimategym.notification.NotificationScheduler
import com.percin.ultimategym.util.toWeightOrNull
import com.percin.ultimategym.util.toWeightText
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

@Composable
fun ConfirmDeleteDialog(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest  = onDismiss,
        containerColor    = MaterialTheme.colorScheme.surfaceVariant,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor  = MaterialTheme.colorScheme.onSurfaceVariant,
        title             = { Text(s.deleteConfirmTitle, fontWeight = FontWeight.Bold) },
        text              = { Text(message) },
        confirmButton     = {
            Button(
                onClick = onConfirm,
                colors  = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor   = MaterialTheme.colorScheme.onError
                ),
                shape = RoundedCornerShape(12.dp)
            ) { Text(s.delete, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@Composable
fun SwipeToDeleteWrapper(
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    val s = LocalStrings.current
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onDelete()
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state                       = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent           = {
            val progress = dismissState.progress
            val active   = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = (progress * 1.5f).coerceIn(0f, 1f))),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    modifier              = Modifier.padding(end = 20.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (active) Text(s.delete, color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Icon(Icons.Default.Delete, contentDescription = s.delete, tint = MaterialTheme.colorScheme.onError)
                }
            }
        }
    ) { content() }
}

@Composable
fun ProgramsScreen(
    repository: UltimateGymRepository?,
    fileSharingHandler: FileSharingHandler?,
    scheduler: NotificationScheduler?
) {
    val activeProgram = remember(repository) { repository?.getActiveProgram() }
        ?.collectAsState(initial = null)?.value

    var selectedProgramId by remember { mutableStateOf(AppCache.activeProgramId) }
    var initialized       by remember { mutableStateOf(AppCache.programsLoaded) }

    if (!initialized && activeProgram != null) {
        selectedProgramId = activeProgram.id
        initialized = true
    }

    LaunchedEffect(activeProgram) {
        if (activeProgram == null) initialized = false
    }

    val allProgramsFlow = remember(repository) { repository?.getAllPrograms() }
    val programsLoaded2 = allProgramsFlow?.collectAsState(initial = null)?.value != null

    LaunchedEffect(programsLoaded2) {
        if (programsLoaded2 && !initialized) initialized = true
    }

    LaunchedEffect(activeProgram, initialized) {
        if (initialized) {
            AppCache.activeProgramId = activeProgram?.id
            AppCache.programsLoaded  = true
        }
    }

    if (!initialized) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    Crossfade(
        targetState = selectedProgramId,
        animationSpec = tween(300),
        label = "programs_nav"
    ) { programId ->
        if (programId == null) {
            ProgramListScreen(
                repository               = repository,
                fileSharingHandler       = fileSharingHandler,
                scheduler                = scheduler,
                openAddDialogImmediately = initialized && activeProgram == null,
                onProgramClick           = { selectedProgramId = it }
            )
        } else {
            ProgramDetailScreen(repository, programId) {
                selectedProgramId = null
            }
        }
    }
}

@Composable
private fun BackupMenuButton(loading: Boolean, onSave: () -> Unit, onShare: () -> Unit) {
    val s = LocalStrings.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = !loading) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Backup, contentDescription = s.backup, modifier = Modifier.size(22.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text        = { Text(s.saveBackupToFile) },
                leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) },
                onClick     = { expanded = false; onSave() }
            )
            DropdownMenuItem(
                text        = { Text(s.shareBackup) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                onClick     = { expanded = false; onShare() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramListScreen(
    repository: UltimateGymRepository?,
    fileSharingHandler: FileSharingHandler?,
    scheduler: NotificationScheduler?,
    openAddDialogImmediately: Boolean = false,
    onProgramClick: (Long) -> Unit
) {
    val s = LocalStrings.current
    if (repository == null || fileSharingHandler == null) return

    val scope  = rememberCoroutineScope()
    val backup = remember(repository, fileSharingHandler) {
        BackupService(repository, fileSharingHandler)
    }

    val programs      by remember(repository) { repository.getAllPrograms() }.collectAsState(initial = null)
    val activeProgram by remember(repository) { repository.getActiveProgram() }.collectAsState(initial = null)

    var showAddDialog        by remember { mutableStateOf(openAddDialogImmediately) }
    var showManageExercises  by remember { mutableStateOf(false) }
    var backupUiState        by remember { mutableStateOf<BackupUiState>(BackupUiState.Idle) }
    var pendingDeleteProgram by remember { mutableStateOf<WorkoutProgram?>(null) }
    var renamingProgram      by remember { mutableStateOf<WorkoutProgram?>(null) }
    var qrProgram            by remember { mutableStateOf<WorkoutProgram?>(null) }
    var showQrScanner        by remember { mutableStateOf(false) }
    var scannedQrProgram     by remember { mutableStateOf<com.percin.ultimategym.data.backup.QrProgram?>(null) }
    var qrScanFailed         by remember { mutableStateOf(false) }
    val snackbarHostState    = remember { SnackbarHostState() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost   = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title  = { Text(s.programsTitle, fontWeight = FontWeight.Bold, fontSize = 22.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            backupUiState = BackupUiState.Loading
                            backup.pickAndParseBackup(s.fileNotSelected)
                                .onSuccess { backupUiState = BackupUiState.AwaitingProgramNames(it) }
                                .onFailure {
                                    backupUiState = if (it.message != s.fileNotSelected)
                                        BackupUiState.Error(it.message ?: s.fileReadError)
                                    else BackupUiState.Idle
                                }
                        }
                    }) {
                        Icon(Icons.Default.CloudDownload, contentDescription = s.restore, modifier = Modifier.size(22.dp))
                    }
                    BackupMenuButton(
                        loading = backupUiState is BackupUiState.Loading,
                        onSave  = {
                            scope.launch {
                                backupUiState = BackupUiState.Loading
                                runCatching { backup.exportToFile(deviceName()) }
                                    .onSuccess { saved ->
                                        backupUiState = BackupUiState.Idle
                                        if (saved) snackbarHostState.showSnackbar(s.backupSaved)
                                    }
                                    .onFailure { backupUiState = BackupUiState.Error(s.fileSaveError) }
                            }
                        },
                        onShare = {
                            scope.launch {
                                backupUiState = BackupUiState.Loading
                                runCatching { backup.exportAndShare(deviceName(), s.shareBackup) }
                                    .onSuccess { backupUiState = BackupUiState.Idle }
                                    .onFailure { backupUiState = BackupUiState.Error(it.message ?: s.error) }
                            }
                        }
                    )
                    IconButton(onClick = { showManageExercises = true }) {
                        Icon(Icons.Default.FitnessCenter, contentDescription = s.manageExercises, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = { showQrScanner = true }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = s.scanQr, modifier = Modifier.size(22.dp))
                    }
                    PrimaryAddButton(s.addProgram) { showAddDialog = true }
                }
            )
        }
    ) { padding ->
        when {
            programs == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            programs.isNullOrEmpty() -> {
                EmptyProgramsContent(modifier = Modifier.fillMaxSize().padding(padding), onAddClick = { showAddDialog = true })
            }
            else -> {
                LazyColumn(
                    modifier            = Modifier.fillMaxSize().padding(padding),
                    contentPadding      = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(programs ?: emptyList(), key = { it.id }) { program ->
                        SwipeToDeleteWrapper(onDelete = { pendingDeleteProgram = program }) {
                            ProgramItem(
                                program    = program,
                                isActive   = activeProgram?.id == program.id,
                                onClick    = { onProgramClick(program.id) },
                                onActivate = { scope.launch { repository.setActiveProgram(program.id) } },
                                onRename   = { renamingProgram = program },
                                onQr       = { qrProgram = program }
                            )
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            AddProgramDialog(
                onDismiss = { showAddDialog = false },
                onConfirm = { name ->
                    scope.launch {
                        repository.insertProgram(name, false)
                        if (programs.isNullOrEmpty()) {
                            repository.getAllProgramsOnce().firstOrNull()
                                ?.let { repository.setActiveProgram(it.id) }
                        }
                        showAddDialog = false
                    }
                }
            )
        }

        if (showManageExercises) {
            ManageExercisesDialog(repository = repository, onDismiss = { showManageExercises = false })
        }
    }

    when (val state = backupUiState) {
        is BackupUiState.AwaitingProgramNames -> {
            RestoreDialog(
                backup    = state.backup,
                onDismiss = { backupUiState = BackupUiState.Idle },
                onConfirm = { names, includeSupplements ->
                    scope.launch {
                        backupUiState = BackupUiState.Loading
                        backup.restore(state.backup, names, includeSupplements) { id, input ->
                            scheduler?.scheduleReminder(id, input, s)
                        }
                            .onSuccess { backupUiState = BackupUiState.Idle }
                            .onFailure { backupUiState = BackupUiState.Error(it.message ?: s.error) }
                    }
                }
            )
        }
        is BackupUiState.Error -> {
            AlertDialog(
                onDismissRequest  = { backupUiState = BackupUiState.Idle },
                containerColor    = MaterialTheme.colorScheme.surfaceVariant,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                title             = { Text(s.error) },
                text              = { Text(state.message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                confirmButton     = { TextButton(onClick = { backupUiState = BackupUiState.Idle }) { Text(s.ok) } }
            )
        }
        else -> Unit
    }

    pendingDeleteProgram?.let { program ->
        ConfirmDeleteDialog(
            message   = s.programDeleteConfirm(program.name),
            onConfirm = {
                scope.launch { repository.deleteProgram(program.id) }
                pendingDeleteProgram = null
            },
            onDismiss = { pendingDeleteProgram = null }
        )
    }

    renamingProgram?.let { program ->
        ModernInputDialog(
            title        = s.renameProgram,
            label        = s.programName,
            initialValue = program.name,
            onDismiss    = { renamingProgram = null },
            onConfirm    = { newName ->
                scope.launch { repository.renameProgram(program.id, newName) }
                renamingProgram = null
            }
        )
    }

    qrProgram?.let { program ->
        ProgramQrDialog(
            programId   = program.id,
            programName = program.name,
            repository  = repository,
            onDismiss   = { qrProgram = null }
        )
    }

    if (showQrScanner) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showQrScanner = false },
            properties       = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            com.percin.ultimategym.ui.components.QrScannerScreen(
                onResult  = { raw ->
                    showQrScanner = false
                    val parsed = raw.toQrProgram()
                    if (parsed != null) scannedQrProgram = parsed else qrScanFailed = true
                },
                onDismiss = { showQrScanner = false }
            )
        }
    }

    if (qrScanFailed) {
        AlertDialog(
            onDismissRequest = { qrScanFailed = false },
            title            = { Text(s.error) },
            text             = { Text(s.qrInvalid) },
            confirmButton    = { TextButton(onClick = { qrScanFailed = false }) { Text(s.ok) } }
        )
    }

    scannedQrProgram?.let { qr ->
        QrImportDialog(
            qrProgram  = qr,
            repository = repository,
            onDismiss  = { scannedQrProgram = null },
            onImported = { scannedQrProgram = null }
        )
    }
}

@Composable
private fun EmptyProgramsContent(modifier: Modifier = Modifier, onAddClick: () -> Unit) {
    val s = LocalStrings.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier         = Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) { Text("🏋️", fontSize = 32.sp) }
            Text(s.noProgramsYet, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(s.createFirstProgram, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onAddClick, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(s.createProgram, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ProgramItem(
    program: WorkoutProgram,
    isActive: Boolean,
    onClick: () -> Unit,
    onActivate: () -> Unit,
    onRename: () -> Unit,
    onQr: () -> Unit
) {
    val s = LocalStrings.current
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                clip  = true
                shape = RoundedCornerShape(16.dp)
            }
            .border(1.5.dp, if (isActive) primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth().height(3.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(Brush.horizontalGradient(listOf(primary, primary.copy(alpha = 0.6f))))
            )
        }
        Row(
            modifier          = Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) { Text(if (isActive) "✅" else "📋", fontSize = 20.sp) }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(program.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isActive) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(s.activeProgram, color = primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            IconButton(onClick = onRename, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Edit, contentDescription = s.edit, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onQr, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.QrCode, contentDescription = s.shareQr, modifier = Modifier.size(18.dp))
            }
            if (!isActive) {
                Spacer(modifier = Modifier.width(4.dp))
                OutlinedButton(
                    onClick        = onActivate,
                    shape          = RoundedCornerShape(10.dp),
                    border         = BorderStroke(1.dp, primary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier       = Modifier.height(34.dp)
                ) { Text(s.selectProgram, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
fun AddProgramDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val s = LocalStrings.current
    var name by remember { mutableStateOf("") }
    ModernFormDialog(
        title          = s.newProgram,
        onDismiss      = onDismiss,
        confirmText    = s.createProgram,
        confirmEnabled = name.isNotBlank(),
        onConfirm      = { onConfirm(name) }
    ) {
        ModernTextField(value = name, onValueChange = { name = it }, label = s.programName, leadingEmoji = "📋")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramDetailScreen(
    repository: UltimateGymRepository?,
    programId: Long,
    onBack: () -> Unit
) {
    val s                = LocalStrings.current
    val scope            = rememberCoroutineScope()
    var refreshTrigger   by remember { mutableStateOf(0) }
    val dayList          = remember { androidx.compose.runtime.snapshots.SnapshotStateList<ProgramDay>() }
    var isReordering     by remember { mutableStateOf(false) }
    var pendingDeleteDay by remember { mutableStateOf<ProgramDay?>(null) }
    var programName      by remember { mutableStateOf("") }
    var showAddDayDialog by remember { mutableStateOf(false) }

    val allExercises by remember(repository) { repository?.getAllExercises() }
        ?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) }

    LaunchedEffect(programId, refreshTrigger) {
        if (isReordering) return@LaunchedEffect
        val (name, days) = withContext(Dispatchers.IO) {
            val n = repository?.getProgramName(programId) ?: ""
            val d = repository?.getProgramDays(programId) ?: emptyList()
            n to d
        }
        programName = name
        dayList.clear()
        dayList.addAll(days)
    }

    val lazyListState = rememberLazyListState()
    val reorderState  = rememberReorderableLazyListState(lazyListState) { from, to ->
        dayList.add(to.index, dayList.removeAt(from.index))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.backButton)
                    }
                },
                title  = { Text(programName, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    PrimaryAddButton(s.addDayButton) { showAddDayDialog = true }
                }
            )
        }
    ) { padding ->
        if (dayList.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("📅", fontSize = 40.sp)
                    Text(s.noDaysYet, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Button(onClick = { showAddDayDialog = true }, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.addFirstDay, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            LazyColumn(
                state               = lazyListState,
                modifier            = Modifier.fillMaxSize().padding(padding),
                contentPadding      = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(dayList, key = { _, day -> day.id }) { index, day ->
                    ReorderableItem(reorderState, key = day.id) { isDragging ->
                        SwipeToDeleteWrapper(onDelete = { pendingDeleteDay = day }) {
                            ProgramDayItem(
                                day              = day,
                                dayNumber        = index + 1,
                                repository       = repository,
                                allExercises     = allExercises,
                                onRefresh        = { refreshTrigger++ },
                                reorderableScope = this,
                                isDragging       = isDragging,
                                onDragStart      = { isReordering = true },
                                onDragEnd        = {
                                    scope.launch {
                                        dayList.forEachIndexed { i, d -> repository?.updateDayOrder(d.id, i + 1) }
                                        AppCache.invalidateTodayExercises()
                                        isReordering = false
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showAddDayDialog) {
            AddDayDialog(
                onDismiss = { showAddDayDialog = false },
                onConfirm = { dayName ->
                    scope.launch {
                        repository?.insertProgramDay(programId, dayName, dayList.size + 1)
                        AppCache.invalidateTodayExercises()
                        refreshTrigger++
                        showAddDayDialog = false
                    }
                }
            )
        }
    }

    pendingDeleteDay?.let { day ->
        ConfirmDeleteDialog(
            message   = s.dayDeleteConfirm(day.dayName),
            onConfirm = {
                scope.launch {
                    repository?.deleteProgramDay(day.id)
                    AppCache.invalidateTodayExercises()
                    refreshTrigger++
                }
                pendingDeleteDay = null
            },
            onDismiss = { pendingDeleteDay = null }
        )
    }
}

@Composable
fun ProgramDayItem(
    day: ProgramDay,
    dayNumber: Int,
    repository: UltimateGymRepository?,
    allExercises: List<Exercise>,
    onRefresh: () -> Unit,
    reorderableScope: ReorderableCollectionItemScope,
    isDragging: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit
) {
    val s     = LocalStrings.current
    val scope = rememberCoroutineScope()
    var showAddExerciseDialog by remember { mutableStateOf(false) }
    var showRenameDialog      by remember { mutableStateOf(false) }
    var exercises             by remember { mutableStateOf<List<ProgramExercise>>(emptyList()) }

    LaunchedEffect(day.id) {
        exercises = withContext(Dispatchers.IO) {
            repository?.getProgramExercises(day.id) ?: emptyList()
        }
    }

    val isRestDay = day.isRestDay

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (isDragging) 16.dp else 0.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("${s.dayPrefix} $dayNumber", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(day.dayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                IconButton(onClick = { showRenameDialog = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Edit, s.edit, modifier = Modifier.size(18.dp))
                }
                if (!isRestDay) {
                    Box(
                        modifier = Modifier
                            .size(32.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { showAddExerciseDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, s.addExercise, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                with(reorderableScope) {
                    Icon(Icons.Default.Menu, null, modifier = Modifier.size(22.dp).longPressDraggableHandle(onDragStarted = { onDragStart() }, onDragStopped = { onDragEnd() }))
                }
            }

            if (isRestDay) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier              = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("😴", fontSize = 18.sp)
                    Text(s.restDay, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            } else if (exercises.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                Spacer(modifier = Modifier.height(8.dp))
                ExerciseDragList(
                    exercises          = exercises,
                    allExercises       = allExercises,
                    repository         = repository,
                    dayId              = day.id,
                    scope              = scope,
                    onExercisesChanged = { exercises = it }
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text(s.noExercises, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }

    if (showAddExerciseDialog) {
        AddExerciseToDayDialog(
            allExercises   = allExercises,
            repository     = repository,
            onDismiss      = { showAddExerciseDialog = false },
            onAddExercises = { exerciseIds ->
                showAddExerciseDialog = false
                scope.launch {
                    repository?.addExercisesToDay(day.id, exerciseIds)
                    AppCache.invalidateTodayExercises()
                    exercises = repository?.getProgramExercises(day.id) ?: emptyList()
                }
            }
        )
    }

    if (showRenameDialog) {
        ModernInputDialog(
            title        = s.renameDay,
            label        = s.dayName,
            initialValue = day.dayName,
            onDismiss    = { showRenameDialog = false },
            onConfirm    = { newName ->
                scope.launch { repository?.renameProgramDay(day.id, newName); onRefresh() }
                showRenameDialog = false
            }
        )
    }
}

@Composable
fun ExerciseDragList(
    exercises: List<ProgramExercise>,
    allExercises: List<Exercise>,
    repository: UltimateGymRepository?,
    dayId: Long,
    scope: CoroutineScope,
    onExercisesChanged: (List<ProgramExercise>) -> Unit
) {
    val s = LocalStrings.current
    var exerciseList          by remember { mutableStateOf(exercises) }
    var pendingDeleteExercise by remember { mutableStateOf<ProgramExercise?>(null) }
    var editingExercise by remember { mutableStateOf<ProgramExercise?>(null) }
    var editingExerciseSets by remember { mutableStateOf<List<ProgramExerciseSet>>(emptyList()) }

    fun exerciseName(pe: ProgramExercise) = allExercises.find { it.id == pe.exerciseId }?.name ?: s.unknown

    suspend fun reloadExercises() {
        onExercisesChanged(repository?.getProgramExercises(dayId) ?: emptyList())
    }

    LaunchedEffect(exercises) {
        if (exerciseList != exercises) exerciseList = exercises
    }


    val validIds = remember(allExercises) {
        if (allExercises.isEmpty()) null else allExercises.map { it.id }.toSet()
    }

    LaunchedEffect(validIds) {
        val ids     = validIds ?: return@LaunchedEffect
        val cleaned = exerciseList.filter { it.exerciseId in ids }
        if (cleaned.size != exerciseList.size) {
            exerciseList = cleaned
            onExercisesChanged(cleaned)
        }
    }

    val visibleExercises = remember(exerciseList, validIds) {
        if (validIds == null) exerciseList else exerciseList.filter { it.exerciseId in validIds }
    }

    ReorderableColumn(
        modifier            = Modifier.fillMaxWidth(),
        list                = visibleExercises,
        onSettle            = { fromIndex, toIndex ->
            val mutable = exerciseList.toMutableList()
            mutable.add(toIndex, mutable.removeAt(fromIndex))
            exerciseList = mutable
            onExercisesChanged(mutable)
            scope.launch {
                mutable.forEachIndexed { i, pe -> repository?.updateProgramExerciseOrder(pe.id, i + 1) }
            }
        },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) { _, pe, isDragging ->
        key(pe.id) {
            val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "ex_drag")

            ReorderableItem {
                SwipeToDeleteWrapper(onDelete = { pendingDeleteExercise = pe }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(elevation, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(6.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            exerciseName(pe),
                            modifier   = Modifier.weight(1f),
                            fontSize   = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis
                        )

                        Text(
                            "${pe.sets} ${s.sets}",
                            color      = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize   = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        IconButton(
                            onClick  = {
                                scope.launch {
                                    val sets = repository?.getProgramExerciseSets(pe.id) ?: emptyList()
                                    editingExerciseSets = sets
                                    editingExercise     = pe
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Edit, s.edit,
                                modifier = Modifier.size(16.dp),
                                tint     = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Icon(
                            Icons.Default.Menu, null,
                            modifier = Modifier.size(18.dp).draggableHandle(),
                            tint     = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    pendingDeleteExercise?.let { pe ->
        ConfirmDeleteDialog(
            message   = s.exerciseRemoveConfirm(exerciseName(pe)),
            onConfirm = {
                scope.launch {
                    repository?.deleteProgramExercise(pe.id)
                    reloadExercises()
                }
                pendingDeleteExercise = null
            },
            onDismiss = { pendingDeleteExercise = null }
        )
    }

    editingExercise?.let { pe ->
        EditProgramExerciseDialog(
            exerciseName = exerciseName(pe),
            exercise     = pe,
            existingSets = editingExerciseSets,
            onDismiss    = { editingExercise = null },
            onConfirm    = { sets, setData ->
                scope.launch {
                    repository?.updateProgramExercise(pe.id, sets)
                    repository?.deleteProgramExerciseSets(pe.id)
                    setData.forEachIndexed { index, (weight, reps) ->
                        repository?.upsertProgramExerciseSet(
                            programExerciseId = pe.id,
                            setNumber         = index + 1,
                            weight            = weight,
                            reps              = reps
                        )
                    }
                    reloadExercises()
                }
                editingExercise = null
            }
        )
    }
}

@Composable
fun AddDayDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val s = LocalStrings.current
    var dayName by remember { mutableStateOf("") }
    ModernFormDialog(
        title          = s.addDay,
        onDismiss      = onDismiss,
        confirmText    = s.add,
        confirmEnabled = dayName.isNotBlank(),
        onConfirm      = { onConfirm(dayName) }
    ) {
        ModernTextField(value = dayName, onValueChange = { dayName = it }, label = s.dayNameHint, leadingEmoji = "📅")
    }
}

/** Bir gune ayni anda birden cok egzersiz eklenir; secim, arama degisse de korunur. */
@Composable
fun AddExerciseToDayDialog(
    allExercises: List<Exercise>,
    repository: UltimateGymRepository?,
    onDismiss: () -> Unit,
    onAddExercises: (List<Long>) -> Unit
) {
    val s         = LocalStrings.current
    val scope     = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var selectedIds by remember { mutableStateOf<List<Long>>(emptyList()) }   // secilme sirasi = eklenme sirasi
    var createdId   by remember { mutableStateOf<Long?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredExercises = remember(allExercises, searchQuery) {
        if (searchQuery.isBlank()) allExercises
        else allExercises.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }

    val exactMatchExists = remember(allExercises, searchQuery) {
        allExercises.any { it.name.equals(searchQuery.trim(), ignoreCase = true) }
    }

    // Yeni egzersiz listeye biraz sonra duser; gorununce ona kaydir.
    LaunchedEffect(createdId, filteredExercises) {
        val index = filteredExercises.indexOfFirst { it.id == createdId }
        if (index != -1) {
            listState.animateScrollToItem(index)
            createdId = null
        }
    }

    AlertDialog(
        onDismissRequest  = onDismiss,
        containerColor    = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        shape             = RoundedCornerShape(20.dp),
        title             = { Text(s.addExercise, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().imePadding()) {
                ExerciseSearchField(
                    value         = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder   = s.searchOrAddExercise
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier.height(280.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (searchQuery.isNotBlank() && !exactMatchExists) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(onClick = {
                                    val name = searchQuery.trim()
                                    searchQuery = ""   // dugme hemen kaybolur, cift dokunma iki kez eklemez
                                    scope.launch {
                                        val id = repository?.insertExercise(name) ?: return@launch
                                        selectedIds = selectedIds + id
                                        createdId   = id
                                    }
                                }, shape = RoundedCornerShape(10.dp)) {
                                    Icon(Icons.Default.Add, s.add, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("\"${searchQuery.trim()}\" ${s.addExerciseConfirm}", fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                            }
                        }

                        LazyColumn(state = listState, contentPadding = PaddingValues(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(filteredExercises, key = { it.id }) { exercise ->
                                val isSelected = exercise.id in selectedIds
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else androidx.compose.ui.graphics.Color.Transparent)
                                        .toggleable(value = isSelected, role = Role.Checkbox) { checked ->
                                            selectedIds = if (checked) selectedIds + exercise.id else selectedIds - exercise.id
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment     = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        exercise.name,
                                        color      = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        fontSize   = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier   = Modifier.weight(1f)
                                    )
                                    if (isSelected) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddExercises(selectedIds) },
                enabled = selectedIds.isNotEmpty(),
                shape   = RoundedCornerShape(12.dp)
            ) {
                val count = if (selectedIds.isEmpty()) "" else " (${selectedIds.size})"
                Text("${s.add}$count ✓", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

@Composable
fun ManageExercisesDialog(repository: UltimateGymRepository?, onDismiss: () -> Unit) {
    val s            = LocalStrings.current
    val scope        = rememberCoroutineScope()
    val allExercises = remember(repository) { repository?.getAllExercises() }
        ?.collectAsState(initial = emptyList())?.value ?: emptyList()
    var searchQuery  by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<Exercise?>(null) }

    val filtered = remember(allExercises, searchQuery) {
        if (searchQuery.isBlank()) allExercises
        else allExercises.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    BaseModernDialog(
        title         = s.exercisesTitle,
        onDismiss     = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.close, fontWeight = FontWeight.SemiBold) } }
    ) {
        ExerciseSearchField(value = searchQuery, onValueChange = { searchQuery = it }, placeholder = s.searchHint)
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.height(320.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(s.exerciseNotFound, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(filtered, key = { it.id }) { exercise ->
                        SwipeToDeleteWrapper(onDelete = { pendingDelete = exercise }) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(exercise.name, modifier = Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text("${filtered.size} ${s.exerciseCount}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
    }

    pendingDelete?.let { exercise ->
        ConfirmDeleteDialog(
            message   = s.exerciseDeleteConfirm(exercise.name),
            onConfirm = { scope.launch { repository?.deleteExercise(exercise.id) }; pendingDelete = null },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun ExerciseSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value         = value,
        onValueChange = onValueChange,
        placeholder   = { Text(placeholder) },
        leadingIcon   = { Icon(Icons.Default.Search, null) },
        modifier      = Modifier.fillMaxWidth(),
        singleLine    = true,
        shape         = RoundedCornerShape(12.dp)
    )
}

@Composable
fun BaseModernDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit = {},
    dismissButton: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest  = onDismiss,
        containerColor    = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        shape             = RoundedCornerShape(20.dp),
        title             = { Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text              = { Column(modifier = Modifier.fillMaxWidth().imePadding()) { content() } },
        confirmButton     = confirmButton,
        dismissButton     = dismissButton
    )
}

@Composable
fun ModernInputDialog(title: String, label: String, initialValue: String = "", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val s = LocalStrings.current
    var value by remember { mutableStateOf(initialValue) }
    ModernFormDialog(
        title          = title,
        confirmText    = s.save,
        confirmEnabled = value.isNotBlank(),
        onDismiss      = onDismiss,
        onConfirm      = { onConfirm(value) }
    ) {
        OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
    }
}

@Composable
fun ModernFormDialog(title: String, confirmText: String, confirmEnabled: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val s = LocalStrings.current
    BaseModernDialog(
        title     = title,
        onDismiss = onDismiss,
        confirmButton = { Button(onClick = onConfirm, enabled = confirmEnabled, shape = RoundedCornerShape(12.dp)) { Text(confirmText, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
        content       = content
    )
}

@Composable
fun ModernTextField(value: String, onValueChange: (String) -> Unit, label: String, leadingEmoji: String) {
    OutlinedTextField(
        value           = value,
        onValueChange   = onValueChange,
        label           = { Text(label) },
        leadingIcon     = { Text(leadingEmoji, fontSize = 16.sp) },
        singleLine      = true,
        modifier        = Modifier.fillMaxWidth(),
        shape           = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    )
}

@Composable
fun EditProgramExerciseDialog(
    exerciseName: String,
    exercise: ProgramExercise,
    existingSets: List<ProgramExerciseSet>,
    onDismiss: () -> Unit,
    onConfirm: (sets: Int, setData: List<Pair<Double?, Int?>>) -> Unit
) {
    val s       = LocalStrings.current
    var setsInt by remember { mutableStateOf(exercise.sets.toInt().coerceAtLeast(1)) }

    // Yazildigi gibi metin tutulur; sayiya kaydederken cevrilir. Yoksa "82," yazarken alan bosalir.
    var setData by remember {
        mutableStateOf(
            List(exercise.sets.toInt()) { i ->
                val saved = existingSets.getOrNull(i)
                Pair(saved?.weight?.toWeightText() ?: "", saved?.reps?.toString() ?: "")
            }
        )
    }

    // Yeni eklenen setler son setin degerleriyle dolar.
    fun changeSetCount(count: Int) {
        setsInt = count
        setData = List(count) { i -> setData.getOrNull(i) ?: setData.lastOrNull() ?: Pair("", "") }
    }

    ModernFormDialog(
        title          = exerciseName,
        confirmText    = s.save,
        confirmEnabled = true,
        onDismiss      = onDismiss,
        onConfirm      = {
            onConfirm(setsInt, setData.map { (weight, reps) -> Pair(weight.toWeightOrNull(), reps.trim().toIntOrNull()) })
        }
    ) {
        Column(
            modifier            = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(s.sets, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick  = { if (setsInt > 1) changeSetCount(setsInt - 1) },
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = s.decrease, modifier = Modifier.size(18.dp))
                    }
                    Text("$setsInt", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 32.dp), textAlign = TextAlign.Center)
                    IconButton(
                        onClick  = { if (setsInt < 20) changeSetCount(setsInt + 1) },
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = s.increase, modifier = Modifier.size(18.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            SetTableHeader()

            setData.forEachIndexed { index, (weight, reps) ->
                Row(
                    modifier          = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}",
                        modifier   = Modifier.width(36.dp),
                        style      = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    SetNumberField(
                        value         = weight,
                        onValueChange = { v ->
                            setData = setData.toMutableList().also {
                                it[index] = Pair(v, it[index].second)
                            }
                        },
                        keyboardType  = KeyboardType.Decimal
                    )
                    SetNumberField(
                        value         = reps,
                        onValueChange = { v ->
                            setData = setData.toMutableList().also {
                                it[index] = Pair(it[index].first, v)
                            }
                        },
                        keyboardType  = KeyboardType.Number
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryAddButton(
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Add,
            contentDescription = contentDescription,
            tint               = MaterialTheme.colorScheme.onPrimary,
            modifier           = Modifier.size(20.dp)
        )
    }
}
