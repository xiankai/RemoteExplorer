package com.bespectacledcyborg.remoteexplorer.data.db

import kotlinx.coroutines.runBlocking
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bespectacledcyborg.remoteexplorer.data.crypto.ReversingCipher
import com.bespectacledcyborg.remoteexplorer.data.tags.parseTagIndexLine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SourceLinkDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: LocalDatabaseDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        )
            .addTypeConverter(CredentialConverters(ReversingCipher()))
            .allowMainThreadQueries()
            .build()
        dao = db.localDatabaseDao()
    }

    @After
    fun tearDown() = db.close()

    private fun gallery(
        path: String,
        url: String? = null,
        fileUrls: Map<String, String> = emptyMap(),
        deleted: Boolean = false,
    ) = DirectoryTagUpdate(path, emptyList(), deleted, url = url, fileUrls = fileUrls)

    private suspend fun index(vararg galleries: DirectoryTagUpdate, replace: Boolean = false, connectionId: Int = 1) =
        dao.applyTagIndex(connectionId, replace, galleries.toList(), emptyList(), "1", 0L)

    private suspend fun linkOf(path: String, filename: String = FOLDER_ITSELF) = dao.getSourceLink(1, path, filename)?.url

    @Test
    fun `a file takes its own link, else its folder's`() = runBlocking<Unit> {
        index(gallery("wew/mixed", url = "https://a/1", fileUrls = mapOf("2.jpg" to "https://b/2")))

        assertEquals("https://a/1", linkOf("wew/mixed"))
        assertEquals("https://b/2", linkOf("wew/mixed", "2.jpg"))
        assertEquals("https://a/1", linkOf("wew/mixed", "1.jpg"))
    }

    @Test
    fun `a file's link is not its folder's, its siblings' or its subfolders'`() = runBlocking<Unit> {
        index(gallery("wew/mixed", fileUrls = mapOf("2.jpg" to "https://b/2")))

        assertNull(linkOf("wew/mixed"))
        assertNull(linkOf("wew/mixed", "1.jpg"))
        assertNull(linkOf("wew/mixed/inner"))
        assertNull(dao.getSourceLink(2, "wew/mixed", "2.jpg"))
    }

    @Test
    fun `a newer record replaces every link the gallery had`() = runBlocking<Unit> {
        index(gallery("g/one", "https://a/1", mapOf("1.jpg" to "https://b/1")), gallery("g/one/inner", "https://c/1"))
        index(gallery("g/one", fileUrls = mapOf("2.jpg" to "https://b/2")))

        assertNull(linkOf("g/one", "1.jpg"))
        assertEquals("https://b/2", linkOf("g/one", "2.jpg"))
        assertEquals("https://c/1", linkOf("g/one/inner"))
    }

    @Test
    fun `a deleted gallery and a full pull drop the links`() = runBlocking<Unit> {
        index(gallery("g/one", "https://a/1"), gallery("g/two", "https://a/2"))
        index(gallery("g/one", "https://a/1", deleted = true))
        assertNull(linkOf("g/one"))
        assertEquals("https://a/2", linkOf("g/two"))

        index(gallery("g/three", "https://a/3"), replace = true)
        assertNull(linkOf("g/two"))
        assertEquals("https://a/3", linkOf("g/three"))
    }

    @Test
    fun `the index line's link fields are read`() {
        val record = parseTagIndexLine(
            """{"scope":"dir","path":"g/x","tags":[],"files":1,"url":"https://a/1","url_via":"g/y",""" +
                    """"original":"https://b/1","file_urls":{"1.jpg":"https://c/1"}}"""
        )

        assertEquals("https://a/1", record?.url)
        assertEquals("https://b/1", record?.original)
        assertEquals(mapOf("1.jpg" to "https://c/1"), record?.fileUrls)
    }
}
