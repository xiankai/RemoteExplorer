package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.data.db.SourceLink
import java.net.URI

data class SourcePage(val url: String, val site: String, val label: String, val isCopy: Boolean = false)

private val SITE_NAMES = mapOf(
    "pixiv.net" to "pixiv",
    "patreon.com" to "Patreon",
    "booth.pm" to "BOOTH",
    "e-hentai.org" to "E-Hentai",
    "nhentai.net" to "nhentai",
)

private val PUBLIC_HOSTS = mapOf("exhentai.org" to "e-hentai.org")

fun sourcePages(link: SourceLink?): List<SourcePage> {
    val own = link?.url?.let { sourcePage(it, "Open original") }
    val original = link?.original?.let { sourcePage(it, "Open original") }
    return when {
        original == null || original.url == own?.url -> listOfNotNull(own)
        else -> listOfNotNull(original, own?.copy(label = "Open this copy's page", isCopy = true))
    }
}

private fun sourcePage(url: String, label: String): SourcePage? {
    val address = runCatching { URI(url) }.getOrNull() ?: return null
    if (address.scheme?.lowercase() !in setOf("http", "https")) return null
    val host = address.host?.lowercase()?.removePrefix("www.") ?: return null
    val publicHost = PUBLIC_HOSTS[host] ?: return SourcePage(url, SITE_NAMES[host] ?: host, label)
    val publicUrl = url.replaceFirst(address.host, publicHost)
    return SourcePage(publicUrl, SITE_NAMES[publicHost] ?: publicHost, label)
}
