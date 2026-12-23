package com.bespectacledcyborg.remoteexplorer.data

object NoLocalRoots : LocalRootDataSource {
    private fun refuse(): Nothing = throw AllFilesAccessMissing()

    override fun connect(details: SourceDetails) = refuse()

    override fun listFiles(connectionId: ConnectionId, currentPath: String, filter: String): List<File> = refuse()

    override fun openFile(connectionId: ConnectionId, path: String): SourceFile = refuse()

    override fun exists(connectionId: ConnectionId, path: String): Boolean = false

    override fun isFolder(connectionId: ConnectionId, path: String): Boolean = false

    override fun namesIn(connectionId: ConnectionId, folder: String): List<String> = emptyList()

    override fun createFolder(connectionId: ConnectionId, path: String) = refuse()

    override fun move(connectionId: ConnectionId, from: String, to: String) = refuse()

    override fun filesUnder(connectionId: ConnectionId, path: String, cap: Int): List<String> = emptyList()

    override fun measure(connectionId: ConnectionId, path: String, fileCap: Int): EntrySize = refuse()

    override fun isSyncthingFolder(connectionId: ConnectionId, folder: String): Boolean = false

    override fun holdsSyncthingFolder(connectionId: ConnectionId, folder: String, folderCap: Int): Boolean = false
}
