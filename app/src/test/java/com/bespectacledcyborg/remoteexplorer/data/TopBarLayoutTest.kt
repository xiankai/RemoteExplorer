package com.bespectacledcyborg.remoteexplorer.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TopBarLayoutTest {
    private lateinit var preferences: android.content.SharedPreferences

    @Before
    fun setUp() {
        preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("top_bar_layout_test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
    }

    @Test
    fun `nothing chosen is the grid`() {
        assertEquals(ViewType.GRID, TopBarLayout(preferences).viewType.value)
    }

    @Test
    fun `the chosen layout survives a restart`() {
        TopBarLayout(preferences).setViewType(ViewType.LIST)

        assertEquals(ViewType.LIST, TopBarLayout(preferences).viewType.value)
    }

    @Test
    fun `a layout chosen on one screen reaches another holding its own handle`() {
        val explorer = TopBarLayout(preferences)
        val tags = TopBarLayout(preferences)

        tags.setViewType(ViewType.LIST)

        assertEquals(ViewType.LIST, explorer.viewType.value)
    }
}
