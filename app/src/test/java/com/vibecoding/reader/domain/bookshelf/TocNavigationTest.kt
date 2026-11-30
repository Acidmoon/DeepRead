package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TocNavigationTest {

    @Test
    fun collectionTocJumpsAcrossVolumesInDictionaryOrder() {
        val members = listOf("vol-a", "vol-b")
        val toc = listOf(
            TocEntry("上册", "coll:vol-a:page:0", 0, TocKind.VOLUME),
            TocEntry("开篇", "coll:vol-a:page:1", 1, TocKind.CHAPTER),
            TocEntry("下册", "coll:vol-b:page:0", 0, TocKind.VOLUME),
            TocEntry("结局", "coll:vol-b:page:2", 1, TocKind.CHAPTER)
        )
        val atStart = TocNavigation.resolveChapterNav(toc, "coll:vol-a:page:1", members)
        assertEquals("开篇", atStart.current?.title)
        assertEquals("结局", atStart.next?.title)
        assertNull(atStart.prev)

        val atEnd = TocNavigation.resolveChapterNav(toc, "coll:vol-b:page:2", members)
        assertEquals("结局", atEnd.current?.title)
        assertEquals("开篇", atEnd.prev?.title)
        assertNull(atEnd.next)

        assertEquals(3, TocNavigation.indexOfCurrent(toc, "coll:vol-b:page:2", members))
    }

    @Test
    fun pdfPagesUsePageIndexNotCharOffset() {
        val toc = listOf(
            TocEntry("封面", "page:0", 0, TocKind.CHAPTER),
            TocEntry("正文", "page:5", 0, TocKind.CHAPTER)
        )
        val nav = TocNavigation.resolveChapterNav(toc, "page:5")
        assertEquals("正文", nav.current?.title)
        assertEquals("封面", nav.prev?.title)
    }
}
