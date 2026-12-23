package com.bespectacledcyborg.remoteexplorer.data.thumbnails

import okio.Path

/**
 * A place the thumbnail cache can live.
 *
 * [id] is what gets stored in settings: null means internal storage, and anything else is a
 * volume UUID. The UUID rather than the path, because the path a card is mounted at is not
 * stable across reboots or across devices, and a stored path that no longer exists is
 * indistinguishable from a card that was removed.
 */
data class ThumbnailVolume(
    val id: String?,
    val label: String,
    val directory: Path,
    val freeBytes: Long,
) {
    val isInternal: Boolean get() = id == null
}

interface ThumbnailVolumes {
    fun available(): List<ThumbnailVolume>

    fun discardCache(volumeId: String?)
}
