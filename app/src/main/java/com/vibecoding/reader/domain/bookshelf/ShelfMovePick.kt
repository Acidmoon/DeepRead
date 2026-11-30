package com.vibecoding.reader.domain.bookshelf

import com.vibecoding.reader.domain.model.Book

/**
 * 「移动至」：先留在书架页点选目标文件夹，再弹出确认框，确认后才真正移动。
 */
data class ShelfMovePickState(
    val books: List<Book> = emptyList(),
    val pendingTarget: ShelfMoveTarget? = null
) {
    val active: Boolean get() = books.isNotEmpty()
    val picking: Boolean get() = active && pendingTarget == null
    val confirming: Boolean get() = active && pendingTarget != null
}

sealed class ProposeMoveResult {
    data class Confirming(val state: ShelfMovePickState) : ProposeMoveResult()
    data class Rejected(val reason: String) : ProposeMoveResult()
}

object ShelfMovePick {

    const val ROOT_LABEL = "根书架"

    fun begin(books: List<Book>): ShelfMovePickState {
        require(books.isNotEmpty()) { "请先选择书籍" }
        return ShelfMovePickState(books = books, pendingTarget = null)
    }

    fun exit(): ShelfMovePickState = ShelfMovePickState()

    fun cancelConfirm(state: ShelfMovePickState): ShelfMovePickState =
        state.copy(pendingTarget = null)

    fun rejectReason(
        targetFolderId: String?,
        books: List<Book>,
        existingFolderIds: Set<String>
    ): String? {
        val selectedIds = books.map { it.id }.toSet()
        if (!ShelfMultiSelect.isValidMoveTarget(targetFolderId, existingFolderIds, selectedIds)) {
            return if (targetFolderId != null && targetFolderId in selectedIds) {
                "不能把文件夹移进自身"
            } else {
                "无法移动到该位置"
            }
        }
        if (targetFolderId == null) {
            if (books.all { it.folderId == null }) return "已在根书架"
        } else if (books.all { it.folderId == targetFolderId }) {
            return "已在该文件夹"
        }
        return null
    }

    fun canOfferRoot(books: List<Book>): Boolean =
        rejectReason(null, books, emptySet()) == null

    fun propose(
        state: ShelfMovePickState,
        target: ShelfMoveTarget,
        existingFolderIds: Set<String>
    ): ProposeMoveResult {
        if (!state.active) return ProposeMoveResult.Rejected("请先选择书籍")
        val reason = rejectReason(target.folderId, state.books, existingFolderIds)
        if (reason != null) return ProposeMoveResult.Rejected(reason)
        val normalized = if (target.folderId == null) {
            target.copy(label = target.label.ifBlank { ROOT_LABEL })
        } else {
            target
        }
        return ProposeMoveResult.Confirming(state.copy(pendingTarget = normalized))
    }

    fun confirmMessage(state: ShelfMovePickState): String? {
        val target = state.pendingTarget ?: return null
        val books = state.books
        if (books.isEmpty()) return null
        val what = if (books.size == 1) "「${books.first().title}」" else "这 ${books.size} 本书"
        return if (target.folderId == null) {
            "确定要把${what}移到${target.label}吗？"
        } else {
            "确定要把${what}移入「${target.label}」吗？"
        }
    }
}
