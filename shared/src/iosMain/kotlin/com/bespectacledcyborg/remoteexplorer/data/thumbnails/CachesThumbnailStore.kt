package com.bespectacledcyborg.remoteexplorer.data.thumbnails

import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUUID

private const val MAX_CACHE_BYTES = 1024L * 1024 * 1024
private const val SCRATCH_SUFFIX = ".tmp"

private fun thumbnailCacheDirectory(): Path =
    (NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String).toPath() /
        "thumbnails"

class CachesThumbnailStore : ThumbnailStore {
    private val files = FileSystem.SYSTEM
    private val cache = thumbnailCacheDirectory().also { files.createDirectories(it) }

    private fun fileFor(connectionId: Int, path: String): Path = cache / thumbnailCacheKey(connectionId, path)

    override suspend fun cached(connectionId: Int, path: String): Path? =
        fileFor(connectionId, path).takeIf { files.exists(it) }

    override suspend fun renderInto(connectionId: Int, path: String, render: suspend (Path) -> Boolean): Path? {
        val scratch = renderUncached(render) ?: return null
        val destination = fileFor(connectionId, path)
        files.atomicMove(scratch, destination)
        trim()
        return destination
    }

    override suspend fun renderUncached(render: suspend (Path) -> Boolean): Path? {
        files.createDirectories(cache)
        val scratch = cache / (NSUUID().UUIDString + SCRATCH_SUFFIX)
        val isRendered = try {
            render(scratch)
        } catch (e: Exception) {
            discard(scratch)
            throw e
        }
        if (isRendered && (files.metadataOrNull(scratch)?.size ?: 0L) > 0L) return scratch
        discard(scratch)
        return null
    }

    override fun discard(file: Path) = files.delete(file, mustExist = false)

    override suspend fun move(moves: List<Pair<FileIdentity, FileIdentity>>) {
        for ((from, to) in moves) {
            val held = cached(from.connectionId, from.path) ?: continue
            files.atomicMove(held, fileFor(to.connectionId, to.path))
        }
    }

    private fun trim() {
        val held = files.list(cache).filterNot { it.name.endsWith(SCRATCH_SUFFIX) }
            .mapNotNull { file -> files.metadataOrNull(file)?.let { file to it } }
        var total = held.sumOf { (_, metadata) -> metadata.size ?: 0L }
        if (total <= MAX_CACHE_BYTES) return
        for ((file, metadata) in held.sortedBy { (_, metadata) -> metadata.lastModifiedAtMillis ?: 0L }) {
            if (total <= MAX_CACHE_BYTES) return
            discard(file)
            total -= metadata.size ?: 0L
        }
    }
}

object CachesOnly : ThumbnailVolumes {
    override fun available(): List<ThumbnailVolume> =
        listOf(ThumbnailVolume(id = null, label = "Internal storage", directory = thumbnailCacheDirectory(), freeBytes = 0L))

    override fun discardCache(volumeId: String?) = Unit
}
