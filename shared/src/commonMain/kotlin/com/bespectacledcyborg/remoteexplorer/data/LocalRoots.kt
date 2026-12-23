package com.bespectacledcyborg.remoteexplorer.data

interface LocalRootDataSource : FileDataSource, EntryTree {
    fun measure(connectionId: ConnectionId, path: String, fileCap: Int): EntrySize

    fun isSyncthingFolder(connectionId: ConnectionId, folder: String): Boolean

    fun holdsSyncthingFolder(connectionId: ConnectionId, folder: String, folderCap: Int): Boolean
}

data class EntrySize(val files: Int, val bytes: Long, val complete: Boolean)

data class LocalRootDetails(
    override val connectionId: ConnectionId,
    val root: String,
) : SourceDetails

class AllFilesAccessMissing : IllegalStateException("All files access is not granted")

internal const val SYNCTHING_MARKER = ".stfolder"

/**
 * Whether [name] is one of Syncthing's own files rather than something it synced.
 *
 * `.stfolder` marks the root, `.stignore` holds the exclusions, `.stversions` keeps old
 * copies, and a file in flight is written under `.syncthing.<name>.tmp` or `~syncthing~<name>`
 * before being renamed into place. None of them is the user's, and a temp file is worse
 * than clutter: once thumbnails are shared with the NAS copy, a half-written frame would be
 * cached under the real file's key.
 */
internal fun isSyncthingInternal(name: String): Boolean =
    name == SYNCTHING_MARKER ||
            name == ".stignore" ||
            name == ".stversions" ||
            name.startsWith("~syncthing~") ||
            (name.startsWith(".syncthing.") && name.endsWith(".tmp"))
