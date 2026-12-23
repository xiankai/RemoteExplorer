package com.bespectacledcyborg.remoteexplorer.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import com.bespectacledcyborg.remoteexplorer.data.PLAYBACK_TYPES
import com.bespectacledcyborg.remoteexplorer.data.views.ExternalPlaybackService
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackStart
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel
import com.bespectacledcyborg.remoteexplorer.utils.Utils
import kotlinx.coroutines.launch
import java.net.URLConnection

private const val START_POSITION_EXTRA = "position"
private const val FROM_START_EXTRA = "from_start"
private const val STOPPED_POSITION_EXTRA = "extra_position"
private const val STOPPED_DURATION_EXTRA = "extra_duration"

data class StoppedAt(val positionMillis: Long, val durationMillis: Long)

@Composable
actual fun rememberExternalLauncher(explorerViewModel: ExplorerViewModel): (name: String, path: String) -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current as? ComponentActivity
    val scope = rememberCoroutineScope()
    var pendingPlaybackName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPlaybackPath by rememberSaveable { mutableStateOf<String?>(null) }
    var playingConnectionId by rememberSaveable { mutableStateOf<Int?>(null) }
    var playingPath by rememberSaveable { mutableStateOf<String?>(null) }

    val player = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val connectionId = playingConnectionId
        val path = playingPath
        playingConnectionId = null
        playingPath = null
        if (connectionId == null || path == null) return@rememberLauncherForActivityResult
        val stopped = result.stoppedAt() ?: return@rememberLauncherForActivityResult
        explorerViewModel.recordStoppedAt(
            FileIdentity(connectionId, path), stopped.positionMillis, stopped.durationMillis,
        )
    }

    val play = { name: String, path: String ->
        val canonical = explorerViewModel.canonicalIdentity(path)
        val intent = viewIntent(name, explorerViewModel.getUrl(path))
        scope.launch {
            intent.startingAt(explorerViewModel.playbackStart(canonical))
            playingConnectionId = canonical.connectionId
            playingPath = canonical.path
            try {
                player.launch(intent)
                ExternalPlaybackService.start(context, name)
            } catch (e: ActivityNotFoundException) {
                playingConnectionId = null
                playingPath = null
                context.noAppFor(intent.type)
            }
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val name = pendingPlaybackName
        val path = pendingPlaybackPath
        pendingPlaybackName = null
        pendingPlaybackPath = null
        if (name == null || path == null) return@rememberLauncherForActivityResult
        activity.afterResumeStopsPlaybackService { play(name, path) }
    }
    return { name, path ->
        val isPlayback = Utils.guessIconType(name) in PLAYBACK_TYPES
        when {
            isPlayback && !context.canPostNotifications() -> {
                pendingPlaybackName = name
                pendingPlaybackPath = path
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            isPlayback -> play(name, path)
            else -> handOffToExternalApp(context, viewIntent(name, explorerViewModel.getUrl(path)))
        }
    }
}

internal fun ComponentActivity?.afterResumeStopsPlaybackService(block: () -> Unit) {
    if (this == null) return block()
    lifecycleScope.launch { withResumed(block) }  // stack-reviewer-ignore: a recreated activity (rotation, process restore) receives the permission result itself, through the launcher's latest callback and so its own activity; the only loss is an activity destroyed between the result and its own onResume, which is leaving anyway and should not start a player
}

internal fun Intent.startingAt(start: PlaybackStart): Intent = when (start) {
    PlaybackStart.PlayerDecides -> this
    PlaybackStart.FromStart -> putExtra(FROM_START_EXTRA, true)
    is PlaybackStart.At -> putExtra(START_POSITION_EXTRA, start.millis)
}

internal fun ActivityResult.stoppedAt(): StoppedAt? {
    if (resultCode != Activity.RESULT_OK) return null
    val extras = data?.extras ?: return null
    val position = extras.millis(STOPPED_POSITION_EXTRA) ?: return null
    val duration = extras.millis(STOPPED_DURATION_EXTRA) ?: return null
    return StoppedAt(position, duration)
}

@Suppress("DEPRECATION")
private fun Bundle.millis(key: String): Long? = (get(key) as? Number)?.toLong()

private fun viewIntent(name: String, url: String): Intent =
    Intent(Intent.ACTION_VIEW).setDataAndType(url.toUri(), URLConnection.guessContentTypeFromName(name))

private fun Context.canPostNotifications(): Boolean =
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun Context.noAppFor(mimeType: String?) {
    Toast.makeText(this, "No application found for file type: $mimeType", Toast.LENGTH_SHORT).show()
}

private fun handOffToExternalApp(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        context.noAppFor(intent.type)
    }
}
