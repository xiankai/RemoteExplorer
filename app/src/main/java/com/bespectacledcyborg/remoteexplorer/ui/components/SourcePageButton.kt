package com.bespectacledcyborg.remoteexplorer.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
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

fun Context.openSourcePage(page: SourcePage) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, page.url.toUri()))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "No app can open ${page.site} links", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun SourcePageButton(pages: List<SourcePage>) {
    val page = pages.firstOrNull() ?: return
    val context = LocalContext.current
    IconButton(onClick = { context.openSourcePage(page) }) {
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "${page.label} on ${page.site}",
            tint = Color.White,
        )
    }
}
