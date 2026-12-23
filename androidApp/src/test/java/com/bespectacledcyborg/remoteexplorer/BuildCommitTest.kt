package com.bespectacledcyborg.remoteexplorer

import org.junit.Assert.assertTrue
import org.junit.Test

class BuildCommitTest {
    @Test
    fun `the build carries the commit it was built from`() {
        assertTrue(BuildConfig.COMMIT_SHA.matches(Regex("[0-9a-f]{7,}")))
    }
}
