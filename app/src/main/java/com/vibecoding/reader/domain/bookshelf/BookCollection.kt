package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind

/**
 * 虚拟合集：把多本已入库的书收成一条书架入口，不拼接、不覆盖、不删除源文件。
 */
object BookCollection {
    const val MIN_MEMBERS = 2

    fun startPosition(format: BookFormat): String =
        if (format.isEbook) "char:0" else "page:0"

    fun collectionPosition(memberId: String, inner: String): String {
        val parsed = ReaderPosition.parse(inner) ?: ReaderPosition.PageIndex(0)
        val safeInner = if (parsed is ReaderPosition.Collection) parsed.inner else parsed
        return ReaderPosition.Collection(memberId, safeInner).serialize()
    }

    fun sortMembers(books: List<Book>): List<Book> =
        ShelfNameOrder.sortByName(books, name = { it.title }, id = { it.id })

    /**
     * 可否作为分卷合并。选中文件夹不会走到这里；已是合集或已属于合集的书不能再合。
     * 返回 null 表示可以合并。
     */
    fun mergeBlockReason(books: List<Book>): String? {
        if (books.size < MIN_MEMBERS) return "至少选择两本书才能合并"
        if (books.any { it.format == BookFormat.COLLECTION }) {
            return "已是合集的书不能再作为分卷合并"
        }
        if (books.any { it.collectionId != null }) {
            return "已经属于合集的书不能再合并"
        }
        return null
    }

    fun canMerge(books: List<Book>): Boolean = mergeBlockReason(books) == null

    fun canSplit(books: List<Book>): Boolean =
        books.size == 1 && books[0].format == BookFormat.COLLECTION

    /**
     * 合集默认名：公共标题前缀；没有可用前缀时用「合集」。
     */
    fun defaultTitle(books: List<Book>): String {
        val titles = sortMembers(books).map { it.title.trim() }.filter { it.isNotEmpty() }
        if (titles.isEmpty()) return "合集"
        val prefix = commonPrefix(titles)
            .trim { it <= ' ' || it in ".-_—－（(【[" }
            .trim()
        return prefix.ifBlank { "合集" }
    }

    fun nextMember(members: List<Book>, currentId: String): Book? {
        val ordered = sortMembers(members)
        val idx = ordered.indexOfFirst { it.id == currentId }
        if (idx < 0) return ordered.firstOrNull()
        return ordered.getOrNull(idx + 1)
    }

    fun previousMember(members: List<Book>, currentId: String): Book? {
        val ordered = sortMembers(members)
        val idx = ordered.indexOfFirst { it.id == currentId }
        if (idx <= 0) return null
        return ordered.getOrNull(idx - 1)
    }

    /**
     * 目录：各分卷作为卷标题按字典序排列，分卷自身目录（PDF 书签、TXT 章节等）嵌套其下。
     * 点目录项即可跳到对应分卷的位置。
     */
    fun mergeToc(members: List<Book>, memberTocs: Map<String, List<TocEntry>>): List<TocEntry> {
        return sortMembers(members).flatMap { member ->
            val volumePos = collectionPosition(member.id, startPosition(member.format))
            val volume = TocEntry(
                title = member.title,
                position = volumePos,
                level = 0,
                kind = TocKind.VOLUME
            )
            val nested = (memberTocs[member.id] ?: emptyList()).map { entry ->
                entry.copy(
                    position = collectionPosition(member.id, entry.position),
                    level = entry.level + 1
                )
            }
            listOf(volume) + nested
        }
    }

    /**
     * 整部合集进度：各分卷等权。已读完的分卷计 1，当前分卷用其自身进度，后面的计 0。
     */
    fun overallProgress(members: List<Book>, currentId: String, currentProgress: Float): Float {
        val ordered = sortMembers(members)
        if (ordered.isEmpty()) return 0f
        val idx = ordered.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        val done = idx.toFloat()
        val current = currentProgress.coerceIn(0f, 1f)
        return ((done + current) / ordered.size).coerceIn(0f, 1f)
    }

    /**
     * 打开合集时落到哪一分卷：优先上次记住的分卷，否则第一本。
     */
    fun resolveOpenMember(members: List<Book>, lastPosition: String?): Book? {
        val ordered = sortMembers(members)
        val parsed = ReaderPosition.parse(lastPosition)
        if (parsed is ReaderPosition.Collection) {
            ordered.firstOrNull { it.id == parsed.memberId }?.let { return it }
        }
        return ordered.firstOrNull()
    }

    fun innerPositionOf(lastPosition: String?, member: Book): String {
        val parsed = ReaderPosition.parse(lastPosition)
        if (parsed is ReaderPosition.Collection && parsed.memberId == member.id) {
            return parsed.inner.serialize()
        }
        return member.lastPosition.ifBlank { startPosition(member.format) }
    }

    private fun commonPrefix(titles: List<String>): String {
        if (titles.isEmpty()) return ""
        var prefix = titles[0]
        for (t in titles.drop(1)) {
            val max = minOf(prefix.length, t.length)
            var i = 0
            while (i < max && prefix[i] == t[i]) i++
            prefix = prefix.substring(0, i)
            if (prefix.isEmpty()) return ""
        }
        return prefix
    }
}
