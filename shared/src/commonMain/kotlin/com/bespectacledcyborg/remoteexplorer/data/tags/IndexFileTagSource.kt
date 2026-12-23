package com.bespectacledcyborg.remoteexplorer.data.tags

import com.bespectacledcyborg.remoteexplorer.utils.parentOf
import com.bespectacledcyborg.remoteexplorer.utils.fileNameOf
import LocalDatabaseDataSource
import com.bespectacledcyborg.remoteexplorer.utils.Log
import com.bespectacledcyborg.remoteexplorer.data.db.DirectoryTagUpdate
import com.bespectacledcyborg.remoteexplorer.data.db.FileTagUpdate

/**
 * Fills the tag index from the rolled-up log gallery-dl writes to the share.
 *
 * One transfer that covers the whole share, browsed or not.
 *
 * A share with no index reports zero and says nothing. This is one library's convention, not
 * something shares are expected to have.
 */
class IndexFileTagSource(
    private val reader: TagIndexReader,
    private val localDatabaseDataSource: LocalDatabaseDataSource,
) : TagSource {

    /**
     * Pulls whatever the index has that this connection has not seen.
     *
     * [limit] is not honoured, and cannot usefully be: the unit of resumption is a byte
     * offset into the log, so stopping part way would leave nothing meaningful to record and
     * the next pass would start from the same place regardless. There is also little to
     * chop up — the whole log is under a megabyte for a library of well over a thousand
     * galleries, and after the first pull a pass reads only what was appended since.
     *
     * [reindexAll] discards the stored offset and takes everything again.
     *
     * The count it reports can exceed [limit] for the same reason, which is why "is there
     * more" is a separate answer rather than inferred from it.
     */
    override suspend fun index(
        connectionId: Int,
        reindexAll: Boolean,
        limit: Int,
    ): TagIndexProgress {
        val state = if (reindexAll) {
            null
        } else {
            localDatabaseDataSource.getTagIndexIngest(connectionId)?.let {
                TagIngestState(it.generation, it.bytesRead)
            }
        }

        val plan = reader.plan(connectionId, state)
        if (plan is TagIndexPlan.NothingToDo) return TagIndexProgress.NOTHING

        val directories = mutableListOf<DirectoryTagUpdate>()
        val files = mutableListOf<FileTagUpdate>()

        // Collected and then applied in one transaction rather than written as they arrive.
        // The stored offset has to land with the rows it describes: a pass that wrote half
        // its records and then the offset would leave the next one resuming from a point it
        // never actually reached, and the gap would never be noticed. The whole log is small
        // enough that holding a pass in memory costs nothing worth the alternative.
        val carried = reader.read(connectionId, plan) { record ->
            when (record.scope) {
                TagScope.DIRECTORY -> directories += DirectoryTagUpdate(
                    parentPath = record.path,
                    tags = record.tags,
                    deleted = record.deleted,
                    annotations = record.annotations,
                    addedAt = record.addedAt,
                    url = record.url,
                    original = record.original,
                    fileUrls = record.fileUrls,
                )

                TagScope.FILE -> fileUpdate(record)?.let { files += it }
            }
        }

        val meta = carried.metaOrNull() ?: return TagIndexProgress.NOTHING

        // The plan that was carried out, not the one asked for: a resume the reader found to
        // be misaligned comes back as a full pull, and a full pull replaces rather than adds.
        val replace = carried is TagIndexPlan.FullPull
        if (plan is TagIndexPlan.Resume && replace) {
            Log.w(TAG, "Resume for $connectionId became a full pull; replacing its tags")
        }

        localDatabaseDataSource.applyTagIndex(
            connectionId = connectionId,
            replace = replace,
            directories = directories,
            files = files,
            generation = meta.generation,
            bytesRead = meta.bytes,
        )

        val applied = directories.size + files.size
        Log.i(TAG, "Applied $applied records for connection $connectionId")
        // Never "more": a pass consumes everything the meta described, so another one would
        // resume from the offset just stored and find nothing.
        return TagIndexProgress(applied, mayHaveMore = false)
    }

    private fun fileUpdate(record: TagIndexRecord): FileTagUpdate? {
        val parent = parentOf(record.path)
        if (parent == null) {
            // A file-scoped record at the share root has no directory to key on. Nothing in
            // the real index looks like this, and inventing a parent would attach its tags
            // to a path that does not exist.
            Log.w(TAG, "File record with no directory: ${record.path}")
            return null
        }
        return FileTagUpdate(parent, fileNameOf(record.path).orEmpty(), record.tags, record.deleted)
    }

    private companion object {
        const val TAG = "IndexFileTagSource"
    }
}

/** The meta a plan carried, if it had one — [TagIndexPlan.NothingToDo] does not. */
private fun TagIndexPlan.metaOrNull(): TagIndexMeta? = when (this) {
    is TagIndexPlan.FullPull -> meta
    is TagIndexPlan.Resume -> meta
    is TagIndexPlan.NothingToDo -> null
}
