package com.bespectacledcyborg.remoteexplorer.ui.screens.header

import com.bespectacledcyborg.remoteexplorer.ui.platform.rememberConfirmation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable

@Composable
fun ConnectionDetailsButtons(
    deleteConnection: () -> Unit
) {
    val confirmDelete = rememberConfirmation("Are you sure you want to Delete?", deleteConnection)

    IconButton(
        onClick = confirmDelete,
        content = {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "Delete Connection",
            )
        }
    )

}