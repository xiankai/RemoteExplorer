package com.bespectacledcyborg.remoteexplorer.data

import LocalDatabaseDataSource
import com.bespectacledcyborg.remoteexplorer.data.db.FOLDER_ITSELF
import com.bespectacledcyborg.remoteexplorer.data.db.LocalTagWithMetadata
import com.bespectacledcyborg.remoteexplorer.data.tags.TagIndexProgress
import com.bespectacledcyborg.remoteexplorer.data.tags.TagSources

const val tagPrefix = "Tag: "
const val newestAdditionsPath = "Newest: additions"

fun isPseudoFolder(path: String): Boolean = path.startsWith(tagPrefix) || path == newestAdditionsPath

/**
 * Tags, read from Room and kept up to date by whichever [com.bespectacledcyborg.remoteexplorer.data.tags.TagSource]
 * a connection uses.
 *
 * The read path deliberately does not go through the source: browsing by tag stays instant
 * and works offline no matter what filled the index.
 */
class TagRepository(
    private val localDatabaseDataSource: LocalDatabaseDataSource,
    private val tagSources: TagSources,
) {
    suspend fun scanTags(connectionId: Int, forceRemote: Boolean, limit: Int): TagIndexProgress =
        tagSources.forConnection(connectionId).index(connectionId, forceRemote, limit)

    suspend fun getTags(): List<LocalTagWithMetadata> = localDatabaseDataSource.getTags()

    suspend fun tagsOn(place: FileIdentity, filename: String? = null): List<LocalTagWithMetadata> =
        localDatabaseDataSource.getTagsOn(place.connectionId, place.path, filename)

    suspend fun sourcePagesOf(folder: FileIdentity, filename: String = FOLDER_ITSELF): List<SourcePage> =
        sourcePages(localDatabaseDataSource.getSourceLink(folder.connectionId, folder.path, filename))

    /** Each tag's alias-group siblings, for [TagSearch]. */
    suspend fun getTagSearch(): TagSearch = TagSearch(localDatabaseDataSource.getTagAliasPairs())
}
