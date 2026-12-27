package com.percin.ultimategym.ui.components.backup

import com.percin.ultimategym.data.backup.FullBackup

sealed interface BackupUiState {
    data object Idle    : BackupUiState
    data object Loading : BackupUiState
    data class  Error(val message: String) : BackupUiState
    data class  AwaitingProgramNames(val backup: FullBackup) : BackupUiState
}