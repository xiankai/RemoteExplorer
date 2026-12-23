package com.bespectacledcyborg.remoteexplorer.ui.screens

import com.bespectacledcyborg.remoteexplorer.data.EntrySide
import com.bespectacledcyborg.remoteexplorer.data.db.FileType
import com.bespectacledcyborg.remoteexplorer.data.db.LocalFile
import com.bespectacledcyborg.remoteexplorer.ui.components.IconType
import com.bespectacledcyborg.remoteexplorer.utils.Utils

data class ShownListing(val entries: List<LocalFile>, val emptyMessage: String?) {
    companion object {
        val NONE = ShownListing(emptyList(), null)
    }
}

fun List<LocalFile>.keepingTypes(
    types: List<IconType>,
    iconTypeOf: (String) -> IconType = Utils::guessIconType,
): List<LocalFile> {
    if (types.isEmpty()) return this
    return filter { it.type == FileType.FOLDER || iconTypeOf(it.filename) in types }
}

enum class ShownSide(val missing: EntrySide?, val label: String, val whereabouts: String) {
    SD_CARD(EntrySide.NAS_ONLY, "On the SD card", "on the SD card"),
    CLOUD(EntrySide.TABLET_ONLY, "On the NAS", "on the NAS"),
    BOTH(null, "Both", "anywhere"),
    ;

    fun next(): ShownSide = entries[(ordinal + 1) % entries.size]
}

fun List<LocalFile>.onSide(shown: ShownSide, sides: Map<String, EntrySide>): List<LocalFile> {
    val missing = shown.missing ?: return this
    return filter { sides[it.fullPath()] != missing }
}

fun List<LocalFile>.matchingSearch(search: String): List<LocalFile> {
    if (search.isEmpty()) return this
    return filter { it.filename.contains(search, ignoreCase = true) }
}

fun emptyResultMessage(
    search: String,
    types: List<IconType>,
    folderIsEmpty: Boolean,
    resultIsEmpty: Boolean,
    side: ShownSide = ShownSide.BOTH,
): String? {
    if (folderIsEmpty || !resultIsEmpty) return null
    val kinds = types.joinToString(" or ") { it.name.lowercase() }
    return when {
        side != ShownSide.BOTH && search.isEmpty() && kinds.isEmpty() -> "Nothing here is ${side.whereabouts}"
        side != ShownSide.BOTH && search.isEmpty() -> "No $kinds here is ${side.whereabouts}"
        side != ShownSide.BOTH -> "Nothing ${side.whereabouts} matches \"$search\""
        search.isNotEmpty() && kinds.isNotEmpty() -> "No $kinds matches \"$search\""
        search.isNotEmpty() -> "Nothing matches \"$search\""
        kinds.isNotEmpty() -> "No $kinds here"
        else -> null
    }
}
