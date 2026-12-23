package com.bespectacledcyborg.remoteexplorer.utils

actual object Log {
    actual fun d(tag: String, message: String, cause: Throwable?) {
        if (cause == null) android.util.Log.d(tag, message) else android.util.Log.d(tag, message, cause)
    }

    actual fun i(tag: String, message: String, cause: Throwable?) {
        if (cause == null) android.util.Log.i(tag, message) else android.util.Log.i(tag, message, cause)
    }

    actual fun w(tag: String, message: String, cause: Throwable?) {
        if (cause == null) android.util.Log.w(tag, message) else android.util.Log.w(tag, message, cause)
    }

    actual fun e(tag: String, message: String, cause: Throwable?) {
        if (cause == null) android.util.Log.e(tag, message) else android.util.Log.e(tag, message, cause)
    }
}
