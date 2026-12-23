package com.bespectacledcyborg.remoteexplorer.ui.components

import androidx.compose.runtime.Composable

@Composable
actual fun LocalRootPickerDialog(
    initial: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) = Unit
