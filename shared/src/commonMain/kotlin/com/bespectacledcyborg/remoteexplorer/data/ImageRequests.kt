package com.bespectacledcyborg.remoteexplorer.data

import io.ktor.client.HttpClient

internal const val IMAGE_REQUEST_SLOTS = 24

internal expect fun imageHttpClient(): HttpClient
