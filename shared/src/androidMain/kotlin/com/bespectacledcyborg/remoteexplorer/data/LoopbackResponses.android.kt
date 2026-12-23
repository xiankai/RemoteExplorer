package com.bespectacledcyborg.remoteexplorer.data

import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.engine.embeddedServer
import io.ktor.server.jetty.jakarta.Jetty
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondOutputStream
import okio.Path

internal actual suspend fun serveLoopback(port: Int, module: Application.() -> Unit) {
    embeddedServer(Jetty, port, host = "127.0.0.1", module = module).start(wait = true)
}

internal actual suspend fun ApplicationCall.respondChunks(
    contentType: ContentType?,
    contentLength: Long?,
    body: suspend ChunkWriter.() -> Unit,
) = respondOutputStream(contentType, contentLength = contentLength) {
    ChunkWriter { bytes, length -> write(bytes, 0, length) }.body()
}

internal actual suspend fun ApplicationCall.respondThumbnail(file: Path) = respondFile(file.toFile())
