package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.utils.webAddressOf
import com.bespectacledcyborg.remoteexplorer.data.db.SourceLink

data class SourcePage(val url: String, val site: String, val label: String, val isCopy: Boolean = false)

private val SITE_NAMES = mapOf(
    "pixiv.net" to "pixiv",
    "patreon.com" to "Patreon",
    "booth.pm" to "BOOTH",
    "exhentai.org" to "ExHentai",
    "e-hentai.org" to "E-Hentai",
    "nhentai.net" to "nhentai",
)

fun sourcePages(link: SourceLink?): List<SourcePage> {
    val own = link?.url?.let { sourcePage(it, "Open original") }
    val original = link?.original?.let { sourcePage(it, "Open original") }
    return when {
        original == null || original.url == own?.url -> listOfNotNull(own)
        else -> listOfNotNull(original, own?.copy(label = "Open this copy's page", isCopy = true))
    }
}

private fun sourcePage(url: String, label: String): SourcePage? {
    val address = webAddressOf(url) ?: return null
    if (address.scheme?.lowercase() !in setOf("http", "https")) return null
    val host = address.host?.lowercase()?.removePrefix("www.") ?: return null
    return SourcePage(url, SITE_NAMES[host] ?: host, label)
}
