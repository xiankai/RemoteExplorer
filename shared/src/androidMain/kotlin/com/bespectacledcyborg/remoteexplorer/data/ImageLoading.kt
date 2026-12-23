package com.bespectacledcyborg.remoteexplorer.data

import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.Sketch
import com.github.panpf.sketch.cache.DiskCache
import com.github.panpf.sketch.fetch.supportKtorHttpUri
import com.github.panpf.sketch.http.KtorStack
import com.github.panpf.sketch.util.KtorHttpComponentProvider

fun registerImageLoader(cacheGigabytes: Int) = SingletonSketch.setSafe { context ->
    Sketch.Builder(context).apply {
        addIgnoredComponentProvider(KtorHttpComponentProvider::class)
        addComponents { supportKtorHttpUri(KtorStack(imageHttpClient())) }
        downloadCacheOptions(DiskCache.Options(maxSize = cacheGigabytes * 1024L * 1024 * 1024))
    }.build()
}
