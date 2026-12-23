package com.bespectacledcyborg.remoteexplorer.utils

expect object Log {
    fun d(tag: String, message: String, cause: Throwable? = null)
    fun i(tag: String, message: String, cause: Throwable? = null)
    fun w(tag: String, message: String, cause: Throwable? = null)
    fun e(tag: String, message: String, cause: Throwable? = null)
}
