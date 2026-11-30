package com.vibecoding.reader.domain.bookshelf

/**
 * 书架网格「按住拖选」的纯逻辑：按视觉格子命中，而不是按数据下标连成一段。
 *
 * 例如 3 列网格中从第 0 格垂直滑到第 3 格，只应选中同一列的两格，
 * 不能把中间没滑到的第 1、2 格也算进去。
 */
object ShelfDragSelect {

    data class Card(
        val id: String,
        val selectable: Boolean
    )

    data class CellBounds(
        val index: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        fun contains(x: Float, y: Float): Boolean =
            x >= left && x < right && y >= top && y < bottom
    }

    /**
     * 锚点格与当前格形成的视觉矩形范围内的下标（含两端）。
     * 反向滑动时把 [current] 移回锚点一侧，范围会收缩。
     */
    fun visualIndices(anchor: Int, current: Int, columns: Int, count: Int): List<Int> {
        if (columns <= 0 || count <= 0) return emptyList()
        val a = anchor.coerceIn(0, count - 1)
        val c = current.coerceIn(0, count - 1)
        val minRow = minOf(a / columns, c / columns)
        val maxRow = maxOf(a / columns, c / columns)
        val minCol = minOf(a % columns, c % columns)
        val maxCol = maxOf(a % columns, c % columns)
        val out = ArrayList<Int>()
        for (row in minRow..maxRow) {
            for (col in minCol..maxCol) {
                val index = row * columns + col
                if (index < count) out += index
            }
        }
        return out
    }

    /**
     * 本次拖选结果 = 按下时已选中的集合（[baseSelected]，含锚点）
     * 并上当前视觉范围内的可选卡片。范围外、且不在基数里的项不会保留，
     * 因此反向滑动会缩回本次新选中的项。不可选的文件夹格只占位，不会入选。
     */
    fun selectionAfterDrag(
        baseSelected: Set<String>,
        cards: List<Card>,
        columns: Int,
        anchorIndex: Int,
        currentIndex: Int
    ): Set<String> {
        if (cards.isEmpty()) return baseSelected
        val inRange = visualIndices(anchorIndex, currentIndex, columns, cards.size)
            .map { cards[it] }
            .filter { it.selectable }
            .map { it.id }
            .toSet()
        return baseSelected + inRange
    }

    /** 命中指针所在的可见卡片；落在间距或空白处返回 null。 */
    fun hitIndex(cells: List<CellBounds>, x: Float, y: Float): Int? =
        cells.firstOrNull { it.contains(x, y) }?.index

    /**
     * 边缘自动滚动后，指针仍在原视口坐标，当前命中格可能变成更远的下标。
     * 范围按新的当前格扩展或收缩，与手动滑到该格相同。
     */
    fun selectionAfterScroll(
        baseSelected: Set<String>,
        cards: List<Card>,
        columns: Int,
        anchorIndex: Int,
        currentIndex: Int
    ): Set<String> = selectionAfterDrag(baseSelected, cards, columns, anchorIndex, currentIndex)
}
