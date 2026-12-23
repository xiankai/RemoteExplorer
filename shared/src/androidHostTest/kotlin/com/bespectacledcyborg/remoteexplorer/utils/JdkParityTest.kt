package com.bespectacledcyborg.remoteexplorer.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.URLEncoder
import java.nio.file.Paths

class JdkParityTest {
    private val names = listOf(
        "", "a", "beach.jpg", "a b+c%d&e=f#g?.png", "眼鏡 [1] (x)~'!*.webp", "😀-_.*", "tab\tnew\n", "é/ü\\",
    )

    @Test
    fun `form encoding matches URLEncoder`() {
        (names + "lone \uD83D surrogate").forEach { assertEquals(URLEncoder.encode(it, "UTF-8"), formUrlEncoded(it)) }
    }

    @Test
    fun `joining matches Paths`() {
        val parents = listOf("", "Photos", "Photos/", "a//b", "/a/b/", "/")
        for (parent in parents) for (name in names) {
            assertEquals(Paths.get(parent, name).toString(), joinedPath(parent, name))
        }
    }

    @Test
    fun `parent and file name match Paths`() {
        listOf("", "a", "a/b", "a/b/", "a//b", "/", "/a", "/a/b").forEach {
            assertEquals(Paths.get(it).parent?.toString(), parentOf(it))
            assertEquals(Paths.get(it).fileName?.toString(), fileNameOf(it))
        }
    }
}
