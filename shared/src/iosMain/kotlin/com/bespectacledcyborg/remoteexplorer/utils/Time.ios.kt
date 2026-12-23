package com.bespectacledcyborg.remoteexplorer.utils

import platform.Foundation.NSProcessInfo

private const val MILLIS_PER_SECOND = 1000

actual fun elapsedRealtimeMillis(): Long =
    (NSProcessInfo.processInfo.systemUptime * MILLIS_PER_SECOND).toLong()
