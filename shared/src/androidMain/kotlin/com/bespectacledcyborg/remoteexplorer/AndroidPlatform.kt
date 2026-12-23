package com.bespectacledcyborg.remoteexplorer

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.bespectacledcyborg.remoteexplorer.data.FileDataSource
import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import com.bespectacledcyborg.remoteexplorer.data.FileRepository
import com.bespectacledcyborg.remoteexplorer.data.KeyValueStore
import com.bespectacledcyborg.remoteexplorer.data.LocalFileDataSource
import com.bespectacledcyborg.remoteexplorer.data.SambaFileDataSource
import com.bespectacledcyborg.remoteexplorer.data.SettingsRepository
import com.bespectacledcyborg.remoteexplorer.data.SharedPreferencesStore
import com.bespectacledcyborg.remoteexplorer.data.TagRepository
import com.bespectacledcyborg.remoteexplorer.data.ThumbnailManager
import com.bespectacledcyborg.remoteexplorer.data.db.ThemeMode
import com.bespectacledcyborg.remoteexplorer.data.tags.TagScans
import com.bespectacledcyborg.remoteexplorer.data.tasks.ScanTagsWorker
import com.bespectacledcyborg.remoteexplorer.data.tasks.ThumbnailGenerationWorker
import com.bespectacledcyborg.remoteexplorer.data.tasks.WorkManagerTagScans
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.AndroidThumbnailVolumes
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.FallbackThumbnailSource
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.LocalImageThumbnailSource
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.LocalVideoThumbnailSource
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.PlatformVideoThumbnailSource
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailSources
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailStore
import com.bespectacledcyborg.remoteexplorer.data.views.MediaDuration
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackListener
import com.bespectacledcyborg.remoteexplorer.data.views.StreamingActivity
import com.bespectacledcyborg.remoteexplorer.ui.components.IconType
import com.bespectacledcyborg.remoteexplorer.ui.theme.applyThemeMode

private const val MAX_SCHEDULED_WORK = 50

private class CustomWorkerFactory(
    private val tagRepository: TagRepository,
    private val fileRepository: FileRepository,
    private val settingsRepository: SettingsRepository,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        ScanTagsWorker::class.java.name ->
            ScanTagsWorker(appContext, workerParameters, tagRepository)

        ThumbnailGenerationWorker::class.java.name ->
            ThumbnailGenerationWorker(appContext, workerParameters, fileRepository, settingsRepository)

        else -> null
    }
}

class AndroidPlatform(private val context: Context) : AppPlatform {
    override val shares = SambaFileDataSource()
    override val localRoots = LocalFileDataSource()
    override val playback: PlaybackListener get() = StreamingActivity.shared
    override val thumbnailVolumes = AndroidThumbnailVolumes(context)

    override fun preferences(name: String): KeyValueStore = SharedPreferencesStore.named(context, name)

    override fun thumbnailStore(volumeId: suspend () -> String?): ThumbnailStore =
        ThumbnailManager(context, volumeId)

    override fun thumbnailSources(files: FileDataSource): ThumbnailSources {
        val ffmpegVideoThumbnails = LocalVideoThumbnailSource(files)
        val platformVideoThumbnails = PlatformVideoThumbnailSource(files)
        val videoThumbnails = FallbackThumbnailSource(
            listOf(platformVideoThumbnails, ffmpegVideoThumbnails)
        )
        val imageThumbnails = LocalImageThumbnailSource(files)
        return ThumbnailSources { type, variant ->
            when (type) {
                IconType.VIDEO -> when (variant) {
                    "platform" -> platformVideoThumbnails
                    "ffmpeg" -> ffmpegVideoThumbnails
                    else -> videoThumbnails
                }

                IconType.IMAGE -> imageThumbnails
                else -> null
            }
        }
    }

    override fun mediaDuration(files: FileDataSource): suspend (FileIdentity) -> Long? =
        MediaDuration(files).let { duration -> { served -> duration.of(served) } }

    override fun tagScans(
        tags: TagRepository,
        files: FileRepository,
        settings: SettingsRepository,
    ): TagScans {
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(
                context,
                Configuration.Builder()
                    .setWorkerFactory(CustomWorkerFactory(tags, files, settings))
                    .setMaxSchedulerLimit(MAX_SCHEDULED_WORK)
                    .build(),
            )
        }
        return WorkManagerTagScans(context)
    }

    override fun applyThemeMode(mode: ThemeMode) = applyThemeMode(context, mode)
}
