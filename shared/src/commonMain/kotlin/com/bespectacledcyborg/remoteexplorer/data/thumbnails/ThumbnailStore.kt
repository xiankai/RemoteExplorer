package com.bespectacledcyborg.remoteexplorer.data.thumbnails

import com.bespectacledcyborg.remoteexplorer.data.ThumbnailMover
import okio.Path

interface ThumbnailStore : ThumbnailMover {
    suspend fun cached(connectionId: Int, path: String): Path?

    suspend fun renderInto(connectionId: Int, path: String, render: suspend (Path) -> Boolean): Path?

    suspend fun renderUncached(render: suspend (Path) -> Boolean): Path?

    fun discard(file: Path)
}
