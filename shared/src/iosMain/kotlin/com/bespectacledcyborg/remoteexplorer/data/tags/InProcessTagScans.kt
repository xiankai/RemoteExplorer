package com.bespectacledcyborg.remoteexplorer.data.tags

import com.bespectacledcyborg.remoteexplorer.data.TagRepository
import com.bespectacledcyborg.remoteexplorer.utils.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val BATCH_SIZE = 100

class InProcessTagScans(private val tags: TagRepository) : TagScans {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val finishedScans = MutableStateFlow(0)
    private var running: Job? = null

    override val finished: Flow<Int> = finishedScans

    override fun schedule(connectionId: Int, forceRemote: Boolean) {
        if (running?.isActive == true) return
        running = scope.launch {
            try {
                while (tags.scanTags(connectionId, forceRemote, BATCH_SIZE).mayHaveMore) Unit
            } catch (e: Exception) {
                Log.e("InProcessTagScans", "Tag scan failed", e)
            }
            finishedScans.update { it + 1 }
        }
    }
}
