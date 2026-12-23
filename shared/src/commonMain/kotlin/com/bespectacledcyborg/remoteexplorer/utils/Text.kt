package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.datetime.DayOfWeek

private const val UNESCAPED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789.-*_"
private const val HEX = "0123456789ABCDEF"

internal fun formUrlEncoded(text: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val char = code.toChar()
        when {
            char in UNESCAPED -> append(char)
            char == ' ' -> append('+')
            else -> append('%').append(HEX[code shr 4]).append(HEX[code and 0xF])
        }
    }
}

internal data class WebAddress(val scheme: String?, val host: String?)

internal expect fun webAddressOf(url: String): WebAddress?

internal expect fun String.compatibilityComposed(): String

internal expect fun localizedDayName(day: DayOfWeek): String

expect fun guessContentType(filename: String): String?
