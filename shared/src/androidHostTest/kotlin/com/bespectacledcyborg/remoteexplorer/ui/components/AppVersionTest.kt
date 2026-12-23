package com.bespectacledcyborg.remoteexplorer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionTest {
    @Test
    fun `a release build shows the version and commit only`() {
        assertEquals(
            "2026-10-13 07:30:00 · 30c5f69",
            AppVersion("2026-10-13 07:30:00", "30c5f69", "release").label,
        )
    }

    @Test
    fun `any other build type is named after the commit`() {
        assertEquals(
            "2026-10-13 07:30:00 · 30c5f69 · releaseDebug",
            AppVersion("2026-10-13 07:30:00", "30c5f69", "releaseDebug").label,
        )
    }
}
