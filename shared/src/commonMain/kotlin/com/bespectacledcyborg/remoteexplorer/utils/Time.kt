package com.bespectacledcyborg.remoteexplorer.utils

import kotlin.time.Clock
import kotlin.time.Instant

fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

fun nowInstant(): Instant = Instant.fromEpochMilliseconds(currentTimeMillis())

expect fun elapsedRealtimeMillis(): Long
