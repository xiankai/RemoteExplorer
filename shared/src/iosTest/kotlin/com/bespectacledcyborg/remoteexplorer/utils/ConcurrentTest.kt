package com.bespectacledcyborg.remoteexplorer.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConcurrentTest {
    @Test
    fun addIfAbsentKeepsTheFirstValue() {
        val map = concurrentMapOf<String, Int>()
        assertNull(map.addIfAbsent("a", 1))
        assertEquals(1, map.addIfAbsent("a", 2))
        assertEquals(1, map["a"])
    }

    @Test
    fun removeExactlyNeedsTheHeldValue() {
        val map = concurrentMapOf<String, Int>().apply { put("a", 1) }
        assertFalse(map.removeExactly("a", 2))
        assertTrue(map.removeExactly("a", 1))
        assertTrue(map.isEmpty())
    }

    @Test
    fun aMapCanBeChangedWhileItIsWalked() {
        val map = concurrentMapOf<String, Int>().apply { putAll(mapOf("a" to 1, "b" to 2)) }
        for ((key, _) in map) map.remove(key)
        assertEquals(0, map.size)
    }

    @Test
    fun removeAllDropsOnlyWhatMatches() {
        val set = concurrentSetOf<Int>().apply { addAll(1..4) }
        set.removeAll { it % 2 == 0 }
        assertEquals(setOf(1, 3), set.toSet())
    }
}
