package com.bespectacledcyborg.remoteexplorer.ui.platform

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import com.bespectacledcyborg.remoteexplorer.data.SourcePage

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
actual fun screenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@Composable
actual fun rememberToaster(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }
}

@Composable
actual fun rememberSourcePageOpener(): (SourcePage) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { page ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, page.url.toUri()))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No app can open ${page.site} links", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
actual fun rememberConfirmation(message: String, onConfirm: () -> Unit): () -> Unit {
    val context = LocalContext.current
    return {
        AlertDialog.Builder(context)
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("Yes") { _, _ -> onConfirm() }
            .setNegativeButton("No") { dialog, _ -> dialog.dismiss() }
            .create()
            .show()
    }
}

@Composable
actual fun rememberIsBeingRecreated(): () -> Boolean {
    val activity = LocalActivity.current
    return remember(activity) { { activity?.isChangingConfigurations == true } }
}

@Composable
actual fun rememberAllFilesAccess(): AllFilesAccess {
    var isGranted by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    val settings = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { isGranted = Environment.isExternalStorageManager() }
    val context = LocalContext.current
    return AllFilesAccess(isGranted) {
        try {
            settings.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    "package:${context.packageName}".toUri(),
                )
            )
        } catch (e: ActivityNotFoundException) {
            settings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }
}

@Composable
actual fun dynamicColorScheme(darkTheme: Boolean): ColorScheme? {
    val context = LocalContext.current
    return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

@Composable
actual fun SystemBarIconsFor(darkTheme: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as Activity).window
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

actual fun textClip(label: String, text: String): ClipEntry = ClipEntry(ClipData.newPlainText(label, text))

actual fun Modifier.excludedFromSystemGestures(exclusion: (LayoutCoordinates) -> Rect): Modifier =
    systemGestureExclusion(exclusion)
