package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

private class LockedMap<K : Any, V : Any> : AbstractMutableMap<K, V>(), ConcurrentMap<K, V> {
    private val lock = SynchronizedObject()
    private val held = HashMap<K, V>()

    override val size: Int get() = synchronized(lock) { held.size }

    override fun containsKey(key: K): Boolean = synchronized(lock) { held.containsKey(key) }

    override fun get(key: K): V? = synchronized(lock) { held[key] }

    override fun put(key: K, value: V): V? = synchronized(lock) { held.put(key, value) }

    override fun remove(key: K): V? = synchronized(lock) { held.remove(key) }

    override fun clear() = synchronized(lock) { held.clear() }

    override fun addIfAbsent(key: K, value: V): V? = synchronized(lock) {
        held[key].also { if (it == null) held[key] = value }
    }

    override fun removeExactly(key: K, value: V): Boolean = synchronized(lock) {
        (held[key] == value).also { if (it) held.remove(key) }
    }

    override fun recompute(key: K, next: (V?) -> V): V = synchronized(lock) {
        next(held[key]).also { held[key] = it }
    }

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> =
        object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
            override val size: Int get() = this@LockedMap.size

            override fun add(element: MutableMap.MutableEntry<K, V>): Boolean =
                put(element.key, element.value) != element.value

            override fun iterator(): MutableIterator<MutableMap.MutableEntry<K, V>> =
                SnapshotIterator(snapshot()) { this@LockedMap.remove(it.key) }
        }

    private fun snapshot(): List<MutableMap.MutableEntry<K, V>> = synchronized(lock) {
        held.map { (key, value) -> SnapshotEntry(key, value) }
    }

    private inner class SnapshotEntry(override val key: K, override val value: V) : MutableMap.MutableEntry<K, V> {
        override fun setValue(newValue: V): V = put(key, newValue) ?: value
    }
}

private class LockedSet<T : Any> : AbstractMutableSet<T>() {
    private val lock = SynchronizedObject()
    private val values = HashSet<T>()

    override val size: Int get() = synchronized(lock) { values.size }

    override fun contains(element: T): Boolean = synchronized(lock) { element in values }

    override fun add(element: T): Boolean = synchronized(lock) { values.add(element) }

    override fun remove(element: T): Boolean = synchronized(lock) { values.remove(element) }

    override fun iterator(): MutableIterator<T> = SnapshotIterator(synchronized(lock) { values.toList() }) { remove(it) }
}

private class SnapshotIterator<T>(
    items: List<T>,
    private val removeItem: (T) -> Unit,
) : MutableIterator<T> {
    private val remaining = items.iterator()
    private var last: T? = null

    override fun hasNext(): Boolean = remaining.hasNext()

    override fun next(): T = remaining.next().also { last = it }

    override fun remove() {
        removeItem(checkNotNull(last))
    }
}

actual fun <K : Any, V : Any> concurrentMapOf(): ConcurrentMap<K, V> = LockedMap()

actual fun <T : Any> concurrentSetOf(): MutableSet<T> = LockedSet()
