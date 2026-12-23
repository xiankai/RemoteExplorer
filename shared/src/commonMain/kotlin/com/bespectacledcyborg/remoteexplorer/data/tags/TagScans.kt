package com.bespectacledcyborg.remoteexplorer.data.tags

import kotlinx.coroutines.flow.Flow

interface TagScans {
    val finished: Flow<Int>

    fun schedule(connectionId: Int, forceRemote: Boolean)
}
