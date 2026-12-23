package com.bespectacledcyborg.remoteexplorer.ui.components

import com.bespectacledcyborg.remoteexplorer.ui.platform.rememberSourcePageOpener
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import com.bespectacledcyborg.remoteexplorer.data.SourcePage
import com.bespectacledcyborg.remoteexplorer.data.db.LocalFile

@Composable
fun rememberSourcePages(
    entry: LocalFile?,
    pagesOf: suspend (LocalFile) -> List<SourcePage>,
): List<SourcePage> {
    val pages by produceState(emptyList<SourcePage>(), entry) {
        value = emptyList()
        value = entry?.let { pagesOf(it) }.orEmpty()
    }
    return pages
}

@Composable
fun SourcePageButton(pages: List<SourcePage>) {
    val page = pages.firstOrNull() ?: return
    val openSourcePage = rememberSourcePageOpener()
    IconButton(onClick = { openSourcePage(page) }) {
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "${page.label} on ${page.site}",
            tint = Color.White,
        )
    }
}
