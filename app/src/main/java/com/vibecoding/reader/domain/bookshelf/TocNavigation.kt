package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind

/**
 * 目录当前项 / 上一章 / 下一章。
 * 支持电子书 char 偏移、PDF 页码，以及合集的 coll:{member}:{inner}。
 */
object TocNavigation {
    data class ChapterNav(
        val prev: TocEntry?,
        val next: TocEntry?,
        val current: TocEntry?
    )

    fun rank(position: String?, memberOrder: List<String> = emptyList()): Long? =
        rank(ReaderPosition.parse(position), memberOrder)

    fun rank(position: ReaderPosition?, memberOrder: List<String> = emptyList()): Long? {
        return when (position) {
            null -> null
            is ReaderPosition.Collection -> {
                val index = memberOrder.indexOf(position.memberId)
                if (index < 0) return null
                val inner = rank(position.inner, emptyList()) ?: 0L
                index * MEMBER_SPAN + inner
            }
            is ReaderPosition.PageIndex -> position.page.toLong()
            is ReaderPosition.CharOffset -> position.offset.toLong()
        }
    }

    fun displayPosition(current: String?, memberId: String?): String? {
        if (current.isNullOrBlank()) return current
        val parsed = ReaderPosition.parse(current) ?: return current
        if (parsed is ReaderPosition.Collection || memberId.isNullOrBlank()) return current
        return ReaderPosition.Collection(memberId, parsed).serialize()
    }

    fun memberOrderOf(toc: List<TocEntry>): List<String> {
        val ids = LinkedHashSet<String>()
        toc.forEach { entry ->
            val parsed = ReaderPosition.parse(entry.position)
            if (parsed is ReaderPosition.Collection) ids += parsed.memberId
        }
        return ids.toList()
    }

    fun resolveChapterNav(
        toc: List<TocEntry>,
        position: String?,
        memberOrder: List<String> = emptyList()
    ): ChapterNav {
        if (toc.isEmpty()) return ChapterNav(null, null, null)
        val order = memberOrder.ifEmpty { memberOrderOf(toc) }
        val currentRank = rank(position, order) ?: return ChapterNav(null, null, null)
        val chapters = toc.mapNotNull { entry ->
            if (entry.kind == TocKind.VOLUME) return@mapNotNull null
            val r = rank(entry.position, order) ?: return@mapNotNull null
            entry to r
        }.sortedBy { it.second }
        val starts = chapters.ifEmpty {
            toc.mapNotNull { entry ->
                val r = rank(entry.position, order) ?: return@mapNotNull null
                entry to r
            }.sortedBy { it.second }
        }
        if (starts.isEmpty()) return ChapterNav(null, null, null)
        var idx = starts.indexOfLast { it.second <= currentRank }
        if (idx < 0) idx = 0
        return ChapterNav(
            prev = starts.getOrNull(idx - 1)?.first,
            next = starts.getOrNull(idx + 1)?.first,
            current = starts.getOrNull(idx)?.first
        )
    }

    fun indexOfCurrent(toc: List<TocEntry>, position: String?, memberOrder: List<String> = emptyList()): Int {
        if (toc.isEmpty()) return 0
        val order = memberOrder.ifEmpty { memberOrderOf(toc) }
        val currentRank = rank(position, order) ?: return 0
        val starts = toc.mapNotNull { entry ->
            rank(entry.position, order)
        }
        if (starts.isEmpty()) return 0
        var idx = starts.indexOfLast { it <= currentRank }
        if (idx < 0) idx = 0
        return idx.coerceIn(0, toc.lastIndex)
    }

    private const val MEMBER_SPAN = 1_000_000_000L
}
