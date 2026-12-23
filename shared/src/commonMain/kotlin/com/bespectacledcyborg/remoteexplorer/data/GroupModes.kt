package com.bespectacledcyborg.remoteexplorer.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal const val GROUP_MODES_PREFERENCES_NAME = "group_modes"

enum class GroupMode(val label: String) {
    UNGROUPED("Ungrouped"),
    BY_DATE("By date"),
    BY_PARENT_FOLDER("By parent folder"),
}

class GroupModes(private val preferences: KeyValueStore) {
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun modeAt(folder: FileIdentity): GroupMode {
        val stored = preferences.getString(keyOf(folder))
        return GroupMode.entries.firstOrNull { it.name == stored } ?: GroupMode.UNGROUPED
    }

    fun choose(folder: FileIdentity, mode: GroupMode) {
        preferences.edit {
            if (mode == GroupMode.UNGROUPED) remove(keyOf(folder)) else put(keyOf(folder), mode.name)
        }
        _changes.update { it + 1 }
    }

    private fun keyOf(folder: FileIdentity) = "${folder.connectionId}:${folder.path}"
}
