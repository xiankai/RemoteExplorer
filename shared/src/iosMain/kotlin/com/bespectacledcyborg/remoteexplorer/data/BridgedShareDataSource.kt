package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.utils.AccessDeniedException
import com.bespectacledcyborg.remoteexplorer.utils.FileAlreadyExistsException
import com.bespectacledcyborg.remoteexplorer.utils.concurrentMapOf
import com.bespectacledcyborg.remoteexplorer.utils.copyInto
import okio.FileNotFoundException
import okio.IOException
import platform.Foundation.NSData
import kotlin.time.Instant

private const val FILE_ATTRIBUTE_DIRECTORY = 0x10L
private const val READ_AHEAD_BYTES = 1024 * 1024

class BridgedShareDataSource(private val connector: SmbConnector) : ShareDataSource {
    private class OpenShare(val details: ConnectionDetails, val share: SmbShare)

    private val shares = concurrentMapOf<ConnectionId, OpenShare>()

    override fun connect(details: SourceDetails) {
        require(details is ConnectionDetails) { "Not an SMB share: ${details.connectionId}" }
        open(details)
    }

    private fun open(details: ConnectionDetails): SmbShare {
        val reply = connector.connect(
            SmbLogin(
                details.hostname, details.port, details.username, details.password,
                details.domain, details.shareName,
            )
        )
        reply.throwFailure(details.shareName)
        val share = checkNotNull(reply.share) { "No share came back for ${details.shareName}" }
        shares[details.connectionId] = OpenShare(details, share)
        return share
    }

    private fun ask(connectionId: ConnectionId, path: String, request: SmbShare.(String) -> SmbReply): SmbReply {
        val current = shares[connectionId] ?: throw UnknownConnectionException(connectionId, "not initialized")
        val smbPath = Pairings.normalize(path)
        val first = current.share.request(smbPath)
        val reply = if (first.failure?.kind == SmbFailureKind.OTHER) open(current.details).request(smbPath) else first
        reply.throwFailure(path)
        return reply
    }

    private fun SmbReply.throwFailure(path: String) {
        val failure = failure ?: return
        throw when (failure.kind) {
            SmbFailureKind.NOT_FOUND -> FileNotFoundException(path)
            SmbFailureKind.ACCESS_DENIED -> AccessDeniedException(path)
            SmbFailureKind.ALREADY_EXISTS -> FileAlreadyExistsException(path)
            else -> IOException(failure.message)
        }
    }

    private fun entriesIn(connectionId: ConnectionId, folder: String): List<SmbEntry> =
        ask(connectionId, folder) { list(it) }.entries.orEmpty().filterNot { it.name == "." || it.name == ".." }

    private fun entryAt(connectionId: ConnectionId, path: String): SmbEntry? = try {
        ask(connectionId, path) { entry(it) }.entries?.firstOrNull()
    } catch (e: FileNotFoundException) {
        null
    }

    override fun listFiles(connectionId: ConnectionId, currentPath: String, filter: String): List<File> =
        entriesIn(connectionId, currentPath).map {
            File(
                filename = it.name,
                parentPath = currentPath,
                lastModified = Instant.fromEpochMilliseconds(it.modifiedAtMillis),
                allocationSize = it.size,
                fileAttributes = if (it.isFolder) FILE_ATTRIBUTE_DIRECTORY else 0L,
            )
        }

    override fun openFile(connectionId: ConnectionId, path: String): SourceFile {
        val entry = entryAt(connectionId, path)
        if (entry == null || entry.isFolder) throw FileNotFoundException(path)
        return BridgedFile(entry.size) { offset, length ->
            ask(connectionId, path) { read(it, offset, length) }.data
        }
    }

    override fun exists(connectionId: ConnectionId, path: String): Boolean = entryAt(connectionId, path) != null

    override fun isFolder(connectionId: ConnectionId, path: String): Boolean =
        Pairings.normalize(path).isEmpty() || entryAt(connectionId, path)?.isFolder == true

    override fun namesIn(connectionId: ConnectionId, folder: String): List<String> =
        entriesIn(connectionId, folder).map { it.name }

    override fun createFolder(connectionId: ConnectionId, path: String) {
        if (exists(connectionId, path)) throw FileAlreadyExistsException(path)
        ask(connectionId, path) { createFolder(it) }
    }

    override fun move(connectionId: ConnectionId, from: String, to: String) {
        val target = Pairings.normalize(to)
        val isCaseChange = Pairings.normalize(from).equals(target, ignoreCase = true)
        if (!isCaseChange && exists(connectionId, target)) throw FileAlreadyExistsException(to)
        ask(connectionId, from) { move(it, target) }
    }

    override fun filesUnder(connectionId: ConnectionId, path: String, cap: Int): List<String> {
        val root = Pairings.normalize(path)
        if (!isFolder(connectionId, root)) return listOf(root)
        val found = mutableListOf<String>()
        val folders = ArrayDeque(listOf(root))
        while (folders.isNotEmpty() && found.size < cap) {
            val folder = folders.removeFirst()
            for (child in entriesIn(connectionId, folder)) {
                val childPath = Pairings.join(folder, child.name)
                if (child.isFolder) folders.addLast(childPath) else if (found.size < cap) found += childPath
            }
        }
        return found
    }
}

private class BridgedFile(
    private val length: Long,
    private val fetch: (offset: Long, length: Int) -> NSData?,
) : SourceFile {
    private var chunk: NSData? = null
    private var chunkStart = 0L

    override fun length(): Long = length

    override fun read(buffer: ByteArray, position: Long, offset: Int, length: Int): Int {
        if (position >= this.length) return -1
        if (length == 0) return 0
        val held = chunkHolding(position, length) ?: return -1
        val from = (position - chunkStart).toInt()
        val count = minOf(length, held.length.toInt() - from)
        held.copyInto(buffer, offset, from, count)
        return count
    }

    private fun chunkHolding(position: Long, wanted: Int): NSData? {
        val held = chunk
        if (held != null && position >= chunkStart && position < chunkStart + held.length.toLong()) return held
        val isSequential = held != null && position == chunkStart + held.length.toLong()
        val size = if (isSequential) maxOf(wanted, READ_AHEAD_BYTES) else wanted
        val fetched = fetch(position, minOf(size.toLong(), length - position).toInt())
            ?.takeIf { it.length > 0u }
        chunk = fetched
        chunkStart = position
        return fetched
    }

    override fun stream(): ByteStream = object : ByteStream {
        private var position = 0L

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            this@BridgedFile.read(buffer, position, offset, length).also { if (it > 0) position += it }
    }

    override fun close() {
        chunk = null
    }
}
