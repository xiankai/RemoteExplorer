package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

internal fun NSData.copyInto(buffer: ByteArray, offset: Int, from: Int, count: Int) {
    if (count == 0) return
    buffer.usePinned { target -> dataAt(from)?.let { memcpy(target.addressOf(offset), it, count.convert()) } }
}

private fun NSData.dataAt(offset: Int) = (bytes?.rawValue?.plus(offset.toLong()))?.let {
    kotlinx.cinterop.interpretCPointer<kotlinx.cinterop.ByteVar>(it)
}

internal fun ByteArray.toNSData(length: Int = size): NSData =
    if (length == 0) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = length.convert()) }
