package com.bespectacledcyborg.remoteexplorer.data

internal enum class ShareError { NAME_NOT_FOUND, PATH_NOT_FOUND, NO_SUCH_FILE, OTHER }

internal expect fun Throwable.shareError(): ShareError?
