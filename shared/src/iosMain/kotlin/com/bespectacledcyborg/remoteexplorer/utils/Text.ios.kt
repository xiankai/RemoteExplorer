package com.bespectacledcyborg.remoteexplorer.utils

import io.ktor.http.ContentType
import io.ktor.http.fromFileExtension
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSString
import platform.Foundation.NSURLComponents
import platform.Foundation.precomposedStringWithCompatibilityMapping

private const val DAYS_PER_WEEK = 7

internal actual fun webAddressOf(url: String): WebAddress? =
    NSURLComponents.componentsWithString(url)?.let { WebAddress(it.scheme, it.host) }

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun String.compatibilityComposed(): String =
    (this as NSString).precomposedStringWithCompatibilityMapping

internal actual fun localizedDayName(day: DayOfWeek): String =
    NSDateFormatter().weekdaySymbols[day.isoDayNumber % DAYS_PER_WEEK] as String

private val MEDIA_TYPES = setOf("image", "video", "audio")

actual fun guessContentType(filename: String): String? {
    val extension = filename.substringAfterLast('.', "").takeIf { it.isNotEmpty() } ?: return null
    val known = ContentType.fromFileExtension(extension)
    return (known.firstOrNull { it.contentType in MEDIA_TYPES } ?: known.firstOrNull())?.toString()
}
