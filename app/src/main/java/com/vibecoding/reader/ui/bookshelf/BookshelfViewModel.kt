package com.vibecoding.reader.ui.bookshelf

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vibecoding.reader.data.import.BookImporter
import com.vibecoding.reader.data.import.ImportProgress
import com.vibecoding.reader.data.import.ImportResult
import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.data.repo.FolderRepository
import com.vibecoding.reader.data.repo.ShelfRepository
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelect
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelectState
import com.vibecoding.reader.domain.bookshelf.ShelfSearch
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.ShelfItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

data class ImportSummary(
    val importedBooks: List<Book>,
    val reusedBooks: List<Book>,
    val errors: List<String>,
    val missingImageBooks: List<Pair<String, Int>>,
    val createdFolder: BookFolder?,
    val cancelled: Boolean,
    val failedUris: List<Uri> = emptyList()
)

data class BookshelfUiState(
    val isImporting: Boolean = false,
    val message: String? = null,
    val currentFolderId: String? = null,
    val currentFolderName: String? = null,
    val importProgress: ImportProgress? = null,
    val importSummary: ImportSummary? = null,
    val highlightBookId: String? = null,
    val highlightFolderId: String? = null,
    val folderNames: Map<String, String> = emptyMap(),
    val totalBookCountInScope: Int = 0
)

class BookshelfViewModel(
    private val bookRepository: BookRepository,
    private val folderRepository: FolderRepository,
    private val shelfRepository: ShelfRepository,
    private val bookImporter: BookImporter,
    initialFolderId: String? = null
) : ViewModel() {

    private val _folderId = MutableStateFlow(initialFolderId)
    private val _ui = MutableStateFlow(
        BookshelfUiState(currentFolderId = initialFolderId)
    )
    val ui: StateFlow<BookshelfUiState> = _ui.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selection = MutableStateFlow(ShelfMultiSelectState())
    val selection: StateFlow<ShelfMultiSelectState> = _selection.asStateFlow()

    private val importCancelRequested = AtomicBoolean(false)
    private val importingGuard = AtomicBoolean(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rawShelfItems: StateFlow<List<ShelfItem>> = _folderId
        .flatMapLatest { folderId ->
            if (folderId == null) {
                shelfRepository.observeRootShelf()
            } else {
                shelfRepository.observeFolderBooks(folderId).map { books ->
                    books.map { ShelfItem.BookItem(it) }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shelfItems: StateFlow<List<ShelfItem>> = combine(
        rawShelfItems,
        _searchQuery,
        bookRepository.observeBooks()
    ) { items, query, allBooks ->
        val extra = if (_folderId.value == null && query.isNotBlank()) {
            allBooks.filter { it.folderId != null }
        } else {
            emptyList()
        }
        ShelfSearch.filter(items, query, extra)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isShelfEmpty: StateFlow<Boolean> = rawShelfItems
        .map { it.isEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    private val coverEnsuredIds = Collections.synchronizedSet(mutableSetOf<String>())

    init {
        viewModelScope.launch {
            folderRepository.observeFolders().collect { folders ->
                val names = folders.associate { it.id to it.name }
                val activeId = _folderId.value
                _ui.update { state ->
                    state.copy(
                        folderNames = names,
                        currentFolderName = if (activeId == null) null else names[activeId] ?: state.currentFolderName
                    )
                }
            }
        }

        viewModelScope.launch {
            rawShelfItems.collect { items ->
                val totalCount = items.sumOf { item ->
                    when (item) {
                        is ShelfItem.BookItem -> 1
                        is ShelfItem.Folder -> item.bookCount
                    }
                }
                _ui.update { it.copy(totalBookCountInScope = totalCount) }

                val bookIds = items.filterIsInstance<ShelfItem.BookItem>().map { it.book.id }.toSet()
                _selection.update { ShelfMultiSelect.prune(it, bookIds) }
                items.filterIsInstance<ShelfItem.BookItem>().forEach { item ->
                    val book = item.book
                    if (coverEnsuredIds.add(book.id)) {
                        launch {
                            runCatching { bookImporter.ensureBookCover(book) }
                        }
                    }
                }
            }
        }
    }

    fun enterMultiSelect(bookId: String) {
        _selection.value = ShelfMultiSelect.enter(bookId)
    }

    fun applySelection(ids: Set<String>) {
        val available = shelfItems.value
            .filterIsInstance<ShelfItem.BookItem>()
            .map { it.book.id }
            .toSet()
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
        val ids = shelfItems.value.filterIsInstance<ShelfItem.BookItem>().map { it.book.id }
        _selection.update { ShelfMultiSelect.toggleSelectAll(it, ids) }
    }

    fun exitMultiSelect() {
        _selection.value = ShelfMultiSelect.exit()
    }

    fun resolveBooks(ids: Set<String>): List<Book> {
        if (ids.isEmpty()) return emptyList()
        val fromRaw = rawShelfItems.value.filterIsInstance<ShelfItem.BookItem>().map { it.book }
        val fromVisible = shelfItems.value.filterIsInstance<ShelfItem.BookItem>().map { it.book }
        return (fromRaw + fromVisible).distinctBy { it.id }.filter { it.id in ids }
    }

    fun cancelImport() {
        if (_ui.value.isImporting) {
            importCancelRequested.set(true)
        }
    }

    fun dismissImportSummary() {
        _ui.update { it.copy(importSummary = null) }
    }

    fun clearHighlight() {
        _ui.update { it.copy(highlightBookId = null, highlightFolderId = null) }
    }

    fun import(uris: List<Uri>) {
        importIntoFolder(uris, targetFolderId = _folderId.value, createdFolder = null)
    }

    fun retryFailedImport() {
        val summary = _ui.value.importSummary ?: return
        val failed = summary.failedUris
        if (failed.isEmpty()) return
        val targetFolderId = summary.createdFolder?.id ?: _folderId.value
        dismissImportSummary()
        importIntoFolder(failed, targetFolderId = targetFolderId, createdFolder = summary.createdFolder)
    }

    private fun importIntoFolder(
        uris: List<Uri>,
        targetFolderId: String?,
        createdFolder: BookFolder?
    ) {
        if (uris.isEmpty()) return
        if (_ui.value.isImporting || !importingGuard.compareAndSet(false, true)) return
        importCancelRequested.set(false)
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    isImporting = true,
                    message = null,
                    importProgress = null,
                    importSummary = null
                )
            }
            try {
                val result = bookImporter.importUris(
                    uris = uris,
                    folderId = targetFolderId,
                    onProgress = { progress ->
                        _ui.update { it.copy(importProgress = progress) }
                    },
                    isCancelled = { importCancelRequested.get() }
                )
                result.imported.forEach { coverEnsuredIds.add(it.id) }
                result.reusedBooks.forEach { coverEnsuredIds.add(it.id) }
                if (result.imported.isNotEmpty()) {
                    targetFolderId?.let { folderRepository.touchFolder(it) }
                }
                applyImportOutcome(
                    result = result,
                    createdFolder = createdFolder,
                    intoExistingFolder = targetFolderId != null && createdFolder == null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _ui.update {
                    it.copy(
                        isImporting = false,
                        importProgress = null,
                        importSummary = ImportSummary(
                            importedBooks = emptyList(),
                            reusedBooks = emptyList(),
                            errors = listOf(e.message ?: "导入失败"),
                            missingImageBooks = emptyList(),
                            createdFolder = createdFolder,
                            cancelled = false,
                            failedUris = uris
                        )
                    )
                }
            } finally {
                importingGuard.set(false)
            }
        }
    }

    fun importFromTree(treeUri: Uri) {
        if (_ui.value.isImporting || !importingGuard.compareAndSet(false, true)) return
        importCancelRequested.set(false)
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    isImporting = true,
                    message = null,
                    importProgress = null,
                    importSummary = null
                )
            }
            try {
                val treeResult = bookImporter.importFromTree(
                    treeUri = treeUri,
                    existingFolderId = _folderId.value,
                    onProgress = { progress ->
                        _ui.update { it.copy(importProgress = progress) }
                    },
                    isCancelled = { importCancelRequested.get() }
                )
                treeResult.result.imported.forEach { coverEnsuredIds.add(it.id) }
                treeResult.result.reusedBooks.forEach { coverEnsuredIds.add(it.id) }
                applyImportOutcome(
                    result = treeResult.result,
                    createdFolder = treeResult.folder,
                    intoExistingFolder = _folderId.value != null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _ui.update {
                    it.copy(
                        isImporting = false,
                        importProgress = null,
                        importSummary = ImportSummary(
                            importedBooks = emptyList(),
                            reusedBooks = emptyList(),
                            errors = listOf(e.message ?: "文件夹导入失败"),
                            missingImageBooks = emptyList(),
                            createdFolder = null,
                            cancelled = false
                        )
                    )
                }
            } finally {
                importingGuard.set(false)
            }
        }
    }

    private fun applyImportOutcome(
        result: ImportResult,
        createdFolder: BookFolder?,
        intoExistingFolder: Boolean
    ) {
        val simpleSingleSuccess = result.imported.size == 1 &&
            result.reusedBooks.isEmpty() &&
            result.errors.isEmpty() &&
            result.missingLocalImageBooks.isEmpty() &&
            !result.cancelled

        if (simpleSingleSuccess) {
            val book = result.imported.first()
            val msg = when {
                createdFolder != null -> "已导入「${book.title}」到「${createdFolder.name}」"
                intoExistingFolder -> "已导入「${book.title}」到当前文件夹"
                else -> "已导入「${book.title}」"
            }
            _ui.update {
                it.copy(
                    isImporting = false,
                    importProgress = null,
                    message = msg,
                    importSummary = null,
                    highlightBookId = if (createdFolder == null) book.id else null,
                    highlightFolderId = createdFolder?.id
                )
            }
            return
        }

        val summary = ImportSummary(
            importedBooks = result.imported,
            reusedBooks = result.reusedBooks,
            errors = result.errors,
            missingImageBooks = result.missingLocalImageBooks,
            createdFolder = createdFolder,
            cancelled = result.cancelled,
            failedUris = result.failedUris
        )
        _ui.update {
            it.copy(
                isImporting = false,
                importProgress = null,
                message = null,
                importSummary = summary,
                highlightBookId = if (createdFolder == null) result.imported.firstOrNull()?.id else null,
                highlightFolderId = createdFolder?.id
            )
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            if (_folderId.value != null) {
                _ui.update { it.copy(message = "请在根书架创建文件夹") }
                return@launch
            }
            val folder = folderRepository.createFolder(name)
            _ui.update { it.copy(message = "已创建文件夹「${folder.name}」") }
        }
    }

    fun renameFolder(folder: BookFolder, name: String) {
        viewModelScope.launch {
            folderRepository.renameFolder(folder.id, name)
            _ui.update { it.copy(message = "已重命名") }
        }
    }

    fun deleteFolder(folder: BookFolder, deleteBooks: Boolean) {
        viewModelScope.launch {
            folderRepository.deleteFolder(folder, deleteBooks = deleteBooks)
            _ui.update {
                it.copy(
                    message = if (deleteBooks) "已删除文件夹及其中书籍"
                    else "已删除文件夹，书籍已移回根目录"
                )
            }
        }
    }

    fun delete(book: Book) {
        deleteBooks(listOf(book))
    }

    fun deleteBooks(books: List<Book>) {
        if (books.isEmpty()) return
        viewModelScope.launch {
            bookRepository.deleteBooks(books)
            books.forEach { coverEnsuredIds.remove(it.id) }
            _selection.value = ShelfMultiSelect.exit()
            _ui.update {
                it.copy(
                    message = if (books.size == 1) "已删除「${books.first().title}」"
                    else "已删除 ${books.size} 本"
                )
            }
        }
    }

    fun moveBookToFolder(book: Book, folderId: String?) {
        moveBooks(listOf(book), folderId)
    }

    fun moveBookToCurrentFolder(book: Book) {
        val currentId = _folderId.value
        if (book.folderId == currentId) {
            _ui.update { it.copy(message = "「${book.title}」已在当前位置") }
            return
        }
        moveBooks(listOf(book), currentId)
    }

    fun moveBooks(books: List<Book>, folderId: String?) {
        if (books.isEmpty()) return
        viewModelScope.launch {
            val targetFolder = folderId?.let { folderRepository.getFolder(it) }
            val folderIds = if (targetFolder != null) setOf(targetFolder.id) else emptySet()
            if (!ShelfMultiSelect.isValidMoveTarget(
                    folderId,
                    folderIds,
                    books.map { it.id }.toSet()
                )
            ) {
                _ui.update { it.copy(message = "无法移动到该位置") }
                return@launch
            }
            bookRepository.moveBooks(books.map { it.id }, folderId)
            folderId?.let { folderRepository.touchFolder(it) }
            _selection.value = ShelfMultiSelect.exit()
            val msg = if (targetFolder == null) {
                "已将 ${books.size} 本书移回根书架"
            } else {
                "已将 ${books.size} 本书移入「${targetFolder.name}」"
            }
            _ui.update { it.copy(message = msg) }
        }
    }

    fun setBookCover(book: Book, imageUri: Uri) {
        viewModelScope.launch {
            runCatching {
                bookImporter.setCustomCover(book, imageUri)
            }.onSuccess { updated ->
                updated.coverPath?.let { CoverBitmapCache.evictPath(it) }
                book.coverPath?.let { if (it != updated.coverPath) CoverBitmapCache.evictPath(it) }
                _ui.update { it.copy(message = "已更新封面") }
            }.onFailure { e ->
                _ui.update { it.copy(message = e.message ?: "设置封面失败") }
            }
        }
    }

    fun resetCustomCover(book: Book) {
        viewModelScope.launch {
            runCatching {
                bookImporter.resetCustomCover(book)
            }.onSuccess { updated ->
                book.coverPath?.let { CoverBitmapCache.evictPath(it) }
                updated.coverPath?.let { CoverBitmapCache.evictPath(it) }
                _ui.update { it.copy(message = "已恢复默认封面") }
            }.onFailure { e ->
                _ui.update { it.copy(message = e.message ?: "恢复默认封面失败") }
            }
        }
    }

    fun renameBook(book: Book, newTitle: String) {
        viewModelScope.launch {
            runCatching {
                bookRepository.renameBook(book.id, newTitle)
            }.onSuccess {
                _ui.update { it.copy(message = "已重命名为「${newTitle.trim()}」") }
            }.onFailure { e ->
                _ui.update { it.copy(message = e.message ?: "重命名失败") }
            }
        }
    }

    fun mergeBooks(books: List<Book>, title: String) {
        viewModelScope.launch {
            runCatching {
                bookRepository.mergeBooks(books, title, _folderId.value)
            }.onSuccess { collection ->
                exitMultiSelect()
                _ui.update { it.copy(message = "已合并为「${collection.title}」") }
            }.onFailure { e ->
                _ui.update { it.copy(message = e.message ?: "合并失败") }
            }
        }
    }

    fun splitCollection(book: Book) {
        viewModelScope.launch {
            runCatching {
                bookRepository.splitCollection(book)
            }.onSuccess {
                exitMultiSelect()
                _ui.update { it.copy(message = "已拆分「${book.title}」，源书已回到书架") }
            }.onFailure { e ->
                _ui.update { it.copy(message = e.message ?: "拆分失败") }
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    class Factory(
        private val bookRepository: BookRepository,
        private val folderRepository: FolderRepository,
        private val shelfRepository: ShelfRepository,
        private val bookImporter: BookImporter,
        private val folderId: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BookshelfViewModel(
                bookRepository,
                folderRepository,
                shelfRepository,
                bookImporter,
                folderId
            ) as T
        }
    }
}
