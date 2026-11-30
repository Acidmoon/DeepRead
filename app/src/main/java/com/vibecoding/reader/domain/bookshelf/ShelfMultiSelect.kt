package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder

/**
 * 书架多选纯逻辑：进入/退出、勾选、操作是否可用、移动目标校验。
 */
data class ShelfMultiSelectState(
    val active: Boolean = false,
    val selectedIds: Set<String> = emptySet()
) {
    val selectedCount: Int get() = selectedIds.size
}

enum class ShelfBookAction {
    RENAME,
    SET_COVER,
    DELETE,
    MOVE,
    MERGE,
    SPLIT
}

data class ShelfMoveTarget(
    val folderId: String?,
    val label: String
)

object ShelfMultiSelect {

    fun enter(bookId: String): ShelfMultiSelectState =
        enterWith(setOf(bookId))

    fun enterWith(ids: Set<String>): ShelfMultiSelectState =
        ShelfMultiSelectState(active = true, selectedIds = ids)

    fun toggle(state: ShelfMultiSelectState, bookId: String): ShelfMultiSelectState {
        if (!state.active) return enter(bookId)
        val next = if (bookId in state.selectedIds) {
            state.selectedIds - bookId
        } else {
            state.selectedIds + bookId
        }
        return state.copy(selectedIds = next)
    }

    fun setSelected(
        state: ShelfMultiSelectState,
        ids: Collection<String>
    ): ShelfMultiSelectState {
        if (!state.active) return state
        return state.copy(selectedIds = ids.toSet())
    }

    fun toggleSelectAll(
        state: ShelfMultiSelectState,
        visibleBookIds: Collection<String>
    ): ShelfMultiSelectState {
        if (!state.active) return state
        val visible = visibleBookIds.toSet()
        return if (visible.isNotEmpty() && visible.all { it in state.selectedIds }) {
            state.copy(selectedIds = emptySet())
        } else {
            state.copy(selectedIds = visible)
        }
    }

    fun allVisibleSelected(
        state: ShelfMultiSelectState,
        visibleBookIds: Collection<String>
    ): Boolean {
        val visible = visibleBookIds.toSet()
        return state.active && visible.isNotEmpty() && visible.all { it in state.selectedIds }
    }

    fun exit(): ShelfMultiSelectState = ShelfMultiSelectState()

    /**
     * 去掉已经不存在的书籍 id；不因搜索过滤而清掉仍在书架上的选择。
     */
    fun prune(state: ShelfMultiSelectState, availableIds: Set<String>): ShelfMultiSelectState {
        if (!state.active) return state
        return state.copy(selectedIds = state.selectedIds.intersect(availableIds))
    }

    fun isActionEnabled(
        state: ShelfMultiSelectState,
        action: ShelfBookAction,
        selectedBooks: List<Book> = emptyList()
    ): Boolean {
        if (!state.active) return false
        return when (action) {
            ShelfBookAction.RENAME, ShelfBookAction.SET_COVER -> state.selectedCount == 1
            ShelfBookAction.DELETE, ShelfBookAction.MOVE -> state.selectedCount >= 1
            ShelfBookAction.MERGE -> BookCollection.canMerge(selectedBooks)
            ShelfBookAction.SPLIT -> BookCollection.canSplit(selectedBooks)
        }
    }

    fun showMerge(state: ShelfMultiSelectState): Boolean =
        state.active && state.selectedCount >= 2

    fun showSplit(state: ShelfMultiSelectState, selectedBooks: List<Book>): Boolean =
        state.active && BookCollection.canSplit(selectedBooks)

    fun disabledReason(
        state: ShelfMultiSelectState,
        action: ShelfBookAction,
        selectedBooks: List<Book> = emptyList()
    ): String? {
        if (isActionEnabled(state, action, selectedBooks)) return null
        if (!state.active || state.selectedCount == 0) return "请先选择书籍"
        return when (action) {
            ShelfBookAction.RENAME -> "重命名一次只能选择一本书"
            ShelfBookAction.SET_COVER -> "设置封面一次只能选择一本书"
            ShelfBookAction.DELETE, ShelfBookAction.MOVE -> "请先选择书籍"
            ShelfBookAction.MERGE -> BookCollection.mergeBlockReason(selectedBooks)
                ?: "至少选择两本书才能合并"
            ShelfBookAction.SPLIT -> "只能拆分一本虚拟合集"
        }
    }

    /**
     * 移动目标是应用内文件夹或根书架，不能把书移进自身（书 id），也不能指向不存在的文件夹。
     */
    fun isValidMoveTarget(
        targetFolderId: String?,
        existingFolderIds: Set<String>,
        selectedBookIds: Set<String>
    ): Boolean {
        if (targetFolderId == null) return true
        if (targetFolderId in selectedBookIds) return false
        return targetFolderId in existingFolderIds
    }

    fun moveTargets(
        folders: List<BookFolder>,
        selectedBooks: List<Book>,
        currentFolderId: String?
    ): List<ShelfMoveTarget> {
        val selectedIds = selectedBooks.map { it.id }.toSet()
        val existingIds = folders.map { it.id }.toSet()
        val targets = mutableListOf<ShelfMoveTarget>()
        val anyInFolder = selectedBooks.any { it.folderId != null }
        if (currentFolderId != null || anyInFolder) {
            if (isValidMoveTarget(null, existingIds, selectedIds)) {
                targets += ShelfMoveTarget(null, "移到根书架")
            }
        }
        folders.forEach { folder ->
            if (folder.id == currentFolderId) return@forEach
            if (isValidMoveTarget(folder.id, existingIds, selectedIds)) {
                targets += ShelfMoveTarget(folder.id, folder.name)
            }
        }
        return targets
    }
}
