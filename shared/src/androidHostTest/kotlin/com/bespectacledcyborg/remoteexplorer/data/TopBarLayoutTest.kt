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
        assertEquals(ViewType.GRID, TopBarLayout(SharedPreferencesStore(preferences)).viewType.value)
    }

    @Test
    fun `the chosen layout survives a restart`() {
        TopBarLayout(SharedPreferencesStore(preferences)).setViewType(ViewType.LIST)

        assertEquals(ViewType.LIST, TopBarLayout(SharedPreferencesStore(preferences)).viewType.value)
    }

    @Test
    fun `a layout chosen on one screen reaches another holding its own handle`() {
        val explorer = TopBarLayout(SharedPreferencesStore(preferences))
        val tags = TopBarLayout(SharedPreferencesStore(preferences))

        tags.setViewType(ViewType.LIST)

        assertEquals(ViewType.LIST, explorer.viewType.value)
    }

    @Test
    fun `nothing stored is the default order`() {
        assertEquals(TopBarAction.entries, TopBarLayout(SharedPreferencesStore(preferences)).order.value)
    }

    @Test
    fun `a rearranged bar survives a restart`() {
        val order = listOf(TopBarAction.FILTER) + TopBarAction.entries.minus(TopBarAction.FILTER)
        TopBarLayout(SharedPreferencesStore(preferences)).setOrder(order)

        assertEquals(order, TopBarLayout(SharedPreferencesStore(preferences)).order.value)
    }

    @Test
    fun `a reset in settings reaches the explorer's handle`() {
        val explorer = TopBarLayout(SharedPreferencesStore(preferences))
        explorer.setOrder(TopBarAction.entries.reversed())

        TopBarLayout(SharedPreferencesStore(preferences)).resetOrder()

        assertEquals(TopBarAction.entries, explorer.order.value)
    }

    @Test
    fun `unknown and repeated stored ids are dropped`() {
        val order = reconcileOrder(listOf("FILTER", "RETIRED", "FILTER") + TopBarAction.entries.map { it.name })

        assertEquals(listOf(TopBarAction.FILTER) + TopBarAction.entries.minus(TopBarAction.FILTER), order)
    }

    @Test
    fun `an action added after the order was stored lands at its default place`() {
        val stored = listOf("FILTER", "SEARCH", "COLUMNS", "SORT", "GROUP", "NEWEST", "TAGS", "SIDE")

        assertEquals(
            listOf(
                TopBarAction.FILTER, TopBarAction.SEARCH, TopBarAction.COLUMNS, TopBarAction.VIEW,
                TopBarAction.SORT, TopBarAction.GROUP, TopBarAction.NEWEST, TopBarAction.TAGS, TopBarAction.SIDE,
            ),
            reconcileOrder(stored),
        )
    }

    @Test
    fun `an action missing from the front goes first`() {
        val stored = TopBarAction.entries.drop(1).reversed().map { it.name }

        assertEquals(TopBarAction.SEARCH, reconcileOrder(stored).first())
    }

    @Test
    fun `moving an item shifts the ones between`() {
        assertEquals(listOf("b", "c", "a", "d"), listOf("a", "b", "c", "d").moved(0, 2))
        assertEquals(listOf("a", "d", "b", "c"), listOf("a", "b", "c", "d").moved(3, 1))
    }
}
