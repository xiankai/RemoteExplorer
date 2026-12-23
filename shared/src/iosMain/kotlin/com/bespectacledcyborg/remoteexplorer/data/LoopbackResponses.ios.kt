package com.bespectacledcyborg.remoteexplorer.data

import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondBytesWriter
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.SYSTEM

internal actual suspend fun serveLoopback(port: Int, module: Application.() -> Unit) {
    embeddedServer(CIO, port, host = "127.0.0.1", module = module).startSuspend(wait = true)
}

internal actual suspend fun ApplicationCall.respondChunks(
    contentType: ContentType?,
    contentLength: Long?,
    body: suspend ChunkWriter.() -> Unit,
) = respondBytesWriter(contentType, contentLength = contentLength) {
    withContext(Dispatchers.IO) {
        ChunkWriter { bytes, length ->
            writeFully(bytes, 0, length)
            flush()
        }.body()
    }
}

internal actual suspend fun ApplicationCall.respondThumbnail(file: Path) =
    respondBytes(ContentType.Image.JPEG) { FileSystem.SYSTEM.read(file) { readByteArray() } }
