package com.bespectacledcyborg.remoteexplorer.data.tags

import okio.Source
import okio.buffer
import okio.source
import java.util.zip.GZIPInputStream

internal actual fun Source.gunzipped(): Source = GZIPInputStream(buffer().inputStream()).source()
