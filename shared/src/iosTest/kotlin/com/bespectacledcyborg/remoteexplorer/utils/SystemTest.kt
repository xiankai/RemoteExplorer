package com.bespectacledcyborg.remoteexplorer.utils

import kotlinx.datetime.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SystemTest {
    @Test
    fun aFreePortIsInRange() = assertTrue(availablePort() in 1024..65535)

    @Test
    fun randomBytesDiffer() =
        assertNotEquals(secureRandomBytes(32).toList(), secureRandomBytes(32).toList())

    @Test
    fun compatibilityFormsFold() = assertEquals("ABC1", "ＡＢＣ１".compatibilityComposed())

    @Test
    fun daysAreNamedFromTheRightEnd() =
        assertNotEquals(localizedDayName(DayOfWeek.SUNDAY), localizedDayName(DayOfWeek.MONDAY))

    @Test
    fun contentTypesComeFromTheExtension() {
        assertEquals("image/jpeg", guessContentType("a/beach.jpg"))
        assertEquals("video/mp4", guessContentType("clip.mp4"))
        assertEquals("audio/mpeg", guessContentType("song.mp3"))
        assertEquals("image/webp", guessContentType("page.webp"))
        assertEquals(null, guessContentType("README"))
    }

    @Test
    fun webAddressesSplit() = assertEquals(WebAddress("https", "www.pixiv.net"), webAddressOf("https://www.pixiv.net/x"))
}
