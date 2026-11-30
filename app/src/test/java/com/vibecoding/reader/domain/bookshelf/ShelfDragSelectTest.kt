package com.vibecoding.reader.domain.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfDragSelectTest {

    private fun books(vararg ids: String) = ids.map { ShelfDragSelect.Card(it, selectable = true) }

    private fun mixed(): List<ShelfDragSelect.Card> = listOf(
        ShelfDragSelect.Card("a", true),
        ShelfDragSelect.Card("folder-1", false),
        ShelfDragSelect.Card("b", true),
        ShelfDragSelect.Card("c", true),
        ShelfDragSelect.Card("folder-2", false),
        ShelfDragSelect.Card("d", true)
    )

    @Test
    fun verticalDragInThreeColumnGridDoesNotSelectCellsNotSlidOver() {
        //  0 1 2
        //  3 4 5
        val indices = ShelfDragSelect.visualIndices(anchor = 0, current = 3, columns = 3, count = 6)
        assertEquals(listOf(0, 3), indices)
        val selected = ShelfDragSelect.selectionAfterDrag(
            baseSelected = setOf("a"),
            cards = books("a", "b", "c", "d", "e", "f"),
            columns = 3,
            anchorIndex = 0,
            currentIndex = 3
        )
        assertEquals(setOf("a", "d"), selected)
    }

    @Test
    fun horizontalDragSelectsOnlyTheSlidRow() {
        val indices = ShelfDragSelect.visualIndices(anchor = 3, current = 5, columns = 3, count = 6)
        assertEquals(listOf(3, 4, 5), indices)
    }

    @Test
    fun diagonalRangeIsTheVisualRectangleNotLinearIndices() {
        // 从 0 滑到 4：矩形是 (0,0)-(1,1) → 0,1,3,4，不含未进入矩形的 2
        val indices = ShelfDragSelect.visualIndices(anchor = 0, current = 4, columns = 3, count = 6)
        assertEquals(listOf(0, 1, 3, 4), indices)
        assertTrue(2 !in indices)
        assertTrue(5 !in indices)
    }

    @Test
    fun reverseDragShrinksTheSessionRangeButKeepsBaseSelection() {
        val cards = books("a", "b", "c", "d", "e", "f")
        val base = setOf("a", "x") // x 是本次拖选前已勾选、且不在当前网格范围内的项
        val down = ShelfDragSelect.selectionAfterDrag(base, cards, 3, 0, 5)
        assertEquals(setOf("a", "x", "b", "c", "d", "e", "f"), down)
        val back = ShelfDragSelect.selectionAfterDrag(base, cards, 3, 0, 0)
        assertEquals(setOf("a", "x"), back)
        val mid = ShelfDragSelect.selectionAfterDrag(base, cards, 3, 0, 3)
        assertEquals(setOf("a", "x", "d"), mid)
    }

    @Test
    fun edgeScrollExtendsRangeToTheNewItemUnderThePointer() {
        val cards = books("a", "b", "c", "d", "e", "f", "g", "h", "i")
        val base = setOf("a")
        val before = ShelfDragSelect.selectionAfterDrag(base, cards, 3, 0, 3)
        assertEquals(setOf("a", "d"), before)
        val after = ShelfDragSelect.selectionAfterScroll(base, cards, 3, 0, 6)
        assertEquals(setOf("a", "d", "g"), after)
        assertTrue(after.containsAll(before))
    }

    @Test
    fun foldersOccupyCellsButAreNotSelectedAndHiddenMembersAreAbsent() {
        val cards = mixed()
        // 3 列：0a 1folder 2b / 3c 4folder 5d
        // 从 a 滑到 d（0→5）矩形覆盖全部可见格，但只选书
        val selected = ShelfDragSelect.selectionAfterDrag(emptySet(), cards, 3, 0, 5)
        assertEquals(setOf("a", "b", "c", "d"), selected)
        assertTrue("folder-1" !in selected)
        assertTrue("folder-2" !in selected)
        // 隐藏的合集分卷不在可见 cards 里，不会被选中
        assertTrue("hidden-member" !in selected)
    }

    @Test
    fun hitTestUsesVisualBoundsNotIndexOrderAndIgnoresGaps() {
        val cells = listOf(
            ShelfDragSelect.CellBounds(0, 0f, 0f, 10f, 10f),
            ShelfDragSelect.CellBounds(1, 14f, 0f, 24f, 10f),
            ShelfDragSelect.CellBounds(2, 0f, 14f, 10f, 24f)
        )
        assertEquals(0, ShelfDragSelect.hitIndex(cells, 5f, 5f))
        assertEquals(2, ShelfDragSelect.hitIndex(cells, 5f, 15f))
        assertNull(ShelfDragSelect.hitIndex(cells, 12f, 5f)) // 间距
        assertNull(ShelfDragSelect.hitIndex(cells, 5f, 12f))
        // 命中第 2 格，不是按下标把中间的格子算进去
        assertEquals(1, ShelfDragSelect.hitIndex(cells, 20f, 5f))
    }
}
