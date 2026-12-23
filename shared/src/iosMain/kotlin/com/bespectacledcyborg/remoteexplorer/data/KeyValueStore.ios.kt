package com.bespectacledcyborg.remoteexplorer.data

import platform.Foundation.NSUserDefaults

class UserDefaultsStore(private val name: String) : KeyValueStore {
    private val defaults = NSUserDefaults(suiteName = name)

    override fun getString(key: String): String? = defaults.stringForKey(key)

    override fun getInt(key: String): Int? =
        if (defaults.objectForKey(key) == null) null else defaults.integerForKey(key).toInt()

    override fun edit(durably: Boolean, change: KeyValueStore.Editor.() -> Unit) {
        DefaultsEditor(defaults, name).change()
        listeners.filter { it.first == name }.forEach { (_, listener) -> listener() }
    }

    override fun onChange(listener: () -> Unit) {
        listeners += name to listener
    }

    private companion object {
        val listeners = mutableListOf<Pair<String, () -> Unit>>()
    }
}

private class DefaultsEditor(
    private val defaults: NSUserDefaults,
    private val name: String,
) : KeyValueStore.Editor {
    override fun put(key: String, value: String) = defaults.setObject(value, key)

    override fun put(key: String, value: Int) = defaults.setInteger(value.toLong(), key)

    override fun remove(key: String) = defaults.removeObjectForKey(key)

    override fun clear() = defaults.removePersistentDomainForName(name)
}
