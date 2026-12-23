package com.bespectacledcyborg.remoteexplorer

import ConnectionDataSource
import LocalDatabaseDataSource
import com.bespectacledcyborg.remoteexplorer.data.CaptionRepository
import com.bespectacledcyborg.remoteexplorer.data.ConnectionOpener
import com.bespectacledcyborg.remoteexplorer.data.ConnectionRepository
import com.bespectacledcyborg.remoteexplorer.data.CoverPreferences
import com.bespectacledcyborg.remoteexplorer.data.EntrySides
import com.bespectacledcyborg.remoteexplorer.data.FileDataSource
import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import com.bespectacledcyborg.remoteexplorer.data.FileOperations
import com.bespectacledcyborg.remoteexplorer.data.FileRepository
import com.bespectacledcyborg.remoteexplorer.data.FolderSortRepository
import com.bespectacledcyborg.remoteexplorer.data.GROUP_MODES_PREFERENCES_NAME
import com.bespectacledcyborg.remoteexplorer.data.GroupModes
import com.bespectacledcyborg.remoteexplorer.data.HiddenFiles
import com.bespectacledcyborg.remoteexplorer.data.KeyValueStore
import com.bespectacledcyborg.remoteexplorer.data.LAST_LOCATION_PREFERENCES_NAME
import com.bespectacledcyborg.remoteexplorer.data.LOOPBACK_PREFERENCES_NAME
import com.bespectacledcyborg.remoteexplorer.data.LastLocation
import com.bespectacledcyborg.remoteexplorer.data.LocalRootDataSource
import com.bespectacledcyborg.remoteexplorer.data.LoopbackToken
import com.bespectacledcyborg.remoteexplorer.data.PairingRepository
import com.bespectacledcyborg.remoteexplorer.data.RoutingFileDataSource
import com.bespectacledcyborg.remoteexplorer.data.ServerRepository
import com.bespectacledcyborg.remoteexplorer.data.SettingsRepository
import com.bespectacledcyborg.remoteexplorer.data.ShareDataSource
import com.bespectacledcyborg.remoteexplorer.data.SourceResolver
import com.bespectacledcyborg.remoteexplorer.data.StoredPendingMoves
import com.bespectacledcyborg.remoteexplorer.data.TOP_BAR_PREFERENCES_NAME
import com.bespectacledcyborg.remoteexplorer.data.TagRepository
import com.bespectacledcyborg.remoteexplorer.data.TopBarLayout
import com.bespectacledcyborg.remoteexplorer.data.db.AppDatabase
import com.bespectacledcyborg.remoteexplorer.data.db.ConnectionType
import com.bespectacledcyborg.remoteexplorer.data.db.CoverShuffle
import com.bespectacledcyborg.remoteexplorer.data.db.FileType
import com.bespectacledcyborg.remoteexplorer.data.db.SettingsEntity
import com.bespectacledcyborg.remoteexplorer.data.db.ThemeMode
import com.bespectacledcyborg.remoteexplorer.data.db.ThumbnailStatus
import com.bespectacledcyborg.remoteexplorer.data.parseFolderList
import com.bespectacledcyborg.remoteexplorer.data.perf.LoadMetrics
import com.bespectacledcyborg.remoteexplorer.data.sourceDetailsOf
import com.bespectacledcyborg.remoteexplorer.data.tags.AliasFileTagSource
import com.bespectacledcyborg.remoteexplorer.data.tags.AnnotationFileTagSource
import com.bespectacledcyborg.remoteexplorer.data.tags.CombinedTagSource
import com.bespectacledcyborg.remoteexplorer.data.tags.IndexFileTagSource
import com.bespectacledcyborg.remoteexplorer.data.tags.IndexLog
import com.bespectacledcyborg.remoteexplorer.data.tags.IndexLogReader
import com.bespectacledcyborg.remoteexplorer.data.tags.SharesOnlyTagSource
import com.bespectacledcyborg.remoteexplorer.data.tags.SmbTagIndexFiles
import com.bespectacledcyborg.remoteexplorer.data.tags.TagIndexReader
import com.bespectacledcyborg.remoteexplorer.data.tags.TagScans
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.PairedThumbnailStatuses
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailSources
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailStatusStore
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailStore
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailVolumes
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackListener
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackSessions
import com.bespectacledcyborg.remoteexplorer.data.views.ServedOpens
import com.bespectacledcyborg.remoteexplorer.data.views.ViewRecorder
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.SettingsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

interface AppPlatform {
    val shares: ShareDataSource
    val localRoots: LocalRootDataSource
    val playback: PlaybackListener
    val thumbnailVolumes: ThumbnailVolumes

    fun preferences(name: String): KeyValueStore

    fun thumbnailStore(volumeId: suspend () -> String?): ThumbnailStore

    fun thumbnailSources(files: FileDataSource): ThumbnailSources

    fun mediaDuration(files: FileDataSource): suspend (FileIdentity) -> Long?

    fun tagScans(
        tags: TagRepository,
        files: FileRepository,
        settings: SettingsRepository,
    ): TagScans

    fun applyThemeMode(mode: ThemeMode)
}

class AppGraph(
    private val platform: AppPlatform,
    private val db: AppDatabase,
    private val dispatcher: CoroutineDispatcher,
    private val metrics: LoadMetrics,
) {
    suspend fun storedSettings(): SettingsEntity {
        val settingsDao = db.settingsDao()
        return settingsDao.getSettingsOnce() ?: SettingsEntity().also { settingsDao.insert(it) }
    }

    fun settingsViewModel() = SettingsViewModel(
        SettingsRepository(db.settingsDao()),
        TopBarLayout(platform.preferences(TOP_BAR_PREFERENCES_NAME)),
        platform.thumbnailVolumes,
        platform::applyThemeMode,
    )

    fun explorerViewModel(): ExplorerViewModel {
        val sambaFileDataSource = platform.shares
        val localFileDataSource = platform.localRoots
        val fileDataSource = RoutingFileDataSource(
            smb = sambaFileDataSource,
            local = localFileDataSource,
        )
        val localDatabaseDataSource = LocalDatabaseDataSource(
            db.localDatabaseDao(),
            dispatcher
        )
        val pairingRepository = PairingRepository(db.pairingDao())
        val settingsDao = db.settingsDao()
        val coverPreferences = CoverPreferences(
            choices = db.folderCoverChoiceDao(),
            shuffleSetting = { settingsDao.getSettingsOnce()?.coverShuffle ?: CoverShuffle.MARKED },
            firstPageFolders = { parseFolderList(settingsDao.getSettingsOnce()?.firstPageFolders.orEmpty()) },
            pairings = pairingRepository::current,
            directoryTags = { id, path ->
                withContext(dispatcher) { db.localDatabaseDao().getDirectoryTags(id, path) }
            },
            aliasCanonicals = { id, tags ->
                withContext(dispatcher) { db.localDatabaseDao().getAliasCanonicals(id, tags) }
            },
            hasSubfolders = { id, path ->
                HiddenFiles.visible(
                    localDatabaseDataSource.getFiles(id, path).filter { it.type == FileType.FOLDER },
                    pairingRepository.current()::canonicalize,
                ).isNotEmpty()
            },
        )
        val connectionDao = db.connectionDao()
        val connectionOpener = ConnectionOpener(
            files = fileDataSource,
            lookUp = connectionDao::getConnection,
            open = { connection ->
                withContext(dispatcher) { fileDataSource.connect(sourceDetailsOf(connection)) }
            },
        )
        val fileRepository = FileRepository(
            fileDataSource,
            localDatabaseDataSource,
            dispatcher,
            metrics = metrics,
            sourceKind = fileDataSource::sourceKind,
            keepsFirstPage = coverPreferences::keepsFirstPage,
            canonicalize = { id, path -> pairingRepository.current().canonicalize(id, path) },
            ensureOpen = connectionOpener::ensureOpen,
            pendingMoves = StoredPendingMoves(db.pathMoveDao()),
        )
        val tagIndexFiles = SmbTagIndexFiles(sambaFileDataSource)
        val tagRepository = TagRepository(
            localDatabaseDataSource,
            {
                SharesOnlyTagSource(
                    CombinedTagSource(
                        listOf(
                            IndexFileTagSource(
                                TagIndexReader(tagIndexFiles), localDatabaseDataSource
                            ),
                            AliasFileTagSource(tagIndexFiles, localDatabaseDataSource),
                            AnnotationFileTagSource(
                                IndexLogReader(tagIndexFiles, IndexLog.ANNOTATIONS),
                                db.annotationDao(),
                                dispatcher,
                            ),
                        )
                    ),
                    isLocal = { id ->
                        connectionDao.getConnectionType(id) == ConnectionType.LOCAL
                    },
                )
            },
        )
        val connectionDataSource = ConnectionDataSource(
            connectionDao
        )
        val connectionRepository = ConnectionRepository(
            connectionDataSource,
        )
        val settingsRepository = SettingsRepository(db.settingsDao())

        val tagScans = platform.tagScans(tagRepository, fileRepository, settingsRepository)
        val thumbnailStore = platform.thumbnailStore {
            settingsRepository.getSettingsOnce()?.thumbnailCacheVolume
        }

        val listingStatuses = object : ThumbnailStatusStore {
            override suspend fun statusOf(connectionId: Int, path: String) =
                fileRepository.getFileThumbnailStatus(connectionId, path)

            override suspend fun record(
                connectionId: Int,
                path: String,
                status: ThumbnailStatus,
            ) = fileRepository.updateFileThumbnailStatus(connectionId, path, status)
        }

        val thumbnailStatuses = PairedThumbnailStatuses(listingStatuses, pairingRepository::current)

        val viewRecorder = ViewRecorder(db.fileViewDao(), settingsRepository::getSettingsOnce)
        val playbackSessions = PlaybackSessions(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            durationOf = platform.mediaDuration(fileDataSource),
            credit = viewRecorder::recordWatched,
        ).also { it.start() }

        val serverRepository = ServerRepository(
            fileDataSource,
            dispatcher,
            thumbnailStore,
            platform.thumbnailSources(fileDataSource),
            thumbnailStatuses,
            canonicalize = { id, path -> pairingRepository.current().canonicalize(id, path) },
            resolver = SourceResolver(
                fileDataSource,
                pairingRepository::current,
                connectionOpener::ensureOpen,
            ),
            playback = PlaybackListener { canonical, served, first, last, totalLength ->
                playbackSessions.onServed(canonical, served, first, last, totalLength)
                platform.playback.onServed(canonical, served, first, last, totalLength)
            },
            opens = ServedOpens(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                record = viewRecorder::recordOpen,
            ),
            metrics = metrics,
            sourceKind = fileDataSource::sourceKind,
            token = LoopbackToken(platform.preferences(LOOPBACK_PREFERENCES_NAME)),
        )

        val lastLocation = LastLocation(platform.preferences(LAST_LOCATION_PREFERENCES_NAME))
        val fileOperations = FileOperations(
            local = localFileDataSource,
            share = sambaFileDataSource,
            isLocalRoot = { id -> connectionDao.getConnectionType(id) == ConnectionType.LOCAL },
            ensureOpen = connectionOpener::ensureOpen,
            pairings = pairingRepository::current,
            listedNames = { id, path ->
                withContext(dispatcher) {
                    localDatabaseDataSource.getFiles(id, path).map { it.filename }
                }
            },
            paths = db.pathMoveDao(),
            thumbnails = thumbnailStore,
        )
        val entrySides = EntrySides(
            local = localFileDataSource,
            isLocalRoot = { id -> connectionDao.getConnectionType(id) == ConnectionType.LOCAL },
            pairings = pairingRepository::current,
            shareNamesLastListed = fileRepository::shareNamesLastListed,
        )

        return ExplorerViewModel(
            fileRepository,
            serverRepository,
            connectionRepository,
            tagRepository,
            settingsRepository,
            tagScans,
            pairingRepository,
            viewRecorder,
            CaptionRepository(db.annotationDao(), db.localDatabaseDao(), dispatcher),
            coverPreferences,
            FolderSortRepository(db.folderSortDao()),
            fileOperations,
            entrySides,
            lastLocation,
            GroupModes(platform.preferences(GROUP_MODES_PREFERENCES_NAME)),
            TopBarLayout(platform.preferences(TOP_BAR_PREFERENCES_NAME)),
            metrics,
            fileDataSource::sourceKind,
        )
    }
}
