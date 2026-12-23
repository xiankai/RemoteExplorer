package com.bespectacledcyborg.remoteexplorer.data

import okio.FileNotFoundException

internal actual fun Throwable.shareError(): ShareError? =
    if (this is FileNotFoundException) ShareError.NAME_NOT_FOUND else null
