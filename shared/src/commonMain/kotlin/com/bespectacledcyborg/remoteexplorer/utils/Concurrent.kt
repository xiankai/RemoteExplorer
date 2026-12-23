package com.bespectacledcyborg.remoteexplorer.utils

interface ConcurrentMap<K : Any, V : Any> : MutableMap<K, V> {
    fun addIfAbsent(key: K, value: V): V?

    fun removeExactly(key: K, value: V): Boolean

    fun recompute(key: K, next: (V?) -> V): V
}

expect fun <K : Any, V : Any> concurrentMapOf(): ConcurrentMap<K, V>

expect fun <T : Any> concurrentSetOf(): MutableSet<T>
