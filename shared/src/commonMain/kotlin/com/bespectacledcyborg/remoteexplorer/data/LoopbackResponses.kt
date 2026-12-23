package com.bespectacledcyborg.remoteexplorer.data

import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import okio.Path

fun interface ChunkWriter {
    suspend fun write(bytes: ByteArray, length: Int)
}

internal expect suspend fun serveLoopback(port: Int, module: Application.() -> Unit)

internal expect suspend fun ApplicationCall.respondChunks(
    contentType: ContentType? = null,
    contentLength: Long? = null,
    body: suspend ChunkWriter.() -> Unit,
)

internal expect suspend fun ApplicationCall.respondThumbnail(file: Path)
