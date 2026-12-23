package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.toJavaDayOfWeek
import java.net.URI
import java.net.URLConnection
import java.text.Normalizer
import java.time.format.TextStyle
import java.util.Locale

internal actual fun webAddressOf(url: String): WebAddress? =
    runCatching { URI(url) }.getOrNull()?.let { WebAddress(it.scheme, it.host) }

internal actual fun String.compatibilityComposed(): String = Normalizer.normalize(this, Normalizer.Form.NFKC)

internal actual fun localizedDayName(day: DayOfWeek): String = dayName(day, Locale.getDefault())

internal fun dayName(day: DayOfWeek, locale: Locale): String =
    day.toJavaDayOfWeek().getDisplayName(TextStyle.FULL, locale)

actual fun guessContentType(filename: String): String? = URLConnection.guessContentTypeFromName(filename)
