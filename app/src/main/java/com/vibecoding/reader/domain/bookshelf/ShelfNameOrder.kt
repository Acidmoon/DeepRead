package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.ShelfItem
import java.text.Collator
import java.util.Locale

/**
 * 书架入口名称的中文字典序（[Locale.CHINA]）。
 * 用于「我的书架」和文件夹页；最近阅读仍按打开时间，不走这里。
 */
object ShelfNameOrder {
    private val collator: Collator = Collator.getInstance(Locale.CHINA).apply {
        strength = Collator.SECONDARY
    }

    fun compare(a: String, b: String): Int = collator.compare(a, b)

    fun nameOf(item: ShelfItem): String = when (item) {
        is ShelfItem.Folder -> item.folder.name
        is ShelfItem.BookItem -> item.book.title
    }

    fun idOf(item: ShelfItem): String = when (item) {
        is ShelfItem.Folder -> item.folder.id
        is ShelfItem.BookItem -> item.book.id
    }

    fun compareItems(a: ShelfItem, b: ShelfItem): Int {
        val byName = compare(nameOf(a), nameOf(b))
        if (byName != 0) return byName
        return idOf(a).compareTo(idOf(b))
    }

    fun <T> sortByName(items: List<T>, name: (T) -> String, id: (T) -> String): List<T> =
        items.sortedWith { a, b ->
            val c = compare(name(a), name(b))
            if (c != 0) c else id(a).compareTo(id(b))
        }

    fun sortItems(items: List<ShelfItem>): List<ShelfItem> =
        items.sortedWith(::compareItems)
}
