package com.bespectacledcyborg.remoteexplorer.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.bespectacledcyborg.remoteexplorer.data.PLAYBACK_TYPES
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackStart
import com.bespectacledcyborg.remoteexplorer.ui.platform.showToast
import com.bespectacledcyborg.remoteexplorer.ui.platform.topViewController
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel
import com.bespectacledcyborg.remoteexplorer.utils.Utils
import kotlinx.coroutines.launch
import platform.Foundation.NSURL

@Composable
actual fun rememberExternalLauncher(explorerViewModel: ExplorerViewModel): (name: String, path: String) -> Unit {
    val scope = rememberCoroutineScope()
    return remember(explorerViewModel, scope) {
        { name, path ->
            if (Utils.guessIconType(name) in PLAYBACK_TYPES) {
                val canonical = explorerViewModel.canonicalIdentity(path)
                val url = NSURL(string = explorerViewModel.getUrl(path))
                scope.launch {
                    val start = explorerViewModel.playbackStart(canonical)
                    presentPlayer(url, start) { stopped ->
                        explorerViewModel.recordStoppedAt(canonical, stopped.positionMillis, stopped.durationMillis)
                    }
                }
            } else {
                showToast("Can't open ${name.substringAfterLast('.')} files on iOS")
            }
        }
    }
}

private fun presentPlayer(url: NSURL, start: PlaybackStart, onStopped: (StoppedAt) -> Unit) {
    val player = PlayerScreen(url, start, onStopped)
    topViewController()?.presentViewController(player, animated = true, completion = null)
}
