package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfNameOrderTest {

    @Test
    fun chineseDictionaryOrderNotImportTime() {
        val later = book("z", "张三的教程", addedAt = 9_000L)
        val earlier = book("a", "阿Q正传", addedAt = 1L)
        val mid = book("b", "边城", addedAt = 5_000L)
        val items = listOf(
            ShelfItem.BookItem(later),
            ShelfItem.BookItem(mid),
            ShelfItem.BookItem(earlier)
        )
        val sorted = ShelfNameOrder.sortItems(items).map { ShelfNameOrder.nameOf(it) }
        assertEquals(listOf("阿Q正传", "边城", "张三的教程"), sorted)
    }

    @Test
    fun foldersAndBooksMixByName() {
        val folder = BookFolder(id = "f1", name = "边城手稿", addedAt = 1, updatedAt = 99)
        val bookA = book("b1", "阿Q正传")
        val bookC = book("b2", "骆驼祥子")
        val items = listOf(
            ShelfItem.BookItem(bookC),
            ShelfItem.Folder(folder, bookCount = 2, previewCoverPaths = emptyList()),
            ShelfItem.BookItem(bookA)
        )
        val sorted = ShelfNameOrder.sortItems(items).map { ShelfNameOrder.nameOf(it) }
        assertEquals(listOf("阿Q正传", "边城手稿", "骆驼祥子"), sorted)
    }

    @Test
    fun sameNameFallsBackToId() {
        val a = book("id-2", "同名")
        val b = book("id-1", "同名")
        val sorted = ShelfNameOrder.sortItems(
            listOf(ShelfItem.BookItem(a), ShelfItem.BookItem(b))
        )
        assertEquals("id-1", (sorted[0] as ShelfItem.BookItem).book.id)
        assertEquals("id-2", (sorted[1] as ShelfItem.BookItem).book.id)
    }

    @Test
    fun punctuationAndNumbersSortConsistently() {
        val names = listOf("第10卷", "第2卷", "第1卷", "附录")
        val sorted = names.sortedWith(ShelfNameOrder::compare)
        assertEquals(listOf("第1卷", "第2卷", "第10卷", "附录"), sorted)
        assertTrue(ShelfNameOrder.compare("第2卷", "第10卷") < 0)
        assertTrue(ShelfNameOrder.compare("第1卷", "第2卷") < 0)
        assertEquals(0, ShelfNameOrder.compare("边城", "边城"))
        assertTrue(ShelfNameOrder.compare("第2卷", "第02卷") != 0)
    }

    private fun book(id: String, title: String, addedAt: Long = 1L) = Book(
        id = id,
        title = title,
        format = BookFormat.PDF,
        sourceUri = "content://$id",
        localPath = "/tmp/$id.pdf",
        addedAt = addedAt,
        updatedAt = addedAt
    )
}
