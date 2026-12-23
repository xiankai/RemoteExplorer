package com.bespectacledcyborg.remoteexplorer.utils

import java.util.concurrent.ConcurrentHashMap

private class HashedConcurrentMap<K : Any, V : Any>(
    private val map: ConcurrentHashMap<K, V>,
) : ConcurrentMap<K, V>, MutableMap<K, V> by map {
    override fun addIfAbsent(key: K, value: V): V? = map.putIfAbsent(key, value)

    override fun removeExactly(key: K, value: V): Boolean = map.remove(key, value)

    override fun recompute(key: K, next: (V?) -> V): V = map.compute(key) { _, current -> next(current) }!!
}

actual fun <K : Any, V : Any> concurrentMapOf(): ConcurrentMap<K, V> = HashedConcurrentMap(ConcurrentHashMap())

actual fun <T : Any> concurrentSetOf(): MutableSet<T> = ConcurrentHashMap.newKeySet()
