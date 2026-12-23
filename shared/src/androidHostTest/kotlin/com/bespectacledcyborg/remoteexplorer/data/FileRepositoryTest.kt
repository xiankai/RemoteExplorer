package com.bespectacledcyborg.remoteexplorer.data

import LocalDatabaseDataSource
import com.bespectacledcyborg.remoteexplorer.data.db.DirTagRelation
import com.bespectacledcyborg.remoteexplorer.data.db.DirectorySync
import com.bespectacledcyborg.remoteexplorer.data.db.FileType
import com.bespectacledcyborg.remoteexplorer.data.db.IndexedDirectory
import com.bespectacledcyborg.remoteexplorer.data.db.LocalDatabaseDao
import com.bespectacledcyborg.remoteexplorer.data.db.TagAlias
import com.bespectacledcyborg.remoteexplorer.data.db.TagAliasIngest
import com.bespectacledcyborg.remoteexplorer.data.db.TagAliasPair
import com.bespectacledcyborg.remoteexplorer.data.db.TagIndexIngest
import com.bespectacledcyborg.remoteexplorer.data.db.LocalFile
import com.bespectacledcyborg.remoteexplorer.data.db.LocalFileStamp
import com.bespectacledcyborg.remoteexplorer.data.db.LocalTag
import com.bespectacledcyborg.remoteexplorer.data.db.LocalTagWithMetadata
import com.bespectacledcyborg.remoteexplorer.data.db.Pairing
import com.bespectacledcyborg.remoteexplorer.data.db.TagStatus
import com.bespectacledcyborg.remoteexplorer.data.db.ThumbnailStatus
import com.bespectacledcyborg.remoteexplorer.data.perf.LoadMetric
import com.bespectacledcyborg.remoteexplorer.data.perf.LoadMetrics
import com.bespectacledcyborg.remoteexplorer.data.perf.RecordingLoadMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

/**
 * Covers the cache-vs-server decision in [FileRepository.listFiles] and the reconcile behind
 * it — the logic that decides whether a listing costs a network round trip, what a listing
 * is allowed to overwrite when it comes back, and the search path that was silently broken
 * until it was exercised against a real share.
 *
 * Runs on the JVM with no Android, no Room and no server: [FakeFileDataSource] stands in for
 * SMB and [FakeLocalDatabaseDao] for the database, which is what the FileDataSource seam
 * exists for. `reconcileDirectory` is a `@Transaction` default method on the DAO interface,
 * so the fake inherits the real implementation and these tests exercise it directly rather
 * than a restatement of it.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class) // UnconfinedTestDispatcher
class FileRepositoryTest {

    private val ttl = 60_000L

    /** Movable clock, so a TTL can be crossed without sleeping through it. */
    private var now = 1_000_000L

    private fun remoteFile(name: String, lastModified: Long = 0) = File(
        filename = name,
        parentPath = "Photos",
        lastModified = Instant.fromEpochMilliseconds(lastModified),
        allocationSize = 0,
        fileAttributes = 0,
    )

    private fun cachedFile(
        name: String,
        lastModified: Long = 0,
        tagStatus: TagStatus = TagStatus.UNPROCESSED,
        thumbnailStatus: ThumbnailStatus = ThumbnailStatus.UNPROCESSED,
    ) = LocalFile(
        connectionId = 1,
        parentPath = "Photos",
        filename = name,
        type = FileType.FILE,
        canHaveThumbnail = false,
        tagStatus = tagStatus,
        thumbnailStatus = thumbnailStatus,
        lastModified = Instant.fromEpochMilliseconds(lastModified),
    )

    private fun repository(
        remote: FakeFileDataSource,
        dao: FakeLocalDatabaseDao,
        // The real predicate needs android.webkit.MimeTypeMap. A constant keeps Android out
        // of these tests; a test that cares which branch of the mapping it lands in says so.
        canHaveThumbnail: (String) -> Boolean = { false },
        metrics: LoadMetrics = LoadMetrics.NONE,
    ): FileRepository {
        val dispatcher = UnconfinedTestDispatcher()
        return FileRepository(
            remote,
            LocalDatabaseDataSource(dao, dispatcher),
            dispatcher,
            canHaveThumbnail = canHaveThumbnail,
            clock = { now },
            listingTtlMillis = ttl,
            metrics = metrics,
            sourceKind = { "local" },
        )
    }

    @Test
    fun `a paired local folder is created when its share twin arrived in the index`() = runTest {
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        dao.indexedDirectories += IndexedDirectory(1, "gallery-dl/pixiv/[1] x", 1_790_047_563)
        val indexed = cachedFile("[1] x").copy(connectionId = 2, parentPath = "pixiv", type = FileType.FOLDER)
        val unindexed = indexed.copy(filename = "[2] y")
        val image = indexed.copy(filename = "cover.jpg", type = FileType.FILE)
        val pairings = Pairings(
            listOf(Pairing(
                localConnectionId = 2, localSubPath = "",
                remoteConnectionId = 1, remoteSubPath = "gallery-dl",
            ))
        )

        val created = repository(FakeFileDataSource(), dao)
            .createdDates(listOf(indexed, unindexed, image), pairings)

        assertEquals(mapOf("pixiv/[1] x" to Instant.fromEpochMilliseconds(1_790_047_563_000)), created)
    }

    @Test
    fun `a listing that reaches the source is timed with its source and size`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("a.jpg"), remoteFile("b.jpg")))
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        val metrics = RecordingLoadMetrics()

        repository(remote, dao, metrics = metrics).listFiles(1, "Photos").toList()

        val recorded = metrics.recorded.single()
        assertEquals(LoadMetric.FOLDER_LISTING, recorded.metric)
        assertEquals(
            mapOf("source" to "local", "entries" to "1-10", "forced" to "false"),
            recorded.attributes,
        )
    }

    @Test
    fun `a listing served from the cache records no listing time`() = runTest {
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("beach.jpg")))
        freshlySynced(dao)
        val metrics = RecordingLoadMetrics()

        repository(FakeFileDataSource(), dao, metrics = metrics).listFiles(1, "Photos").toList()

        assertEquals(emptyList<RecordingLoadMetrics.Recorded>(), metrics.recorded)
    }

    @Test
    fun `two listings of the same folder at once read it from the source once`() = runBlocking {
        val inside = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val remote = FakeFileDataSource(listOf(remoteFile("a.jpg"))) {
            inside.countDown()
            release.await(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        val repository = FileRepository(
            remote,
            LocalDatabaseDataSource(dao, Dispatchers.IO),
            Dispatchers.IO,
            canHaveThumbnail = { false },
            clock = { now },
            listingTtlMillis = ttl,
        )

        val first = async(Dispatchers.IO) { repository.listFiles(1, "Photos").toList() }
        inside.await(5, java.util.concurrent.TimeUnit.SECONDS)
        val second = async(Dispatchers.IO) { repository.listFiles(1, "Photos").toList() }
        delay(200)
        release.countDown()

        assertEquals(listOf("a.jpg"), first.await().last().files.map { it.filename })
        assertEquals(listOf("a.jpg"), second.await().last().files.map { it.filename })
        assertEquals(1, remote.listCalls)
    }

    @Test
    fun `a waiter takes over when the listing it joined is cancelled`() = runBlocking {
        val inside = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val remote = FakeFileDataSource(listOf(remoteFile("a.jpg"))) {
            inside.countDown()
            release.await(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        val repository = FileRepository(
            remote,
            LocalDatabaseDataSource(dao, Dispatchers.IO),
            Dispatchers.IO,
            canHaveThumbnail = { false },
            clock = { now },
            listingTtlMillis = ttl,
        )

        val abandoned = async(Dispatchers.IO) { repository.listFiles(1, "Photos").toList() }
        inside.await(5, java.util.concurrent.TimeUnit.SECONDS)
        val waiter = async(Dispatchers.IO) { repository.listFiles(1, "Photos").toList() }
        delay(200)
        abandoned.cancel()
        release.countDown()

        assertEquals(listOf("a.jpg"), waiter.await().last().files.map { it.filename })
        assertEquals(2, remote.listCalls)
    }

    @Test
    fun `a forced refresh still lists even while another listing is running`() = runBlocking {
        val inside = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val remote = FakeFileDataSource(listOf(remoteFile("a.jpg"))) {
            inside.countDown()
            release.await(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        val repository = FileRepository(
            remote,
            LocalDatabaseDataSource(dao, Dispatchers.IO),
            Dispatchers.IO,
            canHaveThumbnail = { false },
            clock = { now },
            listingTtlMillis = ttl,
        )

        val first = async(Dispatchers.IO) { repository.listFiles(1, "Photos").toList() }
        inside.await(5, java.util.concurrent.TimeUnit.SECONDS)
        val forced = async(Dispatchers.IO) {
            repository.listFiles(1, "Photos", refresh = RefreshMode.FORCE).toList()
        }
        delay(200)
        release.countDown()
        first.await()
        forced.await()

        assertEquals(2, remote.listCalls)
    }

    @Test
    fun `entry counts are bucketed so the attribute stays low-cardinality`() {
        assertEquals(
            listOf("0", "1-10", "11-100", "101-1000", "1000+"),
            listOf(0, 10, 11, 1000, 1001).map(::entriesBucket),
        )
    }

    /** A directory synced just now, so the TTL has not expired. */
    private suspend fun freshlySynced(dao: FakeLocalDatabaseDao) {
        dao.upsertDirectorySync(DirectorySync(1, "Photos", Instant.fromEpochMilliseconds(now)))
    }

    @Test
    fun `serves a cached listing without touching the server`() = runTest {
        val remote = FakeFileDataSource()
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("beach.jpg")))
        freshlySynced(dao)

        val emissions = repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(1, emissions.size)
        assertEquals(listOf("beach.jpg"), emissions.single().files.map { it.filename })
        assertEquals("a listing inside the TTL must not reach the server", 0, remote.listCalls)
    }

    @Test
    fun `an empty directory inside the ttl is not re-listed`() = runTest {
        // Regression: the cache was consulted with `ifEmpty`, so a directory that is
        // genuinely empty looked exactly like one that had never been fetched and went back
        // to SMB on every single visit. The sync record is what tells them apart.
        val remote = FakeFileDataSource()
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        freshlySynced(dao)

        val emissions = repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(emptyList<String>(), emissions.single().files.map { it.filename })
        assertEquals(0, remote.listCalls)
    }

    @Test
    fun `emits the cached listing before the reconciled one`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("fresh.jpg")))
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("stale.jpg")))
        dao.upsertDirectorySync(DirectorySync(1, "Photos", Instant.fromEpochMilliseconds(now - ttl)))

        val emissions = repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(2, emissions.size)
        assertEquals(listOf("stale.jpg"), emissions[0].files.map { it.filename })
        assertTrue("the cached emission must say more is coming", emissions[0].syncing)
        assertEquals(listOf("fresh.jpg"), emissions[1].files.map { it.filename })
        assertTrue("the reconciled emission is final", !emissions[1].syncing)
    }

    @Test
    fun `a directory never synced emits only once`() = runTest {
        // Nothing cached and no sync record: emitting an empty list first would flash an
        // empty folder before filling it in.
        val remote = FakeFileDataSource(listOf(remoteFile("city.jpg")))
        val dao = FakeLocalDatabaseDao(cached = emptyList())

        val emissions = repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(1, emissions.size)
        assertEquals(listOf("city.jpg"), emissions.single().files.map { it.filename })
        assertEquals(1, remote.listCalls)
    }

    @Test
    fun `re-lists once the ttl has passed`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("beach.jpg")))
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("beach.jpg")))
        freshlySynced(dao)
        val repository = repository(remote, dao)

        repository.listFiles(1, "Photos").toList()
        assertEquals(0, remote.listCalls)

        now += ttl
        repository.listFiles(1, "Photos").toList()
        assertEquals(1, remote.listCalls)
    }

    @Test
    fun `a forced refresh ignores the ttl`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("fresh.jpg")))
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("stale.jpg")))
        freshlySynced(dao)

        val emissions = repository(remote, dao)
            .listFiles(1, "Photos", refresh = RefreshMode.FORCE)
            .toList()

        assertEquals(1, remote.listCalls)
        assertEquals(listOf("fresh.jpg"), emissions.last().files.map { it.filename })
    }

    @Test
    fun `reconciling keeps the derived state of a file that has not changed`() = runTest {
        // The bug this replaces: the listing was written back with a single @Upsert, which
        // writes every column — so a refresh reset thumbnailStatus and tagStatus for the
        // whole directory and the app re-derived both for files that had not moved.
        val remote = FakeFileDataSource(listOf(remoteFile("beach.jpg", lastModified = 10)))
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile(
                    "beach.jpg",
                    lastModified = 10,
                    tagStatus = TagStatus.SUCCESS,
                    thumbnailStatus = ThumbnailStatus.SUCCESS,
                )
            )
        )

        repository(remote, dao).listFiles(1, "Photos").toList()

        val reconciled = dao.getFiles(1, "Photos").single()
        assertEquals(TagStatus.SUCCESS, reconciled.tagStatus)
        assertEquals(ThumbnailStatus.SUCCESS, reconciled.thumbnailStatus)
    }

    @Test
    fun `a failed thumbnail survives an ordinary reconcile`() = runTest {
        // The point of recording ERROR at all: an undecodable file must not be re-read and
        // re-decoded every time its cell scrolls back into view. An unforced listing is
        // exactly that case, so the record has to outlive it.
        val remote = FakeFileDataSource(listOf(remoteFile("clip.mp4", lastModified = 10)))
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile("clip.mp4", lastModified = 10, thumbnailStatus = ThumbnailStatus.ERROR)
            )
        )
        now += ttl + 1

        repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(ThumbnailStatus.ERROR, dao.getFiles(1, "Photos").single().thumbnailStatus)
    }

    @Test
    fun `pull-to-refresh puts a failed thumbnail back in the queue`() = runTest {
        // And the escape hatch. A recorded failure otherwise outlives the app gaining a
        // decoder that could now read the file, which has already happened once, so the
        // user needs some way to ask again that is not reinstalling.
        val remote = FakeFileDataSource(listOf(remoteFile("clip.mp4", lastModified = 10)))
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile("clip.mp4", lastModified = 10, thumbnailStatus = ThumbnailStatus.ERROR)
            )
        )

        repository(remote, dao).listFiles(1, "Photos", refresh = RefreshMode.FORCE).toList()

        assertEquals(
            ThumbnailStatus.UNPROCESSED,
            dao.getFiles(1, "Photos").single().thumbnailStatus,
        )
    }

    @Test
    fun `pull-to-refresh leaves a successful thumbnail alone`() = runTest {
        // Only failures are retried. Clearing SUCCESS too would make every refresh throw
        // away the whole directory's thumbnails and regenerate them, which is the cost this
        // work exists to remove.
        val remote = FakeFileDataSource(listOf(remoteFile("beach.jpg", lastModified = 10)))
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile("beach.jpg", lastModified = 10, thumbnailStatus = ThumbnailStatus.SUCCESS)
            )
        )

        repository(remote, dao).listFiles(1, "Photos", refresh = RefreshMode.FORCE).toList()

        assertEquals(
            ThumbnailStatus.SUCCESS,
            dao.getFiles(1, "Photos").single().thumbnailStatus,
        )
    }

    @Test
    fun `reconciling re-derives a file whose contents changed`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("beach.jpg", lastModified = 20)))
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile(
                    "beach.jpg",
                    lastModified = 10,
                    tagStatus = TagStatus.SUCCESS,
                    thumbnailStatus = ThumbnailStatus.SUCCESS,
                )
            )
        )

        // Thumbnail-eligible, so "re-derive" means back to UNPROCESSED rather than to the
        // UNSUPPORTED this mapping gives anything that cannot have one.
        repository(remote, dao, canHaveThumbnail = { true }).listFiles(1, "Photos").toList()

        val reconciled = dao.getFiles(1, "Photos").single()
        assertEquals(Instant.fromEpochMilliseconds(20), reconciled.lastModified)
        assertEquals(TagStatus.UNPROCESSED, reconciled.tagStatus)
        assertEquals(ThumbnailStatus.UNPROCESSED, reconciled.thumbnailStatus)
    }

    @Test
    fun `reconciling forgets a file the server no longer lists`() = runTest {
        // @Upsert could only ever add or update, so a file deleted on the share stayed in
        // the cache for the life of the install and the gallery kept offering it.
        val remote = FakeFileDataSource(listOf(remoteFile("kept.jpg")))
        val dao = FakeLocalDatabaseDao(
            cached = listOf(cachedFile("kept.jpg"), cachedFile("deleted-on-server.jpg"))
        )

        val emissions = repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(listOf("kept.jpg"), emissions.last().files.map { it.filename })
        assertEquals(listOf("kept.jpg"), dao.getFiles(1, "Photos").map { it.filename })
        assertEquals(
            "its tag relations must go with it, or they keep inflating tag counts",
            listOf("deleted-on-server.jpg"),
            dao.deletedTagRelations,
        )
    }

    @Test
    fun `an empty listing empties the directory`() = runTest {
        // Deliberate, and the reason is in the pragma on the delete pass: getting here means
        // SMB answered, and smbj throws rather than returning empty when a directory is
        // missing or the share is unreachable. Guarding this would leave a directory that was
        // genuinely emptied on the share showing its old contents forever.
        val remote = FakeFileDataSource(emptyList())
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("gone.jpg")))

        val emissions = repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(emptyList<String>(), emissions.last().files.map { it.filename })
        assertEquals(emptyList<String>(), dao.getFiles(1, "Photos").map { it.filename })
    }

    @Test
    fun `records the sync so the next visit can be served from the cache`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("city.jpg")))
        val dao = FakeLocalDatabaseDao(cached = emptyList())

        assertNull(dao.getDirectorySync(1, "Photos"))
        repository(remote, dao).listFiles(1, "Photos").toList()

        assertEquals(Instant.fromEpochMilliseconds(now), dao.getDirectorySync(1, "Photos")?.lastSyncedAt)
    }

    @Test
    fun `a folder nobody has opened is listed once to make its cover`() = runTest {
        val remote = FakeFileDataSource(
            listOf("c.jpg", "notes.txt", "a.jpg", "b.jpg", "e.jpg", "d.jpg").map { remoteFile(it) }
        )
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        val repository = repository(remote, dao, canHaveThumbnail = { it.endsWith(".jpg") })

        val cover = repository.folderCover(1, "Photos")

        assertEquals(1, remote.listCalls)
        assertEquals(
            "only images, in name order, four of them",
            listOf("Photos/a.jpg", "Photos/b.jpg", "Photos/c.jpg", "Photos/d.jpg"),
            cover.images,
        )

        repository.folderCover(1, "Photos")
        assertEquals("the second ask is answered from the cache", 1, remote.listCalls)
    }

    @Test
    fun `a folder already looked at is not re-listed for its cover`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("new.jpg")))
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        dao.upsertDirectorySync(DirectorySync(1, "Photos", Instant.fromEpochMilliseconds(now - 10 * ttl)))

        val cover = repository(remote, dao, canHaveThumbnail = { true }).folderCover(1, "Photos")

        assertEquals(0, remote.listCalls)
        assertEquals(emptyList<String>(), cover.images)
    }

    @Test
    fun `a cover leaves out files that cannot have a thumbnail or failed to make one`() = runTest {
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile("a.jpg", thumbnailStatus = ThumbnailStatus.ERROR),
                cachedFile("b.json", thumbnailStatus = ThumbnailStatus.UNSUPPORTED),
                cachedFile("c.jpg", thumbnailStatus = ThumbnailStatus.SUCCESS),
                cachedFile("d.jpg"),
            )
        )
        freshlySynced(dao)

        val cover = repository(FakeFileDataSource(), dao).folderCover(1, "Photos")

        assertEquals(listOf("Photos/c.jpg", "Photos/d.jpg"), cover.images)
    }

    @Test
    fun `an image that 404s is re-listed away, and the cover picks the next one`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("b.jpg"), remoteFile("c.jpg")))
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("a.jpg"), cachedFile("b.jpg")))
        freshlySynced(dao)
        val repository = repository(remote, dao, canHaveThumbnail = { true })
        assertEquals(listOf("Photos/a.jpg", "Photos/b.jpg"), repository.folderCover(1, "Photos").images)

        repository.forgetMissingCoverImage(1, "Photos/a.jpg")

        assertEquals(1, remote.listCalls)
        assertEquals(listOf("Photos/b.jpg", "Photos/c.jpg"), repository.folderCover(1, "Photos").images)
    }

    @Test
    fun `an image that 404s while still listed is skipped all the same`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("a.jpg"), remoteFile("b.jpg")))
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("a.jpg"), cachedFile("b.jpg")))
        freshlySynced(dao)
        val repository = repository(remote, dao, canHaveThumbnail = { true })

        repository.forgetMissingCoverImage(1, "Photos/a.jpg")

        assertEquals(listOf("Photos/b.jpg"), repository.folderCover(1, "Photos").images)
    }

    @Test
    fun `a skipped image is back in the running once its folder is listed again`() = runTest {
        val remote = FakeFileDataSource(listOf(remoteFile("a.jpg"), remoteFile("b.jpg")))
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("a.jpg"), cachedFile("b.jpg")))
        freshlySynced(dao)
        val repository = repository(remote, dao, canHaveThumbnail = { true })
        repository.forgetMissingCoverImage(1, "Photos/a.jpg")

        repository.listFiles(1, "Photos", refresh = RefreshMode.FORCE).toList()

        assertEquals(listOf("Photos/a.jpg", "Photos/b.jpg"), repository.folderCover(1, "Photos").images)
    }

    @Test
    fun `a folder that has gone lends no cover, and its rows are left alone`() = runTest {
        val remote = FakeFileDataSource(gone = true)
        val dao = FakeLocalDatabaseDao(cached = listOf(cachedFile("a.jpg"), cachedFile("b.jpg")))
        freshlySynced(dao)
        val repository = repository(remote, dao, canHaveThumbnail = { true })

        repository.forgetMissingCoverImage(1, "Photos/a.jpg")

        assertEquals(emptyList<String>(), repository.folderCover(1, "Photos").images)
        assertEquals(2, repository.listFiles(1, "Photos", showHidden = true).toList().first().files.size)
    }

    @Test
    fun `a subfolder that has gone is stepped over rather than failing the parent's cover`() = runTest {
        val remote = FakeFileDataSource(gone = true)
        val dao = FakeLocalDatabaseDao(cached = emptyList())

        val cover = repository(remote, dao, canHaveThumbnail = { true }).folderCover(1, "Photos")

        assertEquals(emptyList<String>(), cover.images)
    }

    @Test
    fun `a cover picks pages numbered without padding in numeric order`() = runTest {
        val dao = FakeLocalDatabaseDao(
            cached = listOf("10.jpg", "100.jpg", "2.jpg", "1.jpg", "3.jpg").map { cachedFile(it) }
        )
        freshlySynced(dao)

        val cover = repository(FakeFileDataSource(), dao).folderCover(1, "Photos")

        assertEquals(listOf("Photos/1.jpg", "Photos/2.jpg", "Photos/3.jpg", "Photos/10.jpg"), cover.images)
    }

    @Test
    fun `a listing leaves out clutter unless hidden files are shown`() = runTest {
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile(".DS_Store"),
                cachedFile("download-archive.sqlite3-journal"),
                cachedFile("beach.jpg"),
            )
        )
        freshlySynced(dao)
        val repository = repository(FakeFileDataSource(), dao)

        val hidden = repository.listFiles(1, "Photos").toList().last().files
        val shown = repository.listFiles(1, "Photos", showHidden = true).toList().last().files

        assertEquals(listOf("beach.jpg"), hidden.map { it.filename })
        assertEquals(3, shown.size)
    }

    @Test
    fun `a paired copy of the tag index folder is hidden by its canonical path`() = runTest {
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile("_index").copy(connectionId = 2, parentPath = "", type = FileType.FOLDER),
                cachedFile("pixiv").copy(connectionId = 2, parentPath = "", type = FileType.FOLDER),
            )
        )
        dao.upsertDirectorySync(DirectorySync(2, "", Instant.fromEpochMilliseconds(now)))
        val pairings = Pairings(
            listOf(Pairing(
                localConnectionId = 2, localSubPath = "",
                remoteConnectionId = 1, remoteSubPath = "gallery-dl",
            ))
        )
        val dispatcher = UnconfinedTestDispatcher()
        val repository = FileRepository(
            FakeFileDataSource(),
            LocalDatabaseDataSource(dao, dispatcher),
            dispatcher,
            canHaveThumbnail = { false },
            clock = { now },
            listingTtlMillis = ttl,
            canonicalize = pairings::canonicalize,
        )

        val files = repository.listFiles(2, "").toList().last().files

        assertEquals(listOf("pixiv"), files.map { it.filename })
    }

    @Test
    fun `a cover looks past AppleDouble files that sort ahead of the real images`() = runTest {
        val dao = FakeLocalDatabaseDao(
            cached = listOf("._a.jpg", "._b.jpg", "._c.jpg", "._d.jpg", "a.jpg", "b.jpg")
                .map { cachedFile(it) }
        )
        freshlySynced(dao)

        val cover = repository(FakeFileDataSource(), dao).folderCover(1, "Photos")

        assertEquals(listOf("Photos/a.jpg", "Photos/b.jpg"), cover.images)
    }

    @Test
    fun `a hidden folder lends no cover to its parent`() = runTest {
        val dao = FakeLocalDatabaseDao(
            cached = listOf(
                cachedFile(".samples").copy(type = FileType.FOLDER),
                cachedFile("x.jpg").copy(parentPath = "Photos/.samples"),
            )
        )
        freshlySynced(dao)
        dao.upsertDirectorySync(DirectorySync(1, "Photos/.samples", Instant.fromEpochMilliseconds(now)))

        val cover = repository(FakeFileDataSource(), dao).folderCover(1, "Photos")

        assertEquals(emptyList<String>(), cover.images)
    }
}

/** Stands in for SMB. Nothing under test opens a file, so [openFile] refuses. */
private class FakeFileDataSource(
    private val files: List<File> = emptyList(),
    private val gone: Boolean = false,
    private val whileListing: () -> Unit = {},
) : FileDataSource {
    private val calls = java.util.concurrent.atomic.AtomicInteger()
    val listCalls: Int get() = calls.get()

    override fun connect(details: SourceDetails) = Unit

    override fun listFiles(
        connectionId: ConnectionId,
        currentPath: String,
        filter: String,
    ): List<File> {
        calls.incrementAndGet()
        whileListing()
        if (gone) throw java.io.FileNotFoundException(currentPath)
        return files
    }

    override fun openFile(connectionId: ConnectionId, path: String) =
        throw UnsupportedOperationException("nothing in FileRepository's listing opens a file")
}

/**
 * Stands in for Room, holding the directory's rows in a list so that `reconcileDirectory` —
 * inherited from the DAO interface — operates on real state. Only the methods
 * [FileRepository] reaches are implemented; the rest throw, so a test that starts depending
 * on them fails loudly rather than on a silent empty list.
 */
private class FakeLocalDatabaseDao(
    cached: List<LocalFile>,
) : LocalDatabaseDao {
    private val files = cached.toMutableList()
    private val syncs = mutableMapOf<Pair<Int, String>, DirectorySync>()
    val indexedDirectories = mutableListOf<IndexedDirectory>()

    /** Filenames whose tag relations were cleared by a reconcile. */
    val deletedTagRelations = mutableListOf<String>()

    override suspend fun getFiles(connectionId: Int, parentPath: String): List<LocalFile> =
        files.filter { it.connectionId == connectionId && it.parentPath == parentPath }

    override suspend fun getFileStamps(connectionId: Int, parentPath: String): List<LocalFileStamp> =
        getFiles(connectionId, parentPath).map { LocalFileStamp(it.filename, it.lastModified) }

    override suspend fun insertNewFiles(files: List<LocalFile>) {
        // IGNORE on conflict: a row that is already there wins.
        files.forEach { candidate ->
            val exists = this.files.any {
                it.connectionId == candidate.connectionId &&
                    it.parentPath == candidate.parentPath &&
                    it.filename == candidate.filename
            }
            if (!exists) this.files += candidate
        }
    }

    override suspend fun refreshChangedFile(
        connectionId: Int,
        parentPath: String,
        filename: String,
        type: FileType,
        lastModified: Instant,
        thumbnailStatus: ThumbnailStatus,
        tagStatus: TagStatus,
    ) {
        files.replaceAll {
            if (it.connectionId == connectionId &&
                it.parentPath == parentPath &&
                it.filename == filename
            ) {
                it.copy(
                    type = type,
                    lastModified = lastModified,
                    thumbnailStatus = thumbnailStatus,
                    tagStatus = tagStatus,
                )
            } else {
                it
            }
        }
    }

    override suspend fun deleteFiles(connectionId: Int, parentPath: String, filenames: List<String>) {
        files.removeAll {
            it.connectionId == connectionId &&
                it.parentPath == parentPath &&
                it.filename in filenames
        }
    }

    override suspend fun deleteFileTagRelations(
        connectionId: Int,
        parentPath: String,
        filenames: List<String>,
    ) {
        deletedTagRelations += filenames
    }

    override suspend fun getDirectorySync(connectionId: Int, parentPath: String): DirectorySync? =
        syncs[connectionId to parentPath]

    override suspend fun upsertDirectorySync(sync: DirectorySync) {
        syncs[sync.connectionId to sync.parentPath] = sync
    }

    override suspend fun getFilesWithTag(tag: String): List<LocalFile> = notUsed()
    override suspend fun getFolders(connectionId: Int, parentPath: String, type: FileType) = notUsed()
    override suspend fun getCoverCandidates(
        connectionId: Int,
        parentPath: String,
        type: FileType,
        excluded: List<ThumbnailStatus>,
    ): List<LocalFile> = files.filter {
        it.connectionId == connectionId && it.parentPath == parentPath &&
            it.type == type && it.thumbnailStatus !in excluded
    }
    override suspend fun getProcessedFolderThumbnails(
        connectionId: Int,
        parentPath: String,
        thumbnailStatus: ThumbnailStatus,
        limit: Int,
    ): List<String> = notUsed()

    override suspend fun getTags(): List<LocalTagWithMetadata> = notUsed()
    override suspend fun getKnownTags(): List<String> = notUsed()
    override suspend fun addTag(tag: LocalTag) = notUsed()
    override suspend fun addFileTagRelation(relation: com.bespectacledcyborg.remoteexplorer.data.db.FileTagRelation) =
        notUsed()

    override suspend fun updateThumbnailStatus(
        connectionId: Int,
        parentPath: String,
        filename: String,
        status: ThumbnailStatus,
    ) = notUsed()

    override suspend fun getThumbnailStatus(
        connectionId: Int,
        parentPath: String,
        filename: String,
    ): ThumbnailStatus? = files.firstOrNull { it.filename == filename }?.thumbnailStatus

    override suspend fun clearFailedThumbnails(connectionId: Int, parentPath: String) {
        files.replaceAll {
            if (it.thumbnailStatus == ThumbnailStatus.ERROR) {
                it.copy(thumbnailStatus = ThumbnailStatus.UNPROCESSED)
            } else {
                it
            }
        }
    }

    // The rolled-up tag index. None of it is reachable from FileRepository, and the real
    // queries are covered against a real database in TagIndexDaoTest — a fake reimplementing
    // a UNION would only ever agree with whatever this file thought it said.
    override suspend fun getDirectoriesWithTag(tag: String): List<DirTagRelation> = notUsed()

    override suspend fun getDirectoryTags(connectionId: Int, path: String): List<String> = notUsed()

    override suspend fun getTagsOn(connectionId: Int, directory: String, filename: String?): List<LocalTagWithMetadata> = notUsed()

    override suspend fun getAliasCanonicals(connectionId: Int, tags: List<String>): List<String> = notUsed()

    override suspend fun getTagIndexIngest(connectionId: Int): TagIndexIngest? = notUsed()

    override suspend fun upsertTagIndexIngest(ingest: TagIndexIngest) = notUsed()

    override suspend fun addDirTagRelation(relation: DirTagRelation) = notUsed()

    override suspend fun deleteDirTagRelations(connectionId: Int, parentPath: String) = notUsed()

    override suspend fun clearIngestedTags(connectionId: Int) = notUsed()

    override suspend fun getTagAliasGeneration(connectionId: Int): String? = notUsed()

    override suspend fun upsertTagAliasIngest(ingest: TagAliasIngest) = notUsed()

    override suspend fun addTagAliases(aliases: List<TagAlias>) = notUsed()

    override suspend fun clearTagAliases(connectionId: Int) = notUsed()
    override suspend fun clearTagHidden(connectionId: Int) = notUsed()
    override suspend fun addTagHidden(hidden: List<com.bespectacledcyborg.remoteexplorer.data.db.TagHidden>) = notUsed()
    override suspend fun getTagAliasPairs(): List<TagAliasPair> = notUsed()
    override suspend fun clearAnnotationKinds(connectionId: Int) = notUsed()
    override suspend fun deleteAnnotationKinds(connectionId: Int, parentPath: String) = notUsed()
    override suspend fun addAnnotationKinds(kinds: List<com.bespectacledcyborg.remoteexplorer.data.db.DirAnnotationKind>) = notUsed()
    override suspend fun getAnnotatedDirectories(kind: String): List<com.bespectacledcyborg.remoteexplorer.data.db.AnnotatedDirectory> = notUsed()
    override suspend fun clearSourceLinks(connectionId: Int) = notUsed()
    override suspend fun deleteSourceLinks(connectionId: Int, parentPath: String) = notUsed()
    override suspend fun addSourceLinks(links: List<com.bespectacledcyborg.remoteexplorer.data.db.SourceLink>) = notUsed()
    override suspend fun getSourceLink(connectionId: Int, parentPath: String, filename: String) = notUsed()
    override suspend fun clearIndexedDirectories(connectionId: Int) = notUsed()
    override suspend fun deleteIndexedDirectory(connectionId: Int, parentPath: String) = notUsed()
    override suspend fun upsertIndexedDirectory(directory: com.bespectacledcyborg.remoteexplorer.data.db.IndexedDirectory) = notUsed()
    override suspend fun getNewestDirectories(limit: Int): List<com.bespectacledcyborg.remoteexplorer.data.db.IndexedDirectory> = notUsed()
    override suspend fun getIndexedDirectories(connectionId: Int, paths: List<String>) =
        indexedDirectories.filter { it.connectionId == connectionId && it.parentPath in paths }

    private fun notUsed(): Nothing =
        throw UnsupportedOperationException("not part of the behaviour under test")
}

private const val LOCAL = 2
private const val NAS = 1
private const val FOLDER_ATTRIBUTE = 0x10L

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PairedListingTest {

    private var now = 1_000_000L

    private val pairings = Pairings(
        listOf(Pairing(
            localConnectionId = LOCAL, localSubPath = "",
            remoteConnectionId = NAS, remoteSubPath = "gallery-dl",
        ))
    )

    private fun entry(name: String, lastModified: Long = 0, folder: Boolean = false) = File(
        filename = name,
        parentPath = "",
        lastModified = Instant.fromEpochMilliseconds(lastModified),
        allocationSize = 0,
        fileAttributes = if (folder) FOLDER_ATTRIBUTE else 0,
    )

    private val opened = mutableListOf<ConnectionId>()
    private val unreachable = mutableListOf<FileIdentity>()

    private fun repository(
        source: ScriptedFileDataSource,
        dao: FakeLocalDatabaseDao,
        metrics: LoadMetrics = LoadMetrics.NONE,
        open: (ConnectionId) -> Unit = {},
        canonicalize: (ConnectionId, String) -> FileIdentity = pairings::canonicalize,
        pendingMoves: PendingMoves = PendingMoves.NONE,
    ): FileRepository {
        val dispatcher = UnconfinedTestDispatcher()
        return FileRepository(
            source,
            LocalDatabaseDataSource(dao, dispatcher),
            dispatcher,
            canHaveThumbnail = { false },
            clock = { now },
            listingTtlMillis = 60_000L,
            metrics = metrics,
            sourceKind = { if (it == LOCAL) "local" else "smb" },
            canonicalize = canonicalize,
            ensureOpen = {
                opened += it
                open(it)
            },
            onShareUnreachable = { share, _ -> unreachable += share },
            pendingMoves = pendingMoves,
        )
    }

    private class RecordedPendingMoves(var names: Map<FileIdentity, Set<String>>) : PendingMoves {
        val settled = mutableListOf<Pair<FileIdentity, Set<String>>>()
        override suspend fun namesIn(folder: FileIdentity) = names[folder].orEmpty()
        override suspend fun settle(folder: FileIdentity, listed: Set<String>, now: Long) {
            settled += folder to listed
        }
    }

    @Test
    fun `a name moved locally stays hidden on the share until Syncthing carries it`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("renamed", folder = true)),
                (NAS to "gallery-dl/pixiv") to listOf(entry("original", folder = true), entry("nas.jpg")),
            )
        )
        val share = FileIdentity(NAS, "gallery-dl/pixiv")
        val pending = RecordedPendingMoves(mapOf(share to setOf("original")))

        val files = repository(source, FakeLocalDatabaseDao(cached = emptyList()), pendingMoves = pending)
            .listFiles(LOCAL, "pixiv").toList().last().files

        assertEquals(listOf("nas.jpg", "renamed"), files.map { it.filename }.sorted())
        assertEquals(listOf(share to setOf("original", "nas.jpg")), pending.settled)
    }

    @Test
    fun `the share's names from the last merged listing are kept for the side badges`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("a.jpg")),
                (NAS to "gallery-dl/pixiv") to listOf(entry("Both.jpg"), entry(".stfolder", folder = true)),
            )
        )
        val repository = repository(source, FakeLocalDatabaseDao(cached = emptyList()))

        assertEquals(null, repository.shareNamesLastListed(LOCAL, "pixiv"))
        repository.listFiles(LOCAL, "pixiv").toList()

        assertEquals(setOf("both.jpg"), repository.shareNamesLastListed(LOCAL, "pixiv"))
    }

    @Test
    fun `an unreachable share forgets the names it listed before`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("a.jpg")),
                (NAS to "gallery-dl/pixiv") to listOf(entry("both.jpg")),
            )
        )
        var shareDown = false
        val repository = repository(
            source,
            FakeLocalDatabaseDao(cached = emptyList()),
            open = { if (it == NAS && shareDown) throw java.io.IOException("down") },
        )
        repository.listFiles(LOCAL, "pixiv").toList()

        shareDown = true
        repository.listFiles(LOCAL, "pixiv", RefreshMode.FORCE).toList()

        assertEquals(null, repository.shareNamesLastListed(LOCAL, "pixiv"))
    }

    @Test
    fun `a paired folder lists the union of both sides, the local copy winning a clash`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("a.jpg", 5), entry("both.jpg", 5)),
                (NAS to "gallery-dl/pixiv") to listOf(
                    entry("both.jpg", 9), entry("nas.jpg"), entry(".stfolder", folder = true),
                ),
            )
        )
        val dao = FakeLocalDatabaseDao(cached = emptyList())

        val files = repository(source, dao).listFiles(LOCAL, "pixiv").toList().last().files

        assertEquals(listOf("a.jpg", "both.jpg", "nas.jpg"), files.map { it.filename }.sorted())
        assertTrue(files.all { it.connectionId == LOCAL && it.parentPath == "pixiv" })
        assertEquals(Instant.fromEpochMilliseconds(5), files.single { it.filename == "both.jpg" }.lastModified)
        assertEquals(listOf(LOCAL to "pixiv", NAS to "gallery-dl/pixiv"), source.listed)
        assertEquals(listOf(NAS), opened)
    }

    @Test
    fun `each side of a merged listing is timed under its own source`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("a.jpg")),
                (NAS to "gallery-dl/pixiv") to listOf(entry("b.jpg"), entry("c.jpg")),
            )
        )
        val metrics = RecordingLoadMetrics()

        repository(source, FakeLocalDatabaseDao(emptyList()), metrics = metrics)
            .listFiles(LOCAL, "pixiv").toList()

        assertEquals(listOf("local", "smb"), metrics.recorded.map { it.attributes["source"] })
    }

    @Test
    fun `a folder only the share has is listed from the share`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf((NAS to "gallery-dl/pixiv/new") to listOf(entry("x.jpg"), entry("deeper", folder = true)))
        )
        val dao = FakeLocalDatabaseDao(cached = emptyList())

        val files = repository(source, dao).listFiles(LOCAL, "pixiv/new").toList().last().files

        assertEquals(listOf("deeper", "x.jpg"), files.map { it.filename }.sorted())
        assertEquals(FileType.FOLDER, files.single { it.filename == "deeper" }.type)
        assertTrue(files.all { it.connectionId == LOCAL && it.parentPath == "pixiv/new" })
    }

    @Test
    fun `an unreachable share leaves the local listing with no error, and is not retried at once`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("a.jpg")),
                (LOCAL to "other") to listOf(entry("b.jpg")),
            )
        )
        val dao = FakeLocalDatabaseDao(cached = emptyList())
        val repository = repository(source, dao, open = { throw java.io.IOException("no route") })

        val listing = repository.listFiles(LOCAL, "pixiv").toList().last()

        assertEquals(listOf("a.jpg"), listing.files.map { it.filename })
        assertEquals(false, listing.syncing)
        assertEquals(listOf(FileIdentity(NAS, "gallery-dl/pixiv")), unreachable)

        now += 30_000L
        assertEquals(listOf("b.jpg"), repository.listFiles(LOCAL, "other").toList().last().files.map { it.filename })
        assertEquals(listOf(NAS), opened)
    }

    @Test
    fun `a share that fails mid-listing still leaves the local rows`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf((LOCAL to "pixiv") to listOf(entry("a.jpg"))),
            failing = mapOf((NAS to "gallery-dl/pixiv") to java.io.IOException("reset")),
        )

        val repository = repository(source, FakeLocalDatabaseDao(emptyList()))
        val listing = repository.listFiles(LOCAL, "pixiv").toList().last()

        assertEquals(listOf("a.jpg"), listing.files.map { it.filename })
        assertEquals(listOf(FileIdentity(NAS, "gallery-dl/pixiv")), unreachable)
    }

    @Test
    fun `one folder failing on the share does not keep the share from other folders`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf(
                (LOCAL to "pixiv") to listOf(entry("a.jpg")),
                (NAS to "gallery-dl/other") to listOf(entry("b.jpg")),
            ),
            failing = mapOf((NAS to "gallery-dl/pixiv") to java.io.IOException("reset")),
        )
        val repository = repository(source, FakeLocalDatabaseDao(emptyList()))

        repository.listFiles(LOCAL, "pixiv").toList()
        val other = repository.listFiles(LOCAL, "other").toList().last()

        assertEquals(listOf("b.jpg"), other.files.map { it.filename })
    }

    @Test
    fun `a folder the share lacks is the local listing, quietly`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf((LOCAL to "pixiv") to listOf(entry("a.jpg")))
        )

        val listing = repository(source, FakeLocalDatabaseDao(emptyList()))
            .listFiles(LOCAL, "pixiv").toList().last()

        assertEquals(listOf("a.jpg"), listing.files.map { it.filename })
        assertEquals(emptyList<FileIdentity>(), unreachable)
    }

    @Test
    fun `an unpaired local folder never reaches for a share`() = runTest {
        val source = ScriptedFileDataSource(
            mapOf((LOCAL to "pixiv") to listOf(entry("a.jpg")))
        )
        val metrics = RecordingLoadMetrics()

        val files = repository(
            source, FakeLocalDatabaseDao(emptyList()), metrics = metrics, canonicalize = ::FileIdentity,
        ).listFiles(LOCAL, "pixiv").toList().last().files

        assertEquals(listOf("a.jpg"), files.map { it.filename })
        assertEquals(listOf(LOCAL to "pixiv"), source.listed)
        assertEquals(emptyList<ConnectionId>(), opened)
        assertEquals(listOf("local"), metrics.recorded.map { it.attributes["source"] })
    }
}

private class ScriptedFileDataSource(
    private val listings: Map<Pair<ConnectionId, String>, List<File>>,
    private val failing: Map<Pair<ConnectionId, String>, Exception> = emptyMap(),
) : FileDataSource {
    val listed = mutableListOf<Pair<ConnectionId, String>>()

    override fun connect(details: SourceDetails) = Unit

    override fun listFiles(connectionId: ConnectionId, currentPath: String, filter: String): List<File> {
        val key = connectionId to currentPath
        listed += key
        failing[key]?.let { throw it }
        return listings[key] ?: throw java.io.FileNotFoundException(currentPath)
    }

    override fun openFile(connectionId: ConnectionId, path: String) =
        throw UnsupportedOperationException("listing opens no file")
}
