package com.bespectacledcyborg.remoteexplorer.utils

import platform.Foundation.NSLog

actual object Log {
    actual fun d(tag: String, message: String, cause: Throwable?) = write("D", tag, message, cause)

    actual fun i(tag: String, message: String, cause: Throwable?) = write("I", tag, message, cause)

    actual fun w(tag: String, message: String, cause: Throwable?) = write("W", tag, message, cause)

    actual fun e(tag: String, message: String, cause: Throwable?) = write("E", tag, message, cause)

    private fun write(level: String, tag: String, message: String, cause: Throwable?) {
        val detail = cause?.let { "\n" + it.stackTraceToString() }.orEmpty()
        NSLog("$level/$tag: $message$detail".replace("%", "%%"))
    }
}
