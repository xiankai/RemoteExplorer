package com.bespectacledcyborg.remoteexplorer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bespectacledcyborg.remoteexplorer.data.db.openAppDatabase
import com.bespectacledcyborg.remoteexplorer.data.perf.SentryLoadMetrics
import com.bespectacledcyborg.remoteexplorer.data.registerImageLoader
import com.bespectacledcyborg.remoteexplorer.data.views.ExternalPlaybackService
import com.bespectacledcyborg.remoteexplorer.ui.components.AppVersion
import com.bespectacledcyborg.remoteexplorer.ui.components.LocalAppVersion
import com.bespectacledcyborg.remoteexplorer.ui.components.LocalLoadMetrics
import com.bespectacledcyborg.remoteexplorer.ui.components.MainView
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val appVersion = AppVersion(BuildConfig.VERSION_NAME, BuildConfig.COMMIT_SHA, BuildConfig.BUILD_TYPE)

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        ExternalPlaybackService.stop(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val loadMetrics = SentryLoadMetrics()
        val platform = AndroidPlatform(applicationContext)
        val graph = AppGraph(platform, openAppDatabase(applicationContext), Dispatchers.IO, loadMetrics)
        val explorerViewModel: ExplorerViewModel by viewModels {
            viewModelFactory { initializer { graph.explorerViewModel() } }
        }
        val settingsViewModel: SettingsViewModel by viewModels {
            viewModelFactory { initializer { graph.settingsViewModel() } }
        }

        CoroutineScope(Dispatchers.IO).launch {
            val settings = graph.storedSettings()
            platform.applyThemeMode(settings.themeMode)
            registerImageLoader(settings.maxStorageCacheSize)
        }

        setContent {
            CompositionLocalProvider(
                LocalLoadMetrics provides loadMetrics,
                LocalAppVersion provides appVersion,
            ) {
                MainView(
                    explorerViewModel = explorerViewModel,
                    settingsViewModel = settingsViewModel,
                )
            }
        }
    }
}
