package com.bespectacledcyborg.remoteexplorer.data

import platform.Foundation.NSData

enum class SmbFailureKind { NOT_FOUND, ACCESS_DENIED, ALREADY_EXISTS, OTHER }

class SmbFailure(val kind: SmbFailureKind, val message: String)

class SmbEntry(
    val name: String,
    val isFolder: Boolean,
    val size: Long,
    val modifiedAtMillis: Long,
)

class SmbReply(
    val share: SmbShare? = null,
    val entries: List<SmbEntry>? = null,
    val data: NSData? = null,
    val failure: SmbFailure? = null,
)

class SmbLogin(
    val hostname: String,
    val port: Int,
    val username: String,
    val password: String,
    val domain: String,
    val shareName: String,
)

interface SmbConnector {
    fun connect(login: SmbLogin): SmbReply
}

interface SmbShare {
    fun list(path: String): SmbReply

    fun entry(path: String): SmbReply

    fun read(path: String, offset: Long, length: Int): SmbReply

    fun createFolder(path: String): SmbReply

    fun move(from: String, to: String): SmbReply
}
