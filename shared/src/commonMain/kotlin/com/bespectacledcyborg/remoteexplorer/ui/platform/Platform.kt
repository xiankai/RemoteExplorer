package com.bespectacledcyborg.remoteexplorer.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ClipEntry
import com.bespectacledcyborg.remoteexplorer.data.SourcePage

@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

@Composable
expect fun screenWidthDp(): Int

@Composable
expect fun rememberToaster(): (String) -> Unit

@Composable
expect fun rememberSourcePageOpener(): (SourcePage) -> Unit

@Composable
expect fun rememberConfirmation(message: String, onConfirm: () -> Unit): () -> Unit

@Composable
expect fun rememberIsBeingRecreated(): () -> Boolean

class AllFilesAccess(val isGranted: Boolean, val request: () -> Unit)

@Composable
expect fun rememberAllFilesAccess(): AllFilesAccess

@Composable
expect fun dynamicColorScheme(darkTheme: Boolean): ColorScheme?

@Composable
expect fun SystemBarIconsFor(darkTheme: Boolean)

expect fun textClip(label: String, text: String): ClipEntry

expect fun Modifier.excludedFromSystemGestures(exclusion: (LayoutCoordinates) -> Rect): Modifier
