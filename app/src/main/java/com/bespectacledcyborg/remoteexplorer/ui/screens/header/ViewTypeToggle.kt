package com.bespectacledcyborg.remoteexplorer.ui.screens.header

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.bespectacledcyborg.remoteexplorer.data.ViewType

@Composable
fun ViewTypeToggle(current: ViewType, onSelect: (ViewType) -> Unit) {
    IconButton(onClick = { onSelect(current.toggled()) }) {
        Icon(current.icon(), contentDescription = "Layout: ${current.label()}, tap for ${current.toggled().label()}")
    }
}

fun ViewType.icon(): ImageVector = when (this) {
    ViewType.GRID -> Icons.Filled.GridView
    ViewType.LIST -> Icons.AutoMirrored.Filled.ViewList
}

private fun ViewType.label(): String = name.lowercase()
