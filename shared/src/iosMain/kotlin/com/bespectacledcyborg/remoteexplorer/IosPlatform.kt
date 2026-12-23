package com.bespectacledcyborg.remoteexplorer

import com.bespectacledcyborg.remoteexplorer.data.BridgedShareDataSource
import com.bespectacledcyborg.remoteexplorer.data.FileDataSource
import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import com.bespectacledcyborg.remoteexplorer.data.FileRepository
import com.bespectacledcyborg.remoteexplorer.data.KeyValueStore
import com.bespectacledcyborg.remoteexplorer.data.NoLocalRoots
import com.bespectacledcyborg.remoteexplorer.data.SettingsRepository
import com.bespectacledcyborg.remoteexplorer.data.SmbConnector
import com.bespectacledcyborg.remoteexplorer.data.TagRepository
import com.bespectacledcyborg.remoteexplorer.data.UserDefaultsStore
import com.bespectacledcyborg.remoteexplorer.data.db.ThemeMode
import com.bespectacledcyborg.remoteexplorer.data.tags.InProcessTagScans
import com.bespectacledcyborg.remoteexplorer.data.tags.TagScans
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.AvThumbnailSource
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.CachesOnly
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.CachesThumbnailStore
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ImageIoThumbnailSource
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailSources
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.ThumbnailStore
import com.bespectacledcyborg.remoteexplorer.data.thumbnails.mediaDurationMillis
import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackListener
import com.bespectacledcyborg.remoteexplorer.ui.components.IconType
import com.bespectacledcyborg.remoteexplorer.ui.platform.appWindows
import platform.UIKit.UIUserInterfaceStyle
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

class IosPlatform(connector: SmbConnector) : AppPlatform {
    override val shares = BridgedShareDataSource(connector)
    override val localRoots = NoLocalRoots
    override val playback = PlaybackListener.NONE
    override val thumbnailVolumes = CachesOnly

    override fun preferences(name: String): KeyValueStore = UserDefaultsStore(name)

    override fun thumbnailStore(volumeId: suspend () -> String?): ThumbnailStore = CachesThumbnailStore()

    override fun thumbnailSources(files: FileDataSource): ThumbnailSources {
        val images = ImageIoThumbnailSource(files)
        val videos = AvThumbnailSource(files)
        return ThumbnailSources { type, _ ->
            when (type) {
                IconType.IMAGE -> images
                IconType.VIDEO -> videos
                else -> null
            }
        }
    }

    override fun mediaDuration(files: FileDataSource): suspend (FileIdentity) -> Long? =
        { served -> mediaDurationMillis(files, served) }

    override fun tagScans(tags: TagRepository, files: FileRepository, settings: SettingsRepository): TagScans =
        InProcessTagScans(tags)

    override fun applyThemeMode(mode: ThemeMode) {
        val style = when (mode) {
            ThemeMode.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            ThemeMode.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
            ThemeMode.SYSTEM -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        }
        dispatch_async(dispatch_get_main_queue()) {
            appWindows().forEach { it.overrideUserInterfaceStyle = style }
        }
    }
}
