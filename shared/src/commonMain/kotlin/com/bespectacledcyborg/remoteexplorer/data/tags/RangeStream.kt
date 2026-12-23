package com.bespectacledcyborg.remoteexplorer.data.tags

import okio.Buffer
import okio.Source
import okio.Timeout

/** How much to pull per read. Large enough that a full pull is not mostly round trips. */
internal const val CHUNK_BYTES = 256 * 1024

/**
 * `[from, until)` of a randomly-accessible file, as a stream.
 *
 * It exists because everything downstream — the gzip decoder, the line reader — wants a
 * stream, while the thing that makes the index affordable is reading at an offset. A stream
 * that skips to the offset instead would transfer the whole log on every resume in order to
 * throw away all but the tail, which is the cost this design exists to avoid.
 *
 * Takes the read and close as functions rather than the reader itself, so the chunking here
 * can be tested without an SMB server behind it.
 */
internal class RangeStream(
    from: Long,
    private val until: Long,
    private val readAt: (position: Long, buffer: ByteArray, offset: Int, size: Int) -> Int,
    private val closeReader: () -> Unit,
) : Source {

    private var position = from
    private val chunk = ByteArray(CHUNK_BYTES)

    override fun read(sink: Buffer, byteCount: Long): Long {
        if (byteCount == 0L) return 0
        val want = minOf(chunk.size.toLong(), until - position).toInt()
        if (want <= 0) return -1
        val read = readAt(position, chunk, 0, want)
        if (read <= 0) return -1
        sink.write(chunk, 0, read)
        position += read
        return read.toLong()
    }

    override fun timeout(): Timeout = Timeout.NONE

    override fun close() = closeReader()
}
