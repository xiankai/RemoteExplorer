package com.bespectacledcyborg.remoteexplorer.data

interface ByteStream {
    fun read(buffer: ByteArray, offset: Int, length: Int): Int
}
