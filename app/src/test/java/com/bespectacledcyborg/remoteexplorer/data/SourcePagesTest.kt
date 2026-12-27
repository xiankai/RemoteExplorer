package com.bespectacledcyborg.remoteexplorer.data

import com.bespectacledcyborg.remoteexplorer.data.db.SourceLink
import org.junit.Assert.assertEquals
import org.junit.Test

class SourcePagesTest {

    private val pixiv = "https://www.pixiv.net/artworks/1"
    private val exhentai = "https://exhentai.org/g/1/abc/"
    private val eHentai = "https://e-hentai.org/g/1/abc/"

    private fun pages(url: String?, original: String? = null) =
        sourcePages(SourceLink(1, "g/one", "", url, original)).map { Triple(it.label, it.site, it.url) }

    @Test
    fun `a gallery's own page is its original`() {
        assertEquals(listOf(Triple("Open original", "pixiv", pixiv)), pages(pixiv))
    }

    @Test
    fun `a duplicate offers the original first, then its own page`() {
        assertEquals(
            listOf(
                Triple("Open original", "pixiv", pixiv),
                Triple("Open this copy's page", "E-Hentai", eHentai),
            ),
            pages(exhentai, original = pixiv),
        )
    }

    @Test
    fun `only a duplicate's own page is marked as the copy`() {
        assertEquals(
            listOf(false, true),
            sourcePages(SourceLink(1, "g/one", "", exhentai, pixiv)).map { it.isCopy },
        )
        assertEquals(listOf(false), sourcePages(SourceLink(1, "g/one", "", pixiv, null)).map { it.isCopy })
    }

    @Test
    fun `an original that is the same page is offered once`() {
        assertEquals(listOf(Triple("Open original", "pixiv", pixiv)), pages(pixiv, original = pixiv))
    }

    @Test
    fun `an ExHentai page opens on E-Hentai, which loads without a login`() {
        listOf(exhentai, "https://www.exhentai.org/g/1/abc/", "https://EXHENTAI.org/g/1/abc/").forEach {
            assertEquals(listOf(Triple("Open original", "E-Hentai", eHentai)), pages(it))
        }
    }

    @Test
    fun `an original and a copy that are one gallery on both hosts are offered once`() {
        assertEquals(listOf(Triple("Open original", "E-Hentai", eHentai)), pages(exhentai, original = eHentai))
    }

    @Test
    fun `a site without a name shows its host`() {
        assertEquals(
            listOf(Triple("Open original", "example.com", "https://www.example.com/a")),
            pages("https://www.example.com/a"),
        )
    }

    @Test
    fun `anything but a web address is not offered`() {
        listOf("intent://x#Intent;end", "file:///sdcard/a", "javascript:alert(1)", "not a url", "").forEach {
            assertEquals(emptyList<Triple<String, String, String>>(), pages(it))
        }
    }

    @Test
    fun `an entry the index has no link for offers nothing`() {
        assertEquals(emptyList<SourcePage>(), sourcePages(null))
    }
}
