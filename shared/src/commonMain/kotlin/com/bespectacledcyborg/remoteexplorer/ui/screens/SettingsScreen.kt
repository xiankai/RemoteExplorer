package com.bespectacledcyborg.remoteexplorer.ui.screens

import com.bespectacledcyborg.remoteexplorer.ui.platform.screenWidthDp
import com.bespectacledcyborg.remoteexplorer.ui.platform.textClip
import com.bespectacledcyborg.remoteexplorer.utils.supportsLocalFolders
import com.bespectacledcyborg.remoteexplorer.ui.components.LocalAppVersion
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bespectacledcyborg.remoteexplorer.data.GridColumns
import com.bespectacledcyborg.remoteexplorer.data.SortType
import com.bespectacledcyborg.remoteexplorer.data.parseFolderList
import com.bespectacledcyborg.remoteexplorer.data.db.CoverShuffle
import com.bespectacledcyborg.remoteexplorer.data.db.ThemeMode
import com.bespectacledcyborg.remoteexplorer.ui.components.TextFieldDialog
import com.bespectacledcyborg.remoteexplorer.ui.components.columnCountLabel
import com.bespectacledcyborg.remoteexplorer.ui.components.columnCountOptions
import com.bespectacledcyborg.remoteexplorer.ui.components.columnsChosen
import com.bespectacledcyborg.remoteexplorer.ui.components.columnsLabel
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel = viewModel(),
    onBackPressed: () -> Unit
) {
    val settings by settingsViewModel.settings.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box {
                var selectingTheme by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { selectingTheme = !selectingTheme },
                    content = { Text("Theme: ${settings.themeMode.label}") },
                )
                DropdownMenu(
                    expanded = selectingTheme,
                    onDismissRequest = { selectingTheme = false },
                ) {
                    ThemeMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            onClick = {
                                selectingTheme = false
                                settingsViewModel.setThemeMode(mode)
                            },
                        )
                    }
                }
            }

            Box {
                var selectingShuffle by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { selectingShuffle = !selectingShuffle },
                    content = { Text("Shuffle folder covers: ${settings.coverShuffle.label}") },
                )
                DropdownMenu(
                    expanded = selectingShuffle,
                    onDismissRequest = { selectingShuffle = false },
                ) {
                    CoverShuffle.entries.forEach { shuffle ->
                        DropdownMenuItem(
                            text = { Text(shuffle.label) },
                            onClick = {
                                selectingShuffle = false
                                settingsViewModel.setCoverShuffle(shuffle)
                            },
                        )
                    }
                }
            }

            FirstPageFoldersField(
                folders = settings.firstPageFolders,
                onSave = settingsViewModel::setFirstPageFolders,
            )

            TextFieldDialog(
                title = "Max Storage Cache Size",
                value = settings.maxStorageCacheSize,
                onValueChange = { newSize ->
                    if (newSize.toInt() <= 0) {
                        throw Error("must be more than 0")
                    }
                    settingsViewModel.setMaxStorageCacheSize(newSize.toInt())
                    newSize
                },
                display = { "$it GB" }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (supportsLocalFolders) {
                ThumbnailCacheLocation(settingsViewModel, settings.thumbnailCacheVolume)
                Spacer(modifier = Modifier.height(16.dp))
            }

            Box {
                var selectingDayStart by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { selectingDayStart = !selectingDayStart },
                    content = {
                        Text("Viewing Day Starts At: ${clockTime(settings.viewingDayStartMinutes)}")
                    },
                )
                DropdownMenu(
                    expanded = selectingDayStart,
                    onDismissRequest = { selectingDayStart = false },
                ) {
                    (0 until 24).forEach { hour ->
                        DropdownMenuItem(
                            text = { Text(clockTime(hour * 60)) },
                            onClick = {
                                selectingDayStart = false
                                settingsViewModel.setViewingDayStart(hour * 60)
                            },
                        )
                    }
                }
            }

            TextFieldDialog(
                title = "Viewing Day Time Zone",
                value = settings.viewingDayZone,
                onValueChange = { input ->
                    val zone = input.trim()
                    try {
                        TimeZone.of(zone)
                    } catch (e: IllegalTimeZoneException) {
                        throw IllegalArgumentException("not a time zone, e.g. Asia/Tokyo")
                    }
                    settingsViewModel.setViewingDayZone(zone)
                    zone
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Box {
                var selectingColumnCount by remember { mutableStateOf(false) }
                val widthDp = screenWidthDp()
                val columns = GridColumns(settings.columnTileWidthDp, settings.defaultColumnCount)
                TextButton(
                    onClick = { selectingColumnCount = !selectingColumnCount },
                    content = { Text("Column Count: ${columnsLabel(columns, widthDp)}") },
                )
                DropdownMenu(
                    expanded = selectingColumnCount,
                    onDismissRequest = { selectingColumnCount = false },
                ) {
                    columnCountOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(columnCountLabel(option)) },
                            onClick = {
                                selectingColumnCount = false
                                settingsViewModel.setColumns(columnsChosen(option, widthDp))
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box {
                var selectingSort by remember { mutableStateOf(false) }
                TextButton(
                    onClick = { selectingSort = !selectingSort },
                    content = { Text("Default Sort: ${settings.defaultSort.label}") },
                )
                DropdownMenu(
                    expanded = selectingSort,
                    onDismissRequest = { selectingSort = false },
                ) {
                    SortType.entries.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(sort.label) },
                            onClick = {
                                selectingSort = false
                                settingsViewModel.setDefaultSort(sort)
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = settings.showCaptions,
                        role = Role.Switch,
                        onValueChange = settingsViewModel::setShowCaptions,
                    )
                    .padding(horizontal = 12.dp),
            ) {
                Text("Show author captions", modifier = Modifier.weight(1f))
                Switch(checked = settings.showCaptions, onCheckedChange = null)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = settings.showHiddenFiles,
                        role = Role.Switch,
                        onValueChange = settingsViewModel::setShowHiddenFiles,
                    )
                    .padding(horizontal = 12.dp),
            ) {
                Text("Show hidden files", modifier = Modifier.weight(1f))
                Switch(checked = settings.showHiddenFiles, onCheckedChange = null)
            }

            TextButton(
                onClick = settingsViewModel::resetTopBarOrder,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                Text("Reset top-bar icon order")
            }

            AppVersionRow()
        }
    }
}

@Composable
private fun AppVersionRow() {
    val version = LocalAppVersion.current.label
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Text(
        text = "Version $version",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Copy version") {
                scope.launch {
                    clipboard.setClipEntry(textClip("Remote Explorer version", version))
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun FirstPageFoldersField(folders: String, onSave: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val listed = parseFolderList(folders)
    TextButton(
        onClick = { editing = true },
        content = {
            Text(
                "Folders that keep their first page as cover: " +
                    if (listed.isEmpty()) "None" else listed.joinToString(", ")
            )
        },
    )
    if (editing) {
        var draft by remember { mutableStateOf(listed.joinToString("\n")) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Folders that keep their first page as cover") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    minLines = 3,
                    supportingText = { Text("One folder per line, relative to the share root") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSave(draft)
                    editing = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("Cancel") }
            },
        )
    }
}

private fun clockTime(minutes: Int): String = listOf(minutes / 60, minutes % 60).joinToString(":") { it.toString().padStart(2, '0') }

@Composable
private fun ThumbnailCacheLocation(settingsViewModel: SettingsViewModel, currentVolume: String?) {
    Box {
        var selectingVolume by remember { mutableStateOf(false) }
        val volumes = remember(selectingVolume) {
            settingsViewModel.thumbnailVolumes()
        }
        val chosen = volumes.firstOrNull { it.id == currentVolume }

        TextButton(
            onClick = { selectingVolume = !selectingVolume },
            content = {
                Text(
                    "Thumbnail Cache: " +
                            (chosen?.label ?: "${currentVolume} (not available)")
                )
            },
        )
        DropdownMenu(
            expanded = selectingVolume,
            onDismissRequest = { selectingVolume = false },
        ) {
            volumes.forEach { volume ->
                DropdownMenuItem(
                    text = { Text("${volume.label} — ${volume.freeBytes / (1024 * 1024 * 1024)} GB free") },
                    onClick = {
                        settingsViewModel.setThumbnailCacheVolume(volume.id)
                        selectingVolume = false
                    },
                )
            }
        }
    }
}
