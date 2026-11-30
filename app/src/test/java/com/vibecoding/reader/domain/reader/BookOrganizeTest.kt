package com.vibecoding.reader.domain.reader

import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookOrganizeTest {
    private fun sample() = Book(
        id = "1",
        title = "original",
        format = BookFormat.TXT,
        localPath = "/x",
        addedAt = 1L,
        folderId = null
    )

    @Test
    fun renamePersistsNewTitle() {
        val b = BookOrganize.renamed(sample(), "  红楼梦  ", now = 99L)
        assertEquals("红楼梦", b.title)
        assertEquals(99L, b.updatedAt)
        assertEquals("1", b.id)
    }

    @Test(expected = IllegalArgumentException::class)
    fun renameRejectsBlank() {
        BookOrganize.renamed(sample(), "   ")
    }

    @Test
    fun moveChangesFolderId() {
        val into = BookOrganize.moved(sample(), "folder-a", now = 10L)
        assertEquals("folder-a", into.folderId)
        val root = BookOrganize.moved(into, null, now = 11L)
        assertNull(root.folderId)
        assertEquals(11L, root.updatedAt)
    }

    @Test
    fun renameDoesNotTouchSourceFileFields() {
        val original = sample().copy(
            sourceUri = "content://old/book.txt",
            localPath = "/files/books/1/book.txt",
            coverPath = "/files/books/1/cover.jpg",
            folderId = "folder-a"
        )
        val renamed = BookOrganize.renamed(original, "新书名", now = 42L)
        assertEquals("新书名", renamed.title)
        assertEquals(42L, renamed.updatedAt)
        assertEquals(original.id, renamed.id)
        assertEquals(original.sourceUri, renamed.sourceUri)
        assertEquals(original.localPath, renamed.localPath)
        assertEquals(original.coverPath, renamed.coverPath)
        assertEquals(original.folderId, renamed.folderId)
        assertEquals(original.format, renamed.format)
    }

    @Test
    fun withCoverOnlyUpdatesCoverMetadata() {
        val original = sample().copy(
            sourceUri = "content://old/book.txt",
            localPath = "/files/books/1/book.txt",
            title = "original"
        )
        val updated = BookOrganize.withCover(original, "  /files/books/1/custom_cover.jpg  ", now = 7L)
        assertEquals("/files/books/1/custom_cover.jpg", updated.coverPath)
        assertEquals(7L, updated.updatedAt)
        assertEquals("original", updated.title)
        assertEquals(original.localPath, updated.localPath)
        assertEquals(original.sourceUri, updated.sourceUri)
    }

    @Test(expected = IllegalArgumentException::class)
    fun withCoverRejectsBlankPath() {
        BookOrganize.withCover(sample(), "   ")
    }
}
