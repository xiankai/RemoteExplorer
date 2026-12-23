package com.bespectacledcyborg.remoteexplorer.data

interface KeyValueStore {
    fun getString(key: String): String?

    fun getInt(key: String): Int?

    fun edit(durably: Boolean = false, change: Editor.() -> Unit)

    fun onChange(listener: () -> Unit)

    interface Editor {
        fun put(key: String, value: String)

        fun put(key: String, value: Int)

        fun remove(key: String)

        fun clear()
    }
}
