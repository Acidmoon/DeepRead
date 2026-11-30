package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookCollectionTest {

    private val a = book("a", "阿Q正传 上", BookFormat.PDF)
    private val b = book("b", "阿Q正传 下", BookFormat.PDF)
    private val txt = book("t", "阿Q正传 附录", BookFormat.TXT)
    private val collection = book("c", "阿Q正传", BookFormat.COLLECTION, localPath = "")

    @Test
    fun membersSortByChineseDictionaryOrderNotId() {
        val lateId = book("zzz", "边城", BookFormat.PDF)
        val earlyId = book("aaa", "阿Q正传", BookFormat.PDF)
        val mid = book("mmm", "骆驼祥子", BookFormat.PDF)
        val ordered = BookCollection.sortMembers(listOf(lateId, mid, earlyId)).map { it.title }
        assertEquals(listOf("阿Q正传", "边城", "骆驼祥子"), ordered)
    }

    @Test
    fun mergeRequiresAtLeastTwoPlainBooks() {
        assertNotNull(BookCollection.mergeBlockReason(listOf(a)))
        assertNull(BookCollection.mergeBlockReason(listOf(a, b)))
        assertNull(BookCollection.mergeBlockReason(listOf(a, txt)))
        assertEquals(
            "已是合集的书不能再作为分卷合并",
            BookCollection.mergeBlockReason(listOf(a, collection))
        )
        val already = a.copy(collectionId = "c")
        assertEquals(
            "已经属于合集的书不能再合并",
            BookCollection.mergeBlockReason(listOf(already, b))
        )
        assertFalse(BookCollection.canSplit(listOf(a, b)))
        assertTrue(BookCollection.canSplit(listOf(collection)))
    }

    @Test
    fun defaultTitleUsesCommonPrefix() {
        assertEquals("阿Q正传", BookCollection.defaultTitle(listOf(a, b, txt)))
        val mixed = listOf(book("1", "漫画01", BookFormat.PDF), book("2", "教程A", BookFormat.PDF))
        assertEquals("合集", BookCollection.defaultTitle(mixed))
    }

    @Test
    fun mergeTocNestsVolumeChaptersAndJumpTargetsCollectionPositions() {
        val tocs = mapOf(
            a.id to listOf(TocEntry("封面", "page:0", level = 0, kind = TocKind.CHAPTER)),
            b.id to listOf(TocEntry("结局", "page:3", level = 0, kind = TocKind.CHAPTER)),
            txt.id to listOf(TocEntry("后记", "char:10", level = 0, kind = TocKind.CHAPTER))
        )
        val toc = BookCollection.mergeToc(listOf(b, txt, a), tocs)
        val volumeTitles = toc.filter { it.kind == TocKind.VOLUME }.map { it.title }
        assertEquals(BookCollection.sortMembers(listOf(b, txt, a)).map { it.title }, volumeTitles)
        assertTrue(toc.any { it.title == "封面" && it.level == 1 })
        val cover = toc.first { it.title == "封面" }
        val parsed = ReaderPosition.parse(cover.position) as ReaderPosition.Collection
        assertEquals(a.id, parsed.memberId)
        assertEquals(ReaderPosition.PageIndex(0), parsed.inner)
        val afterword = toc.first { it.title == "后记" }
        val after = ReaderPosition.parse(afterword.position) as ReaderPosition.Collection
        assertEquals(txt.id, after.memberId)
        assertEquals(ReaderPosition.CharOffset(10), after.inner)
    }

    @Test
    fun overallProgressIsEqualWeightAcrossVolumes() {
        val members = listOf(a, b) // 上 then 下 after sort? 上 before 下
        val ordered = BookCollection.sortMembers(members)
        val first = ordered[0]
        val second = ordered[1]
        assertEquals(0.25f, BookCollection.overallProgress(members, first.id, 0.5f), 0.001f)
        assertEquals(0.75f, BookCollection.overallProgress(members, second.id, 0.5f), 0.001f)
        assertEquals(1f, BookCollection.overallProgress(members, second.id, 1f), 0.001f)
    }

    @Test
    fun continuousReadingUsesDictionaryNextVolume() {
        val ordered = BookCollection.sortMembers(listOf(b, txt, a))
        val first = ordered[0]
        val second = ordered[1]
        val third = ordered[2]
        assertEquals(second.id, BookCollection.nextMember(listOf(b, txt, a), first.id)?.id)
        assertEquals(third.id, BookCollection.nextMember(listOf(b, txt, a), second.id)?.id)
        assertNull(BookCollection.nextMember(listOf(b, txt, a), third.id))
        assertEquals(second.id, BookCollection.previousMember(listOf(b, txt, a), third.id)?.id)
    }

    @Test
    fun resolveOpenMemberRemembersVolumeAndInnerPosition() {
        val last = BookCollection.collectionPosition(b.id, "page:7")
        val opened = BookCollection.resolveOpenMember(listOf(a, b), last)
        assertEquals(b.id, opened?.id)
        assertEquals("page:7", BookCollection.innerPositionOf(last, b))
        assertEquals("page:0", BookCollection.innerPositionOf(last, a))
    }

    @Test
    fun collectionIsVirtualAndDoesNotNeedASourceFilePath() {
        assertEquals("", collection.localPath)
        assertEquals(BookFormat.COLLECTION, collection.format)
        // 拆分只清理合集行与分卷归属，不改动源路径
        val members = listOf(a.copy(collectionId = "c"), b.copy(collectionId = "c"))
        assertEquals("/tmp/a.pdf", members[0].localPath)
        assertEquals("/tmp/b.pdf", members[1].localPath)
    }

    private fun book(
        id: String,
        title: String,
        format: BookFormat,
        localPath: String = "/tmp/$id.pdf",
        collectionId: String? = null
    ) = Book(
        id = id,
        title = title,
        format = format,
        sourceUri = "content://$id",
        localPath = localPath,
        addedAt = 1L,
        updatedAt = 1L,
        collectionId = collectionId
    )
}
