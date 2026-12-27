package com.percin.ultimategym.ui.components

import androidx.compose.runtime.Composable

@Composable
expect fun QrScannerScreen(
    onResult : (String) -> Unit,
    onDismiss: () -> Unit
)