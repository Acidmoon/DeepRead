package com.vibecoding.reader.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelect
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelectState
import com.vibecoding.reader.domain.model.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RecentViewModel(
    bookRepository: BookRepository
) : ViewModel() {

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    val recentBooks: StateFlow<List<Book>> = bookRepository.observeRecent(6)
        .onEach { _isLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selection = MutableStateFlow(ShelfMultiSelectState())
    val selection: StateFlow<ShelfMultiSelectState> = _selection.asStateFlow()

    init {
        viewModelScope.launch {
            recentBooks.collect { books ->
                _selection.update { ShelfMultiSelect.prune(it, books.map { book -> book.id }.toSet()) }
            }
        }
    }

    fun enterMultiSelect(bookId: String) {
        _selection.value = ShelfMultiSelect.enter(bookId)
    }

    fun applySelection(ids: Set<String>) {
        val available = recentBooks.value.map { it.id }.toSet()
        val next = ids.intersect(available)
        _selection.update { state ->
            val base = if (state.active) state else ShelfMultiSelect.enterWith(emptySet())
            ShelfMultiSelect.setSelected(base, next)
        }
    }

    fun toggleSelection(bookId: String) {
        _selection.update { ShelfMultiSelect.toggle(it, bookId) }
    }

    fun toggleSelectAllVisible() {
        val ids = recentBooks.value.map { it.id }
        _selection.update { ShelfMultiSelect.toggleSelectAll(it, ids) }
    }

    fun exitMultiSelect() {
        _selection.value = ShelfMultiSelect.exit()
    }

    class Factory(
        private val bookRepository: BookRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RecentViewModel(bookRepository) as T
        }
    }
}
