package com.bespectacledcyborg.remoteexplorer.utils

import java.io.File
import java.net.ServerSocket
import java.security.SecureRandom

internal actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also(SecureRandom()::nextBytes)

internal actual fun availablePort(): Int = ServerSocket(0).use { it.localPort }

internal actual fun isReadableFolder(path: String): Boolean = File(path).let { it.isDirectory && it.canRead() }

actual val supportsLocalFolders: Boolean = true
