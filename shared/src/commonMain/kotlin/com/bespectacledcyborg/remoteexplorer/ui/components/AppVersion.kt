package com.bespectacledcyborg.remoteexplorer.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

data class AppVersion(val name: String, val commitSha: String, val buildType: String) {
    val label: String
        get() = listOfNotNull(name, commitSha, buildType.takeUnless { it == "release" }).joinToString(" · ")
}

val LocalAppVersion = staticCompositionLocalOf<AppVersion> { error("No app version provided") }
