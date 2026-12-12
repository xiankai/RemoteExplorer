package com.bespectacledcyborg.remoteexplorer.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFERENCES_NAME = "top_bar_layout"
private const val VIEW_TYPE_KEY = "view_type"

enum class ViewType {
    GRID,
    LIST;

    fun toggled(): ViewType = if (this == GRID) LIST else GRID
}

class TopBarLayout(private val preferences: SharedPreferences) {
    private val _viewType = MutableStateFlow(storedViewType())
    val viewType: StateFlow<ViewType> = _viewType.asStateFlow()

    private val onStoredChange = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _viewType.value = storedViewType()
    }

    init {
        preferences.registerOnSharedPreferenceChangeListener(onStoredChange)
    }

    fun setViewType(viewType: ViewType) {
        preferences.edit().putString(VIEW_TYPE_KEY, viewType.name).apply()
        _viewType.value = viewType
    }

    private fun storedViewType(): ViewType {
        val stored = preferences.getString(VIEW_TYPE_KEY, null)
        return ViewType.entries.firstOrNull { it.name == stored } ?: ViewType.GRID
    }

    companion object {
        fun of(context: Context) =
            TopBarLayout(context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE))
    }
}
