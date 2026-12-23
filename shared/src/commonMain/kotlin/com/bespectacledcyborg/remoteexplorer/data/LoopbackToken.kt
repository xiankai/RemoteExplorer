package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.utils.secureRandomBytes
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.io.encoding.Base64

const val LOOPBACK_TOKEN_PARAMETER = "token"
internal const val LOOPBACK_PREFERENCES_NAME = "loopback_server"
private const val TOKEN_KEY = "token"
private const val TOKEN_BYTES = 32

class LoopbackToken(
    private val preferences: KeyValueStore,
    private val randomBytes: (Int) -> ByteArray = ::secureRandomBytes,
) {
    val value: String by lazy { synchronized(STORE_LOCK) { storedOrNew() } }

    fun ensureStored() {
        value
    }

    fun matches(candidate: String?): Boolean =
        candidate != null && sameBytes(candidate.encodeToByteArray(), value.encodeToByteArray())

    private fun storedOrNew(): String =
        preferences.getString(TOKEN_KEY)
            ?: newToken().also { preferences.edit(durably = true) { put(TOKEN_KEY, it) } }

    private fun newToken(): String =
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(randomBytes(TOKEN_BYTES))

    private companion object {
        val STORE_LOCK = SynchronizedObject()
    }
}

private fun sameBytes(first: ByteArray, second: ByteArray): Boolean {
    if (first.size != second.size) return false
    var difference = 0
    for (index in first.indices) difference = difference or (first[index].toInt() xor second[index].toInt())
    return difference == 0
}
