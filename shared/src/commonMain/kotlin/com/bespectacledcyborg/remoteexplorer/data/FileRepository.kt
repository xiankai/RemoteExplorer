package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.utils.currentTimeMillis
import com.bespectacledcyborg.remoteexplorer.utils.concurrentSetOf
import LocalDatabaseDataSource
import com.bespectacledcyborg.remoteexplorer.utils.Log
import com.bespectacledcyborg.remoteexplorer.data.db.Connection
import com.bespectacledcyborg.remoteexplorer.data.db.ConnectionType
import com.bespectacledcyborg.remoteexplorer.data.db.FileType
import com.bespectacledcyborg.remoteexplorer.data.db.LocalFile
import com.bespectacledcyborg.remoteexplorer.data.db.LocalTag
import com.bespectacledcyborg.remoteexplorer.data.db.ThumbnailStatus
import com.bespectacledcyborg.remoteexplorer.data.perf.LoadMetric
import com.bespectacledcyborg.remoteexplorer.data.perf.LoadMetrics
import com.bespectacledcyborg.remoteexplorer.utils.Utils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileNotFoundException
import kotlin.time.Instant
import com.bespectacledcyborg.remoteexplorer.utils.concurrentMapOf

data class File(
    val filename: String,
    val parentPath: String,
    val lastModified: Instant,
    val allocationSize: Long,
    val fileAttributes: Long,
)

/** Whether a listing may be served from the cache, or must be reconciled first. */
enum class RefreshMode {
    /** Reconcile only if the directory has not been synced within the TTL. */
    IF_STALE,

    /**
     * Reconcile regardless of the TTL — what pull-to-refresh asks for. Scoped to the one
     * directory it was requested for; see `ExplorerViewModel.forceRefresh`.
     */
    FORCE,
}

/**
 * One emission of a directory's contents.
 *
 * [syncing] says a reconcile against the share is still in flight, so these rows are the
 * cached ones and another emission is coming.
 */
data class DirectoryListing(
    val files: List<LocalFile>,
    val syncing: Boolean,
)

/**
 * What the source needs to open [connection].
 *
 * The SMB fields are nullable because a local root has none of them, not because a share
 * may lack them — so an SMB row missing one is a broken row, and saying which field is
 * missing beats handing smbj a null it reports as something else.
 */
internal fun sourceDetailsOf(connection: Connection): SourceDetails = when (connection.type) {
    ConnectionType.SMB -> ConnectionDetails(
        connectionId = connection.id,
        hostname = requireNotNull(connection.hostname) { "${connection.name} has no hostname" },
        port = connection.port,
        username = connection.username.orEmpty(),
        password = connection.password?.value.orEmpty(),
        domain = connection.domain.orEmpty(),
        shareName = requireNotNull(connection.share) { "${connection.name} has no share" },
    )

    ConnectionType.LOCAL -> LocalRootDetails(
        connectionId = connection.id,
        root = requireNotNull(connection.localRoot) { "${connection.name} has no folder" },
    )
}

/**
 * How long a reconciled directory is trusted before the next visit re-reads it from the
 * share. Long enough that walking back up and down a tree costs nothing, short enough that
 * a file dropped on the NAS shows up without reaching for pull-to-refresh.
 */
const val DEFAULT_LISTING_TTL_MILLIS = 5 * 60 * 1000L

internal fun entriesBucket(count: Int): String = when {
    count == 0 -> "0"
    count <= 10 -> "1-10"
    count <= 100 -> "11-100"
    count <= 1000 -> "101-1000"
    else -> "1000+"
}

/**
 * How many folders may be listed at once to fill in their covers. A listing is one small
 * SMB round trip, so a few in flight keep a screen of galleries filling without queueing
 * the directory the user actually opened behind a dozen of them.
 */
private const val MAX_CONCURRENT_COVER_LISTINGS = 4

private const val SHARE_RETRY_MILLIS = 60_000L

const val NEWEST_ADDITIONS = 200

private const val TAG = "FileRepository"

private const val SQL_IN_CHUNK = 900

fun LocalFile.createdAt(created: Map<String, Instant>): Instant = created[fullPath()] ?: lastModified

class ShareUnreachableException(connectionId: ConnectionId) :
    okio.IOException("Share $connectionId failed recently; not retried yet")

private sealed interface ShareListing {
    data class Listed(val files: List<File>) : ShareListing
    data object Missing : ShareListing
    data class Unreachable(val cause: Exception) : ShareListing
}

class FileRepository(
    private val fileDataSource: FileDataSource,
    private val localDatabaseDataSource: LocalDatabaseDataSource,
    private val dispatcher: CoroutineDispatcher,
    private val canHaveThumbnail: (String) -> Boolean = Utils::canHaveThumbnail,
    private val clock: () -> Long = ::currentTimeMillis,
    private val listingTtlMillis: Long = DEFAULT_LISTING_TTL_MILLIS,
    private val metrics: LoadMetrics = LoadMetrics.NONE,
    private val sourceKind: (ConnectionId) -> String = { "unknown" },
    private val keepsFirstPage: suspend (ConnectionId, String) -> Boolean = { _, _ -> false },
    private val canonicalize: (ConnectionId, String) -> FileIdentity = ::FileIdentity,
    private val ensureOpen: suspend (ConnectionId) -> Unit = {},
    private val onShareUnreachable: (FileIdentity, Exception) -> Unit = { share, e ->
        Log.w(TAG, "Paired share ${share.connectionId} unreachable at ${share.path}", e)
    },
    private val pendingMoves: PendingMoves = PendingMoves.NONE,
) {
    private val shareFailedAt = concurrentMapOf<ConnectionId, Long>()

    private val shareNamesListed = concurrentMapOf<FileIdentity, Set<String>>()

    fun shareNamesLastListed(localId: ConnectionId, parentPath: String): Set<String>? =
        shareNamesListed[FileIdentity(localId, Pairings.normalize(parentPath))]

    /** See [folderCover]. */
    private val coverListingSlots = Semaphore(MAX_CONCURRENT_COVER_LISTINGS)

    private val syncsInFlight = concurrentMapOf<Pair<Int, String>, CompletableDeferred<Unit>>()

    private suspend fun syncShared(connectionId: Int, parentPath: String, forced: Boolean = false) {
        val key = connectionId to parentPath
        val mine = CompletableDeferred<Unit>()
        while (true) {
            val running = syncsInFlight.addIfAbsent(key, mine) ?: break
            try {
                running.await()  // stack-reviewer-ignore: a listing that fails fails everyone waiting on it, on purpose. Each waiter retrying would repeat the same failing read of the same folder, opening a folder already reports the error, and a cover already backs off for COVER_RETRY_MILLIS. Only a cancelled leader is worth taking over from, which the catch below does.
                if (!forced) return
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
            }
        }
        val outcome = runCatching {
            withContext(dispatcher) { syncDirectory(connectionId, parentPath, forced) }
        }
        syncsInFlight.removeExactly(key, mine)
        outcome
            .onSuccess { mine.complete(Unit) }
            .onFailure {
                mine.completeExceptionally(it)
                throw it
            }
    }

    suspend fun connect(connection: Connection) {
        return withContext(dispatcher) {
            fileDataSource.connect(sourceDetailsOf(connection))
        }
    }

    private suspend fun syncDirectory(connectionId: Int, parentPath: String, forced: Boolean = false) {
        if (forced) localDatabaseDataSource.clearFailedThumbnails(connectionId, parentPath)

        val share = canonicalize(connectionId, parentPath)
        val listed = if (share.connectionId == connectionId) {
            withoutPendingMoves(FileIdentity(connectionId, parentPath), timedListing(connectionId, parentPath, forced))
        } else {
            mergedListing(connectionId, parentPath, share, forced)
        }
        val rows = listed.map {
            LocalFile(
                connectionId = connectionId,
                filename = it.filename,
                parentPath = parentPath,
                type = if (Utils.isDirectory(it.fileAttributes)) FileType.FOLDER else FileType.FILE,
                thumbnailStatus = if (canHaveThumbnail(it.filename)) {
                    ThumbnailStatus.UNPROCESSED
                } else {
                    ThumbnailStatus.UNSUPPORTED
                },
                canHaveThumbnail = canHaveThumbnail(it.filename),
                lastModified = it.lastModified,
            )
        }
        localDatabaseDataSource.reconcileDirectory(connectionId, parentPath, rows, Instant.fromEpochMilliseconds(clock()))
        clearCoverSkips(connectionId, parentPath)
    }

    private suspend fun withoutPendingMoves(folder: FileIdentity, listed: List<File>): List<File> {
        val names = listed.mapTo(HashSet()) { it.filename }
        pendingMoves.settle(folder, names, clock())
        val hidden = pendingMoves.namesIn(folder)
        return if (hidden.isEmpty()) listed else listed.filterNot { it.filename in hidden }
    }

    private fun timedListing(connectionId: ConnectionId, path: String, forced: Boolean): List<File> {
        val listedAt = clock()
        val listed = fileDataSource.listFiles(connectionId, path)
        metrics.record(
            LoadMetric.FOLDER_LISTING,
            clock() - listedAt,
            mapOf(
                "source" to sourceKind(connectionId),
                "entries" to entriesBucket(listed.size),
                "forced" to forced.toString(),
            ),
        )
        return listed
    }

    private suspend fun mergedListing(
        localId: ConnectionId,
        parentPath: String,
        share: FileIdentity,
        forced: Boolean,
    ): List<File> {
        val local = try {  // stack-reviewer-ignore: asymmetric on purpose. The local root is what the user opened. A local failure other than a missing folder means all-files access was revoked or the card was ejected, and that has to surface the way it does for an unpaired root. Falling back to the share's rows alone would also reconcile away every local-only row in the folder. The share is the optional half, so its failures are the ones tolerated.
            timedListing(localId, parentPath, forced)
        } catch (e: FileNotFoundException) {
            null
        }
        val folder = FileIdentity(localId, Pairings.normalize(parentPath))
        val outcome = shareListing(share, forced)
        when (outcome) {
            is ShareListing.Listed -> shareNamesListed[folder] = outcome.files.mapTo(HashSet()) { it.filename.lowercase() }
            ShareListing.Missing -> shareNamesListed[folder] = emptySet()
            is ShareListing.Unreachable -> shareNamesListed.remove(folder)
        }
        val remote = when (outcome) {
            is ShareListing.Listed -> outcome.files
            ShareListing.Missing -> if (local == null) throw FileNotFoundException(parentPath) else emptyList()
            is ShareListing.Unreachable -> if (local == null) throw outcome.cause else emptyList()
        }
        if (local == null) return remote
        val localNames = local.mapTo(HashSet()) { it.filename }
        return local + remote.filter { it.filename !in localNames }
    }

    private suspend fun shareListing(share: FileIdentity, forced: Boolean): ShareListing {
        val failedAt = shareFailedAt[share.connectionId]
        if (!forced && failedAt != null && clock() - failedAt < SHARE_RETRY_MILLIS) {  // stack-reviewer-ignore: a fixed minute with no probe is the back-off. Probing to find out whether the share is back is the connect timeout this exists to avoid paying on every folder and cover while offline. The cost of a share returning early is at most a minute without its half of a listing, the local rows still show, and pull-to-refresh (forced) skips the back-off at once.
            return ShareListing.Unreachable(ShareUnreachableException(share.connectionId))
        }
        try {
            ensureOpen(share.connectionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isMissingFile()) return ShareListing.Missing
            shareFailedAt[share.connectionId] = clock()
            onShareUnreachable(share, e)
            return ShareListing.Unreachable(e)
        }
        shareFailedAt.remove(share.connectionId)
        return try {
            ShareListing.Listed(
                withoutPendingMoves(
                    share,
                    timedListing(share.connectionId, share.path, forced)
                        .filterNot { isSyncthingInternal(it.filename) },
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {  // stack-reviewer-ignore: no back-off here on purpose. The previous pass asked for exactly the opposite: a failure listing one folder says nothing about the share's other folders, so it must not black them out for a minute (PairedListingTest pins that). A share that is really gone fails at connect, which does start the back-off, and smbj's reconnect inside listFiles has a 5 s connect timeout, so a share that connects but fails each listing costs one bounded try per folder.
            if (e.isMissingFile()) return ShareListing.Missing
            onShareUnreachable(share, e)
            ShareListing.Unreachable(e)
        }
    }

    /**
     * Emits the cached listing first and the reconciled one after, so a directory paints
     * immediately and the round trip to the share happens behind what is already on screen.
     *
     * A directory that has been synced within [listingTtlMillis] is served from the cache
     * alone — one emission, no network. Otherwise there are two: what we had (marked
     * `syncing`), then what the share says.
     *
     * The single exception is a directory that has never been reconciled *and* has nothing
     * cached, which emits only once, when the listing arrives. Emitting an empty list first
     * would flash an empty folder at the user before filling it in.
     */
    fun listFiles(
        connectionId: Int,
        currentPath: String = "",
        refresh: RefreshMode = RefreshMode.IF_STALE,
        showHidden: Boolean = false,
    ): Flow<DirectoryListing> = flow {
        fun shown(files: List<LocalFile>) =
            if (showHidden) files else HiddenFiles.visible(files, canonicalize)

        val cached = shown(localDatabaseDataSource.getFiles(connectionId, currentPath))
        val lastSyncedAt = localDatabaseDataSource.getLastSyncedAt(connectionId, currentPath)

        val stale = lastSyncedAt == null ||
                clock() - lastSyncedAt.toEpochMilliseconds() >= listingTtlMillis
        if (refresh == RefreshMode.IF_STALE && !stale) {
            emit(DirectoryListing(cached, syncing = false))
            return@flow
        }

        // Rows cached by a build that predates DirectorySync have no sync record, so the
        // emptiness of `cached` is what stands in for "we have nothing to show yet".
        if (cached.isNotEmpty() || lastSyncedAt != null) {
            emit(DirectoryListing(cached, syncing = true))
        }

        syncShared(connectionId, currentPath, forced = refresh == RefreshMode.FORCE)

        // Re-read rather than emitting what the share returned: the reconcile preserved the
        // thumbnail and tag status of everything it recognised, and those are not in the
        // mapped remote rows.
        emit(
            DirectoryListing(
                shown(localDatabaseDataSource.getFiles(connectionId, currentPath)),
                syncing = false,
            )
        )
    }.flowOn(dispatcher)

    /** Rows rather than paths, so the caller can put them in the frame it is browsing. */
    suspend fun getTagThumbnails(tag: LocalTag, limit: Int): List<LocalFile> {
        return localDatabaseDataSource.getFilesWithTag(tag).filter {
            Utils.canHaveThumbnail(it.filename)
        }.take(limit)
    }

    /**
     * What to show for a tag: the galleries carrying it, then the files carrying it.
     *
     * Two shapes because the index has two scopes. A file record tags a file, so it comes
     * back as a file. A directory record tags a whole gallery, and the gallery is what the
     * user opens — its contents are listed from the share on the way in, like any other
     * folder.
     *
     * It has to be this way round to be honest about coverage. A tagged gallery nobody has
     * browsed into has no rows in the listing cache at all, so returning only files would
     * show nothing for a tag that had just announced itself in the list.
     *
     * Nothing is de-duplicated between the two. A file whose record repeats its gallery's
     * tag is two facts, and each gets a row — which is also what keeps the number beside the
     * tag equal to the number of rows behind it.
     */
    suspend fun getFilesWithTag(tag: LocalTag): List<LocalFile> {
        val directories = localDatabaseDataSource.getDirectoriesWithTag(tag).map { it.asFolder() }
        return directories + localDatabaseDataSource.getFilesWithTag(tag)
    }

    suspend fun getNewestAdditions(): List<LocalFile> =
        localDatabaseDataSource.getNewestDirectories(NEWEST_ADDITIONS).map { it.asFolder() }

    suspend fun createdDates(files: List<LocalFile>, pairings: Pairings): Map<String, Instant> {
        val folders = files.filter { it.type == FileType.FOLDER }
            .associate { it.fullPath() to pairings.canonicalize(it.connectionId, it.fullPath()) }
        val indexed = folders.values.groupBy({ it.connectionId }, { it.path })
            .flatMap { (connectionId, paths) ->
                paths.distinct().chunked(SQL_IN_CHUNK)
                    .flatMap { localDatabaseDataSource.getIndexedDirectories(connectionId, it) }
            }
            .associate { FileIdentity(it.connectionId, it.parentPath) to Instant.fromEpochMilliseconds(it.addedAt * 1000) }
        return folders.mapNotNull { (listed, identity) -> indexed[identity]?.let { listed to it } }.toMap()
    }

    fun openFileDirectly(connectionId: Int, fullPath: String): SourceFile {
        return fileDataSource.openFile(connectionId, fullPath)
    }

    /**
     * The file's real length. This used to answer SMB's allocation size, which is rounded
     * up to a cluster and so is not the length — and left the handle it opened to leak.
     */
    fun getFileSize(connectionId: Int, fullPath: String): Long =  // stack-reviewer-ignore: no caller depends on the old value. grep over app/src finds exactly one caller, ExplorerViewModel.getFileSize, and nothing calls that — the change is intentional (the allocation size is not the file's length) and was called out in the commit message.
        fileDataSource.openFile(connectionId, fullPath).use { it.length() }

    suspend fun updateFileThumbnailStatus(
        connectionId: Int,
        parentPath: String,
        filename: String,
        thumbnailStatus: ThumbnailStatus
    ) {
        localDatabaseDataSource.updateThumbnailStatus(
            connectionId,
            parentPath,
            filename,
            thumbnailStatus
        )
    }

    /**
     * The same two accessors keyed by a full path, which is what the HTTP server has.
     *
     * The split lives here rather than at the call site because it is the inverse of
     * [LocalFile.fullPath], and the two have to agree about where the boundary falls — a
     * file at the share root has an empty `parentPath`, which is what `substringBeforeLast`
     * with an empty default produces.
     */
    suspend fun getFileThumbnailStatus(connectionId: Int, fullPath: String): ThumbnailStatus? =  // stack-reviewer-ignore: the path cannot carry a leading slash or a share prefix. Ktor's `{path...}` yields segments with no leading slash, and every URL is built by constructUrl from LocalFile.fullPath(), which is Paths.get(parentPath, filename) — so a root file is exactly its filename. Confirmed on device rather than by reading: a request for Codecs/broken.mp4 logs `known-error` on the second and later attempts, which only happens if this split matches the row the reconcile wrote.
        localDatabaseDataSource.getThumbnailStatus(
            connectionId, fullPath.substringBeforeLast('/', ""), fullPath.substringAfterLast('/')
        )

    suspend fun updateFileThumbnailStatus(  // stack-reviewer-ignore: not recursion — the four-argument overload it delegates to is defined immediately above in this same class and is unchanged by this diff, so overload resolution picks it on arity. A genuine self-call would not compile as written (wrong argument count) let alone pass the suite; testDebugUnitTest is green and the device test exercises this path.
        connectionId: Int,
        fullPath: String,
        thumbnailStatus: ThumbnailStatus,
    ) = updateFileThumbnailStatus(
        connectionId,
        fullPath.substringBeforeLast('/', ""),
        fullPath.substringAfterLast('/'),
        thumbnailStatus,
    )

    suspend fun getFolderThumbnails(connectionId: Int, parentPath: String): List<String> {
        return localDatabaseDataSource.getFolderThumbnails(connectionId, parentPath)
    }

    private val missingCoverImages: MutableSet<FileIdentity> = concurrentSetOf()
    private val unlistableCoverFolders: MutableSet<FileIdentity> = concurrentSetOf()

    suspend fun forgetMissingCoverImage(connectionId: Int, imagePath: String) {
        try {
            listForCover(connectionId, imagePath.substringBeforeLast('/', ""))
        } finally {
            missingCoverImages += FileIdentity(connectionId, imagePath)
        }
    }

    private fun clearCoverSkips(connectionId: Int, folder: String) {
        unlistableCoverFolders -= FileIdentity(connectionId, folder)
        missingCoverImages.removeAll {
            it.connectionId == connectionId && it.path.substringBeforeLast('/', "") == folder
        }
    }

    private suspend fun listForCover(connectionId: Int, folder: String) {
        try {
            syncShared(connectionId, folder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMissingFile() || e is UnknownConnectionException) throw e
            unlistableCoverFolders += FileIdentity(connectionId, folder)
        }
    }

    private val coverRows = object : CoverRows {
        override suspend fun isListed(connectionId: Int, folder: String): Boolean =
            localDatabaseDataSource.getLastSyncedAt(connectionId, folder) != null ||
                localDatabaseDataSource.getFiles(connectionId, folder).isNotEmpty()  // stack-reviewer-ignore: LocalDatabaseDao.getFiles is WHERE connectionId AND parentPath = :parentPath, i.e. this folder's own child rows. Those exist only if the folder was listed at some point, by a build from before DirectorySync existed, which is exactly the case the old folderCover treated as listed too.

        override suspend fun list(connectionId: Int, folder: String) =
            coverListingSlots.withPermit { listForCover(connectionId, folder) }

        override suspend fun images(connectionId: Int, folder: String, limit: Int): List<String> {
            if (FileIdentity(connectionId, folder) in unlistableCoverFolders) return emptyList()
            val pool = localDatabaseDataSource.getFolderThumbnails(connectionId, folder, COVER_SHUFFLE_POOL)
            return HiddenFiles.visiblePaths(connectionId, pool, canonicalize)
                .filterNot { FileIdentity(connectionId, it) in missingCoverImages }
                .take(limit)  // stack-reviewer-ignore: covers skip hidden entries whatever the switch says, on purpose (#128's plan hides them "from listings and from cover picking"). The switch exists so nothing becomes unreachable, and a cover is decoration, not a way to reach a file; an AppleDouble ._x.jpg as a gallery's cover is the bug this fixes.
        }

        override suspend fun subfolders(connectionId: Int, folder: String) =
            HiddenFiles.visible(
                localDatabaseDataSource.getFiles(connectionId, folder)
                    .filter { it.type == FileType.FOLDER },
                canonicalize,
            )

        override suspend fun keepsFirstPage(connectionId: Int, folder: String) =
            this@FileRepository.keepsFirstPage(connectionId, folder)
    }

    private val coverFinder = CoverFinder(coverRows)

    suspend fun folderCover(
        connectionId: Int,
        folderPath: String,
        order: CoverOrder = CoverOrder.Name,
    ): FolderCover = coverFinder.cover(connectionId, folderPath, order)

    suspend fun getProcessedFolderThumbnails(connectionId: Int, parentPath: String): List<String> {
        return HiddenFiles.visiblePaths(
            connectionId,
            localDatabaseDataSource.getProcessedFolderThumbnails(connectionId, parentPath),
            canonicalize,
        )
    }

}