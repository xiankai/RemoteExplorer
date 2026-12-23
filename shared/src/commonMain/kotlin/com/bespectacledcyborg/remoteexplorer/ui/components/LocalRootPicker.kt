package com.bespectacledcyborg.remoteexplorer.ui.components

import androidx.compose.runtime.Composable

@Composable
expect fun LocalRootPickerDialog(
    initial: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
)
