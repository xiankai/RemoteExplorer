package com.bespectacledcyborg.remoteexplorer.utils

internal expect fun secureRandomBytes(count: Int): ByteArray

internal expect fun availablePort(): Int

internal expect fun isReadableFolder(path: String): Boolean

expect val supportsLocalFolders: Boolean
