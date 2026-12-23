package com.bespectacledcyborg.remoteexplorer.utils

import android.os.SystemClock

actual fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()
