package com.vibecoding.reader.ui.bookshelf

import androidx.lifecycle.ViewModel
import com.vibecoding.reader.domain.bookshelf.ProposeMoveResult
import com.vibecoding.reader.domain.bookshelf.ShelfMovePick
import com.vibecoding.reader.domain.bookshelf.ShelfMovePickState
import com.vibecoding.reader.domain.bookshelf.ShelfMoveTarget
import com.vibecoding.reader.domain.model.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ShelfMovePickViewModel : ViewModel() {
    private val _state = MutableStateFlow(ShelfMovePickState())
    val state: StateFlow<ShelfMovePickState> = _state.asStateFlow()

    fun begin(books: List<Book>) {
        if (books.isEmpty()) return
        _state.value = ShelfMovePick.begin(books)
    }

    fun propose(target: ShelfMoveTarget, existingFolderIds: Set<String>): String? {
        return when (val result = ShelfMovePick.propose(_state.value, target, existingFolderIds)) {
            is ProposeMoveResult.Confirming -> {
                _state.value = result.state
                null
            }
            is ProposeMoveResult.Rejected -> result.reason
        }
    }

    fun proposeRoot(existingFolderIds: Set<String> = emptySet()): String? {
        return propose(ShelfMoveTarget(null, ShelfMovePick.ROOT_LABEL), existingFolderIds)
    }

    fun cancelConfirm() {
        _state.value = ShelfMovePick.cancelConfirm(_state.value)
    }

    fun exit() {
        _state.value = ShelfMovePick.exit()
    }
}
