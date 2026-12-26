package com.vibecoding.reader.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.vibecoding.reader.data.cloud.CloudBook
import com.vibecoding.reader.data.cloud.LibraryRepository
import com.vibecoding.reader.data.cloud.ProgressSyncManager
import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.domain.model.Book
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val books: List<CloudBook> = emptyList(),
    val total: Int = 0,
    val query: String = "",
    val categoryFilter: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val downloadingId: String? = null,
    val downloadProgress: Int = 0,
    val uploading: Boolean = false,
    val uploadProgress: Int = 0,
    val message: String? = null
)

class LibraryViewModel(
    private val libraryRepository: LibraryRepository,
    bookRepository: BookRepository,
    private val progressSync: ProgressSyncManager? = null
) : ViewModel() {

    private val _ui = MutableStateFlow(LibraryUiState())
    val ui: StateFlow<LibraryUiState> = _ui.asStateFlow()

    private val _categories = MutableStateFlow<List<String>>(emptyList())
    val categories: StateFlow<List<String>> = _categories.asStateFlow()

    /** cloud book id -> local shelf Book (already downloaded) */
    val localByRemote: StateFlow<Map<String, Book>> = bookRepository.observeBooks()
        .map { books ->
            books.mapNotNull { b ->
                b.remoteId?.takeIf { it.isNotBlank() }?.let { remote -> remote to b }
            }.toMap()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private var searchJob: Job? = null

    init {
        refreshCategories()
        refresh()
    }

    fun refreshCategories() {
        viewModelScope.launch {
            runCatching { libraryRepository.listCategories() }
                .onSuccess { list -> _categories.value = list }
        }
    }

    fun setQuery(value: String) {
        _ui.update { it.copy(query = value) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            load()
        }
    }

    fun setCategoryFilter(category: String) {
        if (_ui.value.categoryFilter == category) return
        _ui.update { it.copy(categoryFilter = category) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch { load() }
    }

    fun refresh() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { load() }
    }

    private suspend fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        runCatching { libraryRepository.listBooks(_ui.value.query, _ui.value.categoryFilter) }
            .onSuccess { books ->
                _ui.update { it.copy(books = books, loading = false, error = null) }
            }
            .onFailure { e ->
                _ui.update { it.copy(loading = false, error = e.message ?: "图书馆加载失败") }
            }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun download(cloud: CloudBook, onDownloaded: (Book) -> Unit) {
        if (_ui.value.downloadingId != null) return
        viewModelScope.launch {
            _ui.update { it.copy(downloadingId = cloud.id, downloadProgress = 0, message = null) }
            runCatching {
                libraryRepository.downloadBook(cloud) { percent ->
                    _ui.update { it.copy(downloadProgress = percent) }
                }
            }.onSuccess { book ->
                runCatching { progressSync?.pullAndApply() }
                _ui.update { it.copy(downloadingId = null, downloadProgress = 0, message = "已下载《${cloud.title}》到书架") }
                onDownloaded(book)
            }.onFailure { e ->
                _ui.update { it.copy(downloadingId = null, downloadProgress = 0, message = e.message ?: "下载失败") }
            }
        }
    }

    fun uploadBooks(books: List<Book>, category: String) {
        if (books.isEmpty() || _ui.value.uploading) return
        viewModelScope.launch {
            _ui.update { it.copy(uploading = true, uploadProgress = 0, message = null) }
            var ok = 0
            val errors = mutableListOf<String>()
            for (book in books) {
                runCatching {
                    libraryRepository.uploadBook(book, category) { percent ->
                        _ui.update { it.copy(uploadProgress = percent) }
                    }
                }.onSuccess { ok++ }.onFailure { e ->
                    errors += "${book.title}: ${e.message ?: "上传失败"}"
                }
            }
            val msg = if (errors.isEmpty()) {
                "已上传 $ok 本到图书馆"
            } else {
                "上传成功 $ok 本，失败 ${errors.size} 本：${errors.first()}"
            }
            _ui.update { it.copy(uploading = false, uploadProgress = 0, message = msg) }
            if (ok > 0) {
                refreshCategories()
                load()
            }
        }
    }

    fun updateAuthor(bookId: String, author: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.updateAuthor(bookId, author) }
                .onSuccess { updated ->
                    replaceBook(updated)
                    _ui.update { it.copy(message = "作者已更新") }
                }
                .onFailure { e ->
                    _ui.update { it.copy(message = e.message ?: "更新作者失败") }
                }
        }
    }

    fun updateCover(bookId: String, uri: Uri) {
        viewModelScope.launch {
            runCatching { libraryRepository.updateCover(bookId, uri) }
                .onSuccess { updated ->
                    replaceBook(updated)
                    _ui.update { it.copy(message = "封面已更新") }
                }
                .onFailure { e ->
                    _ui.update { it.copy(message = e.message ?: "更新封面失败") }
                }
        }
    }

    private fun replaceBook(updated: CloudBook) {
        _ui.update { state ->
            state.copy(books = state.books.map { if (it.id == updated.id) updated else it })
        }
    }

    class Factory(
        private val libraryRepository: LibraryRepository,
        private val bookRepository: BookRepository,
        private val progressSync: ProgressSyncManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LibraryViewModel(libraryRepository, bookRepository, progressSync) as T
    }
}
