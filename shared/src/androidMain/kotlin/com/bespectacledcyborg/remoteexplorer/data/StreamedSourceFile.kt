package com.bespectacledcyborg.remoteexplorer.data

import java.io.InputStream

interface StreamedSourceFile : SourceFile {
    fun inputStream(): InputStream

    override fun stream(): ByteStream = InputByteStream(inputStream())
}

private class InputByteStream(private val input: InputStream) : ByteStream {
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = input.read(buffer, offset, length)
}

private class ByteStreamInput(private val stream: ByteStream) : InputStream() {
    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) == 1) one[0].toInt() and 0xFF else -1
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int = if (len == 0) 0 else stream.read(b, off, len)
}

internal fun SourceFile.toInputStream(): InputStream =
    if (this is StreamedSourceFile) inputStream() else ByteStreamInput(stream())
