package com.bespectacledcyborg.remoteexplorer.utils

fun normalizedPath(path: String): String {
    val segments = path.split('/').filter { it.isNotEmpty() }.joinToString("/")
    return if (path.startsWith("/")) "/$segments" else segments
}

fun joinedPath(parent: String, name: String): String = normalizedPath(
    listOf(parent, name).filter { it.isNotEmpty() }.joinToString("/")
)

fun parentOf(path: String): String? {
    val normalized = normalizedPath(path)
    val slash = normalized.lastIndexOf('/')
    return when {
        slash < 0 || normalized == "/" -> null
        slash == 0 -> "/"
        else -> normalized.substring(0, slash)
    }
}

fun fileNameOf(path: String): String? =
    normalizedPath(path).takeUnless { it == "/" }?.substringAfterLast('/')
