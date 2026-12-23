package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.data.thumbnails.AvThumbnailSource
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertFalse

class UndecodableVideoTest {
    @Test
    fun anAviIsLeftToThePlaceholderWithoutReadingIt() = runBlocking {
        assertFalse(AvThumbnailSource(NoLocalRoots).render(1, "Videos/old.avi", "/tmp/unused.jpg".toPath()))
    }
}
