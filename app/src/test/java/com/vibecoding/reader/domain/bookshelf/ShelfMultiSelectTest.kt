package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfMultiSelectTest {

    private fun book(id: String, folderId: String? = null) = Book(
        id = id,
        title = "book-$id",
        format = BookFormat.TXT,
        localPath = "/books/$id/file.txt",
        addedAt = 1L,
        folderId = folderId
    )

    private fun folder(id: String, name: String = id) = BookFolder(
        id = id,
        name = name,
        addedAt = 1L
    )

    @Test
    fun enterSelectsTheLongPressedBook() {
        val state = ShelfMultiSelect.enter("a")
        assertTrue(state.active)
        assertEquals(setOf("a"), state.selectedIds)
        assertEquals(1, state.selectedCount)
    }

    @Test
    fun toggleAddsAndRemovesWhileActive() {
        var state = ShelfMultiSelect.enter("a")
        state = ShelfMultiSelect.toggle(state, "b")
        assertEquals(setOf("a", "b"), state.selectedIds)
        state = ShelfMultiSelect.toggle(state, "a")
        assertEquals(setOf("b"), state.selectedIds)
        assertTrue(state.active)
    }

    @Test
    fun toggleWhenInactiveEntersSelection() {
        val state = ShelfMultiSelect.toggle(ShelfMultiSelectState(), "c")
        assertTrue(state.active)
        assertEquals(setOf("c"), state.selectedIds)
    }

    @Test
    fun toggleSelectAllSelectsVisibleThenClears() {
        var state = ShelfMultiSelect.enter("a")
        state = ShelfMultiSelect.toggleSelectAll(state, listOf("a", "b", "c"))
        assertEquals(setOf("a", "b", "c"), state.selectedIds)
        assertTrue(ShelfMultiSelect.allVisibleSelected(state, listOf("a", "b", "c")))
        state = ShelfMultiSelect.toggleSelectAll(state, listOf("a", "b", "c"))
        assertTrue(state.active)
        assertTrue(state.selectedIds.isEmpty())
        assertFalse(ShelfMultiSelect.allVisibleSelected(state, listOf("a", "b", "c")))
    }

    @Test
    fun exitClearsModeAndSelection() {
        val state = ShelfMultiSelect.exit()
        assertFalse(state.active)
        assertTrue(state.selectedIds.isEmpty())
    }

    @Test
    fun pruneDropsMissingIdsButKeepsMode() {
        val state = ShelfMultiSelect.prune(
            ShelfMultiSelect.enter("a").let { ShelfMultiSelect.toggle(it, "gone") },
            availableIds = setOf("a", "b")
        )
        assertTrue(state.active)
        assertEquals(setOf("a"), state.selectedIds)
    }

    @Test
    fun renameAndSetCoverEnabledOnlyForSingleSelection() {
        val none = ShelfMultiSelectState(active = true, selectedIds = emptySet())
        val one = ShelfMultiSelect.enter("a")
        val many = ShelfMultiSelect.toggle(one, "b")

        assertFalse(ShelfMultiSelect.isActionEnabled(none, ShelfBookAction.RENAME))
        assertFalse(ShelfMultiSelect.isActionEnabled(none, ShelfBookAction.SET_COVER))
        assertEquals("请先选择书籍", ShelfMultiSelect.disabledReason(none, ShelfBookAction.RENAME))
        assertEquals("请先选择书籍", ShelfMultiSelect.disabledReason(none, ShelfBookAction.SET_COVER))

        assertTrue(ShelfMultiSelect.isActionEnabled(one, ShelfBookAction.RENAME))
        assertTrue(ShelfMultiSelect.isActionEnabled(one, ShelfBookAction.SET_COVER))
        assertNull(ShelfMultiSelect.disabledReason(one, ShelfBookAction.RENAME))

        assertFalse(ShelfMultiSelect.isActionEnabled(many, ShelfBookAction.RENAME))
        assertFalse(ShelfMultiSelect.isActionEnabled(many, ShelfBookAction.SET_COVER))
        assertEquals("重命名一次只能选择一本书", ShelfMultiSelect.disabledReason(many, ShelfBookAction.RENAME))
        assertEquals("设置封面一次只能选择一本书", ShelfMultiSelect.disabledReason(many, ShelfBookAction.SET_COVER))
    }

    @Test
    fun deleteAndMoveEnabledForOneOrMore() {
        val inactive = ShelfMultiSelectState()
        val none = ShelfMultiSelectState(active = true)
        val one = ShelfMultiSelect.enter("a")
        val many = ShelfMultiSelect.toggle(one, "b")

        assertFalse(ShelfMultiSelect.isActionEnabled(inactive, ShelfBookAction.DELETE))
        assertFalse(ShelfMultiSelect.isActionEnabled(none, ShelfBookAction.MOVE))
        assertTrue(ShelfMultiSelect.isActionEnabled(one, ShelfBookAction.DELETE))
        assertTrue(ShelfMultiSelect.isActionEnabled(many, ShelfBookAction.MOVE))
    }

    @Test
    fun moveTargetRejectsMissingFolderAndSelfId() {
        val folders = setOf("folder-a", "folder-b")
        val selected = setOf("book-1", "book-2")
        assertTrue(ShelfMultiSelect.isValidMoveTarget(null, folders, selected))
        assertTrue(ShelfMultiSelect.isValidMoveTarget("folder-a", folders, selected))
        assertFalse(ShelfMultiSelect.isValidMoveTarget("missing", folders, selected))
        assertFalse(ShelfMultiSelect.isValidMoveTarget("book-1", folders, selected))
    }

    @Test
    fun moveTargetsOfferRootAndOtherFoldersButNotCurrentOrSelf() {
        val books = listOf(book("book-1", folderId = "folder-a"))
        val folders = listOf(
            folder("folder-a", "A"),
            folder("folder-b", "B"),
            folder("book-1", "伪装成文件夹")
        )
        val targets = ShelfMultiSelect.moveTargets(folders, books, currentFolderId = "folder-a")
        assertEquals(listOf("移到根书架", "B"), targets.map { it.label })
        assertEquals(listOf(null, "folder-b"), targets.map { it.folderId })
    }

    @Test
    fun rootShelfMoveTargetsOmitRootWhenAllAlreadyThere() {
        val books = listOf(book("book-1"), book("book-2"))
        val folders = listOf(folder("folder-a", "A"))
        val targets = ShelfMultiSelect.moveTargets(folders, books, currentFolderId = null)
        assertEquals(listOf(ShelfMoveTarget("folder-a", "A")), targets)
    }

    @Test
    fun mergeEnabledOnlyForTwoPlainBooks() {
        val two = ShelfMultiSelectState(active = true, selectedIds = setOf("1", "2"))
        val books = listOf(book("1"), book("2"))
        assertTrue(ShelfMultiSelect.showMerge(two))
        assertTrue(ShelfMultiSelect.isActionEnabled(two, ShelfBookAction.MERGE, books))
        val withCollection = listOf(book("1"), book("2").copy(format = BookFormat.COLLECTION, localPath = ""))
        assertFalse(ShelfMultiSelect.isActionEnabled(two, ShelfBookAction.MERGE, withCollection))
        assertEquals(
            "已是合集的书不能再作为分卷合并",
            ShelfMultiSelect.disabledReason(two, ShelfBookAction.MERGE, withCollection)
        )
        val one = ShelfMultiSelectState(active = true, selectedIds = setOf("1"))
        assertFalse(ShelfMultiSelect.showMerge(one))
        assertFalse(ShelfMultiSelect.isActionEnabled(one, ShelfBookAction.MERGE, listOf(book("1"))))
    }

    @Test
    fun splitEnabledOnlyForSingleCollection() {
        val collection = book("c").copy(format = BookFormat.COLLECTION, localPath = "")
        val one = ShelfMultiSelectState(active = true, selectedIds = setOf("c"))
        assertTrue(ShelfMultiSelect.showSplit(one, listOf(collection)))
        assertTrue(ShelfMultiSelect.isActionEnabled(one, ShelfBookAction.SPLIT, listOf(collection)))
        assertFalse(ShelfMultiSelect.showSplit(one, listOf(book("c"))))
        assertFalse(ShelfMultiSelect.isActionEnabled(one, ShelfBookAction.SPLIT, listOf(book("c"))))
    }
}

class ShelfMovePickTest {

    private fun book(id: String, folderId: String? = null, title: String = "book-$id") = Book(
        id = id,
        title = title,
        format = BookFormat.TXT,
        localPath = "/books/$id/file.txt",
        addedAt = 1L,
        folderId = folderId
    )

    @Test
    fun beginStaysOnShelfUntilTargetChosen() {
        val state = ShelfMovePick.begin(listOf(book("a")))
        assertTrue(state.active)
        assertTrue(state.picking)
        assertFalse(state.confirming)
        assertNull(state.pendingTarget)
    }

    @Test
    fun proposingFolderAsksForConfirmAndDoesNotMoveYet() {
        val started = ShelfMovePick.begin(listOf(book("a")))
        val result = ShelfMovePick.propose(
            started,
            ShelfMoveTarget("folder-a", "小说"),
            existingFolderIds = setOf("folder-a")
        )
        val confirming = result as ProposeMoveResult.Confirming
        assertTrue(confirming.state.confirming)
        assertEquals("folder-a", confirming.state.pendingTarget?.folderId)
        assertEquals("小说", confirming.state.pendingTarget?.label)
        assertEquals(
            "确定要把「book-a」移入「小说」吗？",
            ShelfMovePick.confirmMessage(confirming.state)
        )
        // 取消确认后仍停留在点选，并不执行移动
        val back = ShelfMovePick.cancelConfirm(confirming.state)
        assertTrue(back.picking)
        assertNull(back.pendingTarget)
        assertEquals(listOf("a"), back.books.map { it.id })
    }

    @Test
    fun confirmMessageNamesRootShelf() {
        val started = ShelfMovePick.begin(listOf(book("a", folderId = "folder-a"), book("b", folderId = "folder-a")))
        val result = ShelfMovePick.propose(
            started,
            ShelfMoveTarget(null, ShelfMovePick.ROOT_LABEL),
            existingFolderIds = setOf("folder-a")
        ) as ProposeMoveResult.Confirming
        assertEquals("确定要把这 2 本书移到根书架吗？", ShelfMovePick.confirmMessage(result.state))
        assertTrue(ShelfMovePick.canOfferRoot(started.books))
    }

    @Test
    fun rejectCurrentFolderRootAndSelf() {
        val inFolder = listOf(book("a", folderId = "folder-a"))
        assertEquals(
            "已在该文件夹",
            ShelfMovePick.rejectReason("folder-a", inFolder, setOf("folder-a"))
        )
        assertEquals(
            "已在根书架",
            ShelfMovePick.rejectReason(null, listOf(book("a")), emptySet())
        )
        assertEquals(
            "不能把文件夹移进自身",
            ShelfMovePick.rejectReason("a", inFolder, setOf("folder-a"))
        )
        assertEquals(
            "无法移动到该位置",
            ShelfMovePick.rejectReason("missing", inFolder, setOf("folder-a"))
        )
        val rejected = ShelfMovePick.propose(
            ShelfMovePick.begin(inFolder),
            ShelfMoveTarget("folder-a", "A"),
            existingFolderIds = setOf("folder-a")
        ) as ProposeMoveResult.Rejected
        assertEquals("已在该文件夹", rejected.reason)
    }
}
