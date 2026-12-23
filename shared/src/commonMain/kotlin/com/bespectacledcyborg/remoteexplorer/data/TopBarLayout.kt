package com.bespectacledcyborg.remoteexplorer.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val TOP_BAR_PREFERENCES_NAME = "top_bar_layout"
private const val VIEW_TYPE_KEY = "view_type"
private const val ORDER_KEY = "action_order"

enum class ViewType {
    GRID,
    LIST;

    fun toggled(): ViewType = if (this == GRID) LIST else GRID
}

enum class TopBarAction {
    SEARCH,
    COLUMNS,
    VIEW,
    SORT,
    GROUP,
    NEWEST,
    TAGS,
    SIDE,
    FILTER,
}

fun reconcileOrder(stored: List<String>): List<TopBarAction> {
    val known = stored.mapNotNull { name -> TopBarAction.entries.firstOrNull { it.name == name } }.distinct()
    return TopBarAction.entries.fold(known) { order, action ->
        if (action in order) order
        else {
            val placedBefore = TopBarAction.entries.take(action.ordinal).lastOrNull { it in order }
            val at = placedBefore?.let { order.indexOf(it) + 1 } ?: 0
            order.take(at) + action + order.drop(at)
        }
    }
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from == to) return this
    val item = this[from]
    val without = take(from) + drop(from + 1)
    return without.take(to) + item + without.drop(to)
}

class TopBarLayout(private val preferences: KeyValueStore) {
    private val _viewType = MutableStateFlow(storedViewType())
    val viewType: StateFlow<ViewType> = _viewType.asStateFlow()

    private val _order = MutableStateFlow(storedOrder())
    val order: StateFlow<List<TopBarAction>> = _order.asStateFlow()

    init {
        preferences.onChange {
            _viewType.value = storedViewType()
            _order.value = storedOrder()
        }
    }

    fun setViewType(viewType: ViewType) {
        preferences.edit { put(VIEW_TYPE_KEY, viewType.name) }
        _viewType.value = viewType
    }

    fun setOrder(order: List<TopBarAction>) {
        preferences.edit { put(ORDER_KEY, order.joinToString(",") { it.name }) }
        _order.value = reconcileOrder(order.map { it.name })
    }

    fun resetOrder() {
        preferences.edit { remove(ORDER_KEY) }
        _order.value = TopBarAction.entries
    }

    private fun storedOrder(): List<TopBarAction> =
        reconcileOrder(preferences.getString(ORDER_KEY)?.split(",").orEmpty())

    private fun storedViewType(): ViewType {
        val stored = preferences.getString(VIEW_TYPE_KEY)
        return ViewType.entries.firstOrNull { it.name == stored } ?: ViewType.GRID
    }
}
