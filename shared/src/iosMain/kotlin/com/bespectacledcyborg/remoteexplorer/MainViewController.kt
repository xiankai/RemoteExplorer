package com.bespectacledcyborg.remoteexplorer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bespectacledcyborg.remoteexplorer.data.SmbConnector
import com.bespectacledcyborg.remoteexplorer.data.crypto.CredentialCipher
import com.bespectacledcyborg.remoteexplorer.data.db.openAppDatabase
import com.bespectacledcyborg.remoteexplorer.data.perf.LoadMetrics
import com.bespectacledcyborg.remoteexplorer.data.registerImageLoader
import com.bespectacledcyborg.remoteexplorer.ui.components.AppVersion
import com.bespectacledcyborg.remoteexplorer.ui.components.LocalAppVersion
import com.bespectacledcyborg.remoteexplorer.ui.components.LocalLoadMetrics
import com.bespectacledcyborg.remoteexplorer.ui.components.MainView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController

fun mainViewController(
    connector: SmbConnector,
    credentialCipher: CredentialCipher,
    version: AppVersion,
): UIViewController {
    val platform = IosPlatform(connector)
    val graph = AppGraph(platform, openAppDatabase(credentialCipher), Dispatchers.IO, LoadMetrics.NONE)
    CoroutineScope(Dispatchers.IO).launch {
        val settings = graph.storedSettings()
        platform.applyThemeMode(settings.themeMode)
        registerImageLoader(settings.maxStorageCacheSize)
    }
    return ComposeUIViewController {
        CompositionLocalProvider(
            LocalLoadMetrics provides LoadMetrics.NONE,
            LocalAppVersion provides version,
        ) {
            MainView(
                explorerViewModel = viewModel { graph.explorerViewModel() },
                settingsViewModel = viewModel { graph.settingsViewModel() },
            )
        }
    }
}
