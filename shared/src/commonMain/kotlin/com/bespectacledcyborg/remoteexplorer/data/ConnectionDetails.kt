package com.bespectacledcyborg.remoteexplorer.data

typealias ConnectionId = Int

data class ConnectionDetails(
    override var connectionId: ConnectionId,
    var hostname: String,
    var port: Int,
    var username: String,
    var password: String,
    var domain: String,
    var shareName: String,
) : SourceDetails

interface ShareDataSource : FileDataSource, EntryTree
