package com.bespectacledcyborg.remoteexplorer.data.tags

import okio.GzipSource
import okio.Source

internal actual fun Source.gunzipped(): Source = GzipSource(this)
