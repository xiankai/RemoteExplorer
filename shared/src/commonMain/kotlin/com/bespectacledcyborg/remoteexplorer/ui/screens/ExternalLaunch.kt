package com.bespectacledcyborg.remoteexplorer.ui.screens

import androidx.compose.runtime.Composable
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel

@Composable
expect fun rememberExternalLauncher(explorerViewModel: ExplorerViewModel): (name: String, path: String) -> Unit
