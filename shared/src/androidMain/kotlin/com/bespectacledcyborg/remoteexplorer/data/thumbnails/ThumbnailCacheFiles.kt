package com.bespectacledcyborg.remoteexplorer.data.thumbnails

import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import java.io.File

/**
 * Deletes the files among [files] rendered at another [THUMBNAIL_SIZE] and returns the rest.
 *
 * Nothing will look those up again (#73), so they go whatever the cache's total, rather than
 * squatting on the ceiling until age pushes them out. One that will not delete is kept in
 * the result, so the trim still counts the space it takes.
 */
internal fun deleteOtherSizes(files: Array<File>): List<File> {
    val (current, stale) = files.partition { isCurrentThumbnailFile(it.name) }
    return current + stale.filterNot { it.delete() }
}

internal fun moveCachedThumbnails(cache: File, moves: List<Pair<FileIdentity, FileIdentity>>) {
    for ((from, to) in moves) {
        val cached = File(cache, thumbnailCacheKey(from.connectionId, from.path))
        if (!cached.exists()) continue
        val moved = File(cache, thumbnailCacheKey(to.connectionId, to.path))
        moved.delete()
        cached.renameTo(moved)
    }
}
