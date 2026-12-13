package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.ShelfItem
import java.text.Collator
import java.util.Locale

/**
 * 书架入口名称的中文字典序（[Locale.CHINA]）。
 * 用于「我的书架」和文件夹页；最近阅读仍按打开时间，不走这里。
 */
object ShelfNameOrder {
    private val collatorLocal: ThreadLocal<Collator> = ThreadLocal.withInitial {
        Collator.getInstance(Locale.CHINA).apply {
            strength = Collator.SECONDARY
        }
    }

    fun compare(a: String, b: String): Int {
        if (a == b) return 0
        val collator = collatorLocal.get()!!
        var ia = 0
        var ib = 0
        var numericTie = 0

        while (ia < a.length && ib < b.length) {
            val digitA = a[ia].isAsciiDigit()
            val digitB = b[ib].isAsciiDigit()
            val endA = chunkEnd(a, ia, digitA)
            val endB = chunkEnd(b, ib, digitB)

            val cmp = if (digitA && digitB) {
                val c = compareNumeric(a, ia, endA, b, ib, endB)
                if (c == 0 && numericTie == 0) {
                    numericTie = (endA - ia).compareTo(endB - ib)
                }
                c
            } else {
                collator.compare(a.substring(ia, endA), b.substring(ib, endB))
            }
            if (cmp != 0) return cmp
            ia = endA
            ib = endB
        }

        if (ia < a.length) return 1
        if (ib < b.length) return -1
        return numericTie
    }

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

    private fun chunkEnd(s: String, start: Int, digits: Boolean): Int {
        var i = start + 1
        while (i < s.length && s[i].isAsciiDigit() == digits) {
            i++
        }
        return i
    }

    private fun compareNumeric(
        a: String,
        startA: Int,
        endA: Int,
        b: String,
        startB: Int,
        endB: Int
    ): Int {
        var pa = startA
        while (pa < endA && a[pa] == '0') pa++
        var pb = startB
        while (pb < endB && b[pb] == '0') pb++

        val lenA = endA - pa
        val lenB = endB - pb
        if (lenA != lenB) return lenA.compareTo(lenB)

        for (offset in 0 until lenA) {
            val diff = a[pa + offset].compareTo(b[pb + offset])
            if (diff != 0) return diff
        }
        return 0
    }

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
