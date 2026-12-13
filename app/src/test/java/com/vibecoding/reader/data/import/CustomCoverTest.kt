package com.vibecoding.reader.data.import

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class CustomCoverTest {

    @Test
    fun writeCopiesImageIntoBookDirAndLeavesSourceFileUntouched() {
        val root = createTempDirectory("custom-cover").toFile()
        try {
            val bookDir = File(root, "book-1").apply { mkdirs() }
            val source = File(bookDir, "novel.txt").apply { writeText("原文不应被改动") }
            val sourceBytes = source.readBytes()
            val image = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)

            val dest = CustomCover.writeToBookDir(bookDir, image, protectedFile = source)

            assertEquals(CustomCover.destFile(bookDir).canonicalFile, dest.canonicalFile)
            assertEquals(CustomCover.fileIn(bookDir).canonicalFile, dest.canonicalFile)
            assertTrue(dest.isFile)
            assertArrayEquals(image, dest.readBytes())
            assertEquals("原文不应被改动", source.readText())
            assertArrayEquals(sourceBytes, source.readBytes())
            assertTrue(source.exists())
            assertEquals(source.name, "novel.txt")
            assertTrue(CustomCover.deleteIn(bookDir))
            assertTrue(!dest.exists())
            assertTrue(source.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun writeRejectsEmptyImage() {
        val root = createTempDirectory("custom-cover-empty").toFile()
        try {
            CustomCover.writeToBookDir(File(root, "book"), ByteArray(0))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test(expected = IllegalStateException::class)
    fun writeRefusesToOverwriteProtectedSourceFile() {
        val root = createTempDirectory("custom-cover-guard").toFile()
        try {
            val bookDir = File(root, "book-1").apply { mkdirs() }
            val source = CustomCover.destFile(bookDir).apply { writeText("this is the book file") }
            CustomCover.writeToBookDir(bookDir, byteArrayOf(1, 2, 3), protectedFile = source)
        } finally {
            root.deleteRecursively()
        }
    }
}
