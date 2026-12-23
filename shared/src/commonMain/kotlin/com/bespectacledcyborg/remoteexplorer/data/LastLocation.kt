package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.data.db.Connection
import com.bespectacledcyborg.remoteexplorer.data.db.movedPath

internal const val LAST_LOCATION_PREFERENCES_NAME = "last_location"
private const val CONNECTION_ID_KEY = "connectionId"
private const val PATH_KEY = "path"

data class Location(val connection: Connection, val path: String) {
    val folderStack: List<String>
        get() = listOf("") + path.split('/')
            .filter { it.isNotEmpty() }
            .runningReduce { parent, name -> "$parent/$name" }
}

class LastLocation(private val preferences: KeyValueStore) {
    fun remember(connectionId: Int, path: String) {
        if (isPseudoFolder(path)) return
        preferences.edit {
            put(CONNECTION_ID_KEY, connectionId)
            put(PATH_KEY, path)
        }
    }

    fun follow(connectionId: Int, from: String, to: String) {
        if (storedConnectionId() != connectionId) return
        val stored = preferences.getString(PATH_KEY) ?: return
        val moved = movedPath(stored, from, to) ?: return
        preferences.edit { put(PATH_KEY, moved) }
    }

    fun forget() {
        preferences.edit { clear() }
    }

    fun forget(connectionId: Int) {
        if (storedConnectionId() == connectionId) forget()
    }

    fun resolve(connections: List<Connection>): Location? {
        val connectionId = storedConnectionId() ?: return null
        val connection = connections.firstOrNull { it.id == connectionId }
        if (connection == null) {
            forget()
            return null
        }
        return Location(connection, preferences.getString(PATH_KEY).orEmpty())
    }

    private fun storedConnectionId(): Int? = preferences.getInt(CONNECTION_ID_KEY)
}
