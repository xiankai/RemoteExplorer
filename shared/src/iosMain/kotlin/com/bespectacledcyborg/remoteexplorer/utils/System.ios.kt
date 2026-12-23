package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.posix.AF_INET
import platform.posix.INADDR_LOOPBACK
import platform.posix.SOCK_STREAM
import platform.posix.bind
import platform.posix.close
import platform.posix.getsockname
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar

internal actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also { bytes ->
    val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.convert(), it.addressOf(0)) }
    check(status == errSecSuccess) { "No secure random bytes: $status" }
}

internal actual fun availablePort(): Int = memScoped {
    val descriptor = socket(AF_INET, SOCK_STREAM, 0)
    check(descriptor >= 0) { "No socket to find a port with" }
    try {
        val address = alloc<sockaddr_in>()
        address.sin_len = sizeOf<sockaddr_in>().convert()
        address.sin_family = AF_INET.convert()
        address.sin_addr.s_addr = swapped(INADDR_LOOPBACK)
        val length = alloc<socklen_tVar>()
        length.value = sizeOf<sockaddr_in>().convert()
        check(bind(descriptor, address.ptr.reinterpret(), length.value) == 0) { "Could not bind a loopback port" }
        check(getsockname(descriptor, address.ptr.reinterpret(), length.ptr) == 0) { "Could not read the port" }
        val bigEndian = address.sin_port.toInt()
        ((bigEndian and 0xFF) shl 8) or (bigEndian shr 8)
    } finally {
        close(descriptor)
    }
}

private fun swapped(value: UInt): UInt =
    (value shr 24) or ((value shr 8) and 0xFF00u) or ((value shl 8) and 0xFF0000u) or (value shl 24)

internal actual fun isReadableFolder(path: String): Boolean = false

actual val supportsLocalFolders: Boolean = false
