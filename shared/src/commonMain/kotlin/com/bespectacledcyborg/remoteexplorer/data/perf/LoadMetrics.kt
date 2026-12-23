package com.bespectacledcyborg.remoteexplorer.data.perf


enum class LoadMetric(val key: String) {
    FOLDER_FIRST_PAINT("folder.first_paint"),
    FOLDER_SETTLED("folder.settled"),
    FOLDER_LISTING("folder.listing"),
    FOLDER_COVER("folder.cover"),
    THUMBNAIL_REQUEST("thumbnail.request"),
    THUMBNAIL_QUEUE_WAIT("thumbnail.queue_wait"),
    THUMBNAIL_RENDER("thumbnail.render"),
    TILE_LOAD("tile.load"),
}

interface LoadMetrics {
    fun record(metric: LoadMetric, millis: Long, attributes: Map<String, String> = emptyMap())

    fun folderOpened(attributes: Map<String, String>)

    suspend fun <T> traced(operation: String, description: String, block: suspend () -> T): T

    companion object {
        val NONE = object : LoadMetrics {
            override fun record(metric: LoadMetric, millis: Long, attributes: Map<String, String>) = Unit
            override fun folderOpened(attributes: Map<String, String>) = Unit
            override suspend fun <T> traced(
                operation: String,
                description: String,
                block: suspend () -> T,
            ): T = block()
        }
    }
}
