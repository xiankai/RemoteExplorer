package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSString
import platform.Foundation.NSURLComponents
import platform.Foundation.precomposedStringWithCompatibilityMapping
import platform.UniformTypeIdentifiers.UTType

private const val DAYS_PER_WEEK = 7

internal actual fun webAddressOf(url: String): WebAddress? =
    NSURLComponents.componentsWithString(url)?.let { WebAddress(it.scheme, it.host) }

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun String.compatibilityComposed(): String =
    (this as NSString).precomposedStringWithCompatibilityMapping

internal actual fun localizedDayName(day: DayOfWeek): String =
    NSDateFormatter().weekdaySymbols[day.isoDayNumber % DAYS_PER_WEEK] as String

actual fun guessContentType(filename: String): String? =
    filename.substringAfterLast('.', "").takeIf { it.isNotEmpty() }
        ?.let { UTType.typeWithFilenameExtension(it)?.preferredMIMEType }
