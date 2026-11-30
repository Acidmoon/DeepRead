package com.vibecoding.reader.domain.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.io.path.createTempDirectory
import java.io.File

class CoverCacheKeyTest {

    @Test
    fun samePathNewSignatureOrRevisionYieldsNewKey() {
        val path = "/files/books/1/custom_cover.jpg"
        val first = CoverCacheKey.of(path, lastModified = 10L, length = 100L, maxEdge = 480, revision = 1L)
        val afterMtime = CoverCacheKey.of(path, lastModified = 20L, length = 100L, maxEdge = 480, revision = 1L)
        val afterLength = CoverCacheKey.of(path, lastModified = 10L, length = 200L, maxEdge = 480, revision = 1L)
        val afterRevision = CoverCacheKey.of(path, lastModified = 10L, length = 100L, maxEdge = 480, revision = 2L)
        assertNotEquals(first, afterMtime)
        assertNotEquals(first, afterLength)
        assertNotEquals(first, afterRevision)
        assertEquals(first, CoverCacheKey.of(path, 10L, 100L, 480, 1L))
    }

    @Test
    fun rewritingSamePathDoesNotReuseOldCacheEntry() {
        val root = createTempDirectory("cover-key").toFile()
        try {
            val file = File(root, "custom_cover.jpg")
            file.writeBytes(byteArrayOf(1, 2, 3))
            val key1 = CoverCacheKey.ofFile(file.absolutePath, maxEdge = 480, revision = 10L)
            val cache = mutableMapOf(key1 to "old-bitmap")

            file.writeBytes(byteArrayOf(4, 5, 6, 7, 8))
            file.setLastModified(file.lastModified() + 1_000L)
            val key2 = CoverCacheKey.ofFile(file.absolutePath, maxEdge = 480, revision = 11L)

            assertNotEquals(key1, key2)
            assertEquals("old-bitmap", cache[key1])
            assertNull(cache[key2])
        } finally {
            root.deleteRecursively()
        }
    }
}
