package com.bespectacledcyborg.remoteexplorer.utils

import okio.IOException

actual class AccessDeniedException actual constructor(file: String) : IOException(file)

actual class FileAlreadyExistsException actual constructor(file: String) : IOException(file)
