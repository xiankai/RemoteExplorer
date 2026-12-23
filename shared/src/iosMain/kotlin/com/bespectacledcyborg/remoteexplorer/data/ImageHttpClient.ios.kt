package com.bespectacledcyborg.remoteexplorer.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

private const val RENDER_WAIT_SECONDS = 60.0

internal actual fun imageHttpClient(): HttpClient = HttpClient(Darwin) {
    engine {
        configureSession {
            HTTPMaximumConnectionsPerHost = IMAGE_REQUEST_SLOTS.toLong()
            timeoutIntervalForRequest = RENDER_WAIT_SECONDS
            URLCache = null
        }
    }
}
