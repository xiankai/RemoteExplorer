package com.bespectacledcyborg.remoteexplorer.data

import android.content.Context
import android.content.SharedPreferences

class SharedPreferencesStore(private val preferences: SharedPreferences) : KeyValueStore {
    private val listeners = mutableListOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun getInt(key: String): Int? =
        if (preferences.contains(key)) preferences.getInt(key, 0) else null

    override fun edit(durably: Boolean, change: KeyValueStore.Editor.() -> Unit) {
        val editor = preferences.edit()
        PreferencesEditor(editor).change()
        if (durably) editor.commit() else editor.apply()
    }

    override fun onChange(listener: () -> Unit) {
        val adapter = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> listener() }
        listeners += adapter
        preferences.registerOnSharedPreferenceChangeListener(adapter)
    }

    companion object {
        fun named(context: Context, name: String) =
            SharedPreferencesStore(context.getSharedPreferences(name, Context.MODE_PRIVATE))
    }
}

private class PreferencesEditor(private val editor: SharedPreferences.Editor) : KeyValueStore.Editor {
    override fun put(key: String, value: String) {
        editor.putString(key, value)
    }

    override fun put(key: String, value: Int) {
        editor.putInt(key, value)
    }

    override fun remove(key: String) {
        editor.remove(key)
    }

    override fun clear() {
        editor.clear()
    }
}
