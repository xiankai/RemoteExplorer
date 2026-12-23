package com.bespectacledcyborg.remoteexplorer.data.tasks

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.bespectacledcyborg.remoteexplorer.data.tags.TagScans
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val SCAN_TAGS_WORK = "scanTags"

class WorkManagerTagScans(context: Context) : TagScans {
    private val workManager = WorkManager.getInstance(context)

    override val finished: Flow<Int> =
        workManager.getWorkInfosForUniqueWorkFlow(SCAN_TAGS_WORK)
            .map { infos -> infos.count { it.state.isFinished } }
            .distinctUntilChanged()

    override fun schedule(connectionId: Int, forceRemote: Boolean) {
        val workRequest = OneTimeWorkRequestBuilder<ScanTagsWorker>()
            .setInputData(
                workDataOf(
                    "CONNECTION_ID" to connectionId,
                    "FORCE_REMOTE" to forceRemote,
                )
            )
            .build()
        workManager.enqueueUniqueWork(SCAN_TAGS_WORK, ExistingWorkPolicy.KEEP, workRequest)
    }
}
