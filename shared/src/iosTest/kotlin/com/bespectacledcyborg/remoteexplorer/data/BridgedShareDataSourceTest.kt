package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.utils.AccessDeniedException
import com.bespectacledcyborg.remoteexplorer.utils.FileAlreadyExistsException
import com.bespectacledcyborg.remoteexplorer.utils.Utils
import com.bespectacledcyborg.remoteexplorer.utils.toNSData
import okio.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val NAS = 1

class BridgedShareDataSourceTest {
    private val film = ByteArray(3_000_000) { it.toByte() }
    private val share = FakeShare(mutableMapOf("Videos/film.mp4" to film, "beach.jpg" to ByteArray(10)))
    private val connector = object : SmbConnector {
        var connects = 0

        override fun connect(login: SmbLogin): SmbReply {
            connects++
            return SmbReply(share = share)
        }
    }
    private val source = BridgedShareDataSource(connector).apply {
        connect(ConnectionDetails(NAS, "nas", 445, "user", "password", "", "media"))
    }

    @Test
    fun listsFilesAndFolders() {
        val listed = source.listFiles(NAS, "").associate { it.filename to Utils.isDirectory(it.fileAttributes) }
        assertEquals(mapOf("beach.jpg" to false, "Videos" to true), listed)
    }

    @Test
    fun readsAtAnOffsetAndStopsAtTheEnd() {
        source.openFile(NAS, "Videos/film.mp4").use { file ->
            val buffer = ByteArray(8)
            assertEquals(film.size.toLong(), file.length())
            assertEquals(4, file.read(buffer, 2_999_996, 2, 6))
            assertContentEquals(film.copyOfRange(2_999_996, 3_000_000), buffer.copyOfRange(2, 6))
            assertEquals(-1, file.read(buffer, 3_000_000, 0, 8))
        }
    }

    @Test
    fun streamsTheWholeFileInFewReads() {
        val streamed = source.openFile(NAS, "Videos/film.mp4").use { file ->
            val stream = file.stream()
            val out = ByteArray(film.size)
            var at = 0
            while (at < out.size) at += stream.read(out, at, minOf(64 * 1024, out.size - at))
            out
        }
        assertContentEquals(film, streamed)
        assertTrue(share.reads <= 6, "took ${share.reads} reads")
    }

    @Test
    fun aMissingFileIsNotFound() {
        assertFailsWith<FileNotFoundException> { source.openFile(NAS, "gone.jpg") }
        assertTrue(FileNotFoundException("gone.jpg").isMissingFile())
    }

    @Test
    fun failuresKeepTheirMeaning() {
        share.nextFailure = SmbFailureKind.ACCESS_DENIED
        assertFailsWith<AccessDeniedException> { source.listFiles(NAS, "") }
        assertFailsWith<FileAlreadyExistsException> { source.move(NAS, "beach.jpg", "Videos/film.mp4") }
    }

    @Test
    fun aDroppedConnectionIsReopenedOnce() {
        share.nextFailure = SmbFailureKind.OTHER
        assertEquals(2, source.listFiles(NAS, "").size)
        assertEquals(2, connector.connects)
    }

    @Test
    fun anUnopenedConnectionIsRefused() {
        assertFailsWith<UnknownConnectionException> { source.listFiles(9, "") }
    }
}

private class FakeShare(private val files: MutableMap<String, ByteArray>) : SmbShare {
    var nextFailure: SmbFailureKind? = null
    var reads = 0

    private fun answer(reply: () -> SmbReply): SmbReply {
        val failure = nextFailure ?: return reply()
        nextFailure = null
        return failed(failure)
    }

    private fun failed(kind: SmbFailureKind) = SmbReply(failure = SmbFailure(kind, kind.name))

    override fun list(path: String) = answer {
        val prefix = if (path.isEmpty()) "" else "$path/"
        val children = files.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        SmbReply(entries = children.map { child ->
            val name = child.substringBefore('/')
            SmbEntry(name, isFolder = '/' in child, size = 0, modifiedAtMillis = 0)
        })
    }

    override fun entry(path: String) = answer {
        val bytes = files[path]
        val isFolder = files.keys.any { it.startsWith("$path/") }
        if (bytes == null && !isFolder) return@answer failed(SmbFailureKind.NOT_FOUND)
        SmbReply(entries = listOf(SmbEntry(path, isFolder, bytes?.size?.toLong() ?: 0, 0)))
    }

    override fun read(path: String, offset: Long, length: Int) = answer {
        reads++
        val bytes = files.getValue(path)
        SmbReply(data = bytes.copyOfRange(offset.toInt(), minOf(bytes.size, offset.toInt() + length)).toNSData())
    }

    override fun createFolder(path: String) = answer { SmbReply() }

    override fun move(from: String, to: String) = answer {
        files[to] = files.getValue(from)
        files.remove(from)
        SmbReply()
    }
}
