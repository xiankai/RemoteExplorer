package com.bespectacledcyborg.remoteexplorer.utils

import okio.IOException

expect class AccessDeniedException(file: String) : IOException

expect class FileAlreadyExistsException(file: String) : IOException
