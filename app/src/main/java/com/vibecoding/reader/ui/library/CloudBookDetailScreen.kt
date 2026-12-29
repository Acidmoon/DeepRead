package com.vibecoding.reader.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibecoding.reader.data.cloud.CloudBook
import com.vibecoding.reader.data.cloud.LibraryRepository
import com.vibecoding.reader.data.cloud.ProgressSyncManager
import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.di.AppContainer
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.ui.auth.AuthDialog
import com.vibecoding.reader.ui.common.AppBackground
import com.vibecoding.reader.ui.common.LocalFrostTransparency
import com.vibecoding.reader.ui.common.frostSurfaceAlpha
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CloudBookDetailUiState(
    val book: CloudBook? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val downloading: Boolean = false,
    val downloadProgress: Int = 0,
    val message: String? = null
)

class CloudBookDetailViewModel(
    private val bookId: String,
    private val libraryRepository: LibraryRepository,
    bookRepository: BookRepository,
    private val progressSync: ProgressSyncManager?
) : ViewModel() {

    private val _ui = MutableStateFlow(CloudBookDetailUiState())
    val ui: StateFlow<CloudBookDetailUiState> = _ui.asStateFlow()

    private val _categories = MutableStateFlow<List<String>>(emptyList())
    val categories: StateFlow<List<String>> = _categories.asStateFlow()

    val localBook: StateFlow<Book?> = bookRepository.observeBooks()
        .map { list -> list.firstOrNull { it.remoteId == bookId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        refreshCategories()
        load()
    }

    fun refreshCategories() {
        viewModelScope.launch {
            runCatching { libraryRepository.listCategories() }
                .onSuccess { list -> _categories.value = list }
        }
    }

    fun load() {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, error = null) }
            runCatching { libraryRepository.getBook(bookId) }
                .onSuccess { book -> _ui.update { it.copy(book = book, loading = false, error = null) } }
                .onFailure { e -> _ui.update { it.copy(loading = false, error = e.message ?: "加载图书详情失败") } }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun download() {
        val book = _ui.value.book ?: return
        if (_ui.value.downloading) return
        viewModelScope.launch {
            _ui.update { it.copy(downloading = true, downloadProgress = 0, message = null) }
            runCatching {
                libraryRepository.downloadBook(book) { percent ->
                    _ui.update { it.copy(downloadProgress = percent) }
                }
            }.onSuccess {
                runCatching { progressSync?.pullAndApply() }
                _ui.update { it.copy(downloading = false, downloadProgress = 100, message = "已下载到书架") }
            }.onFailure { e ->
                _ui.update { it.copy(downloading = false, downloadProgress = 0, message = e.message ?: "下载失败") }
            }
        }
    }

    fun updateAuthor(author: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.updateAuthor(bookId, author) }
                .onSuccess { updated ->
                    _ui.update { it.copy(book = updated, message = "作者已更新") }
                }
                .onFailure { e -> _ui.update { it.copy(message = e.message ?: "更新作者失败") } }
        }
    }

    fun updateCover(uri: Uri) {
        viewModelScope.launch {
            runCatching { libraryRepository.updateCover(bookId, uri) }
                .onSuccess { updated ->
                    _ui.update { it.copy(book = updated, message = "封面已更新") }
                }
                .onFailure { e -> _ui.update { it.copy(message = e.message ?: "更新封面失败") } }
        }
    }

    fun updateCategory(category: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.updateCategory(bookId, category) }
                .onSuccess { updated ->
                    _ui.update { it.copy(book = updated, message = "分类已更新") }
                    refreshCategories()
                }
                .onFailure { e -> _ui.update { it.copy(message = e.message ?: "更新分类失败") } }
        }
    }

    class Factory(
        private val bookId: String,
        private val libraryRepository: LibraryRepository,
        private val bookRepository: BookRepository,
        private val progressSync: ProgressSyncManager?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CloudBookDetailViewModel(bookId, libraryRepository, bookRepository, progressSync) as T
    }
}

@Composable
fun CloudBookDetailScreen(
    container: AppContainer,
    bookId: String,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit
) {
    val vm: CloudBookDetailViewModel = viewModel(
        key = "cloud-book-detail-$bookId",
        factory = CloudBookDetailViewModel.Factory(
            bookId = bookId,
            libraryRepository = container.libraryRepository,
            bookRepository = container.bookRepository,
            progressSync = container.progressSync
        )
    )
    val ui by vm.ui.collectAsStateWithLifecycle()
    val localBook by vm.localBook.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val authState by container.authRepository.state.collectAsStateWithLifecycle()
    val homeBg by container.backgroundRepository.homePath.collectAsStateWithLifecycle()
    val frostTransparency by container.backgroundRepository.transparency.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var authVisible by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf(false) }
    var editingAuthor by remember { mutableStateOf(false) }
    var authorDraft by remember { mutableStateOf("") }
    var editingCategory by remember { mutableStateOf(false) }
    var localCoverBusy by remember { mutableStateOf(false) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.updateCover(uri)
        }
    }

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    val book = ui.book
    val isOwner = authState.user != null && book?.ownerId == authState.user?.id
    val frostAlpha = frostSurfaceAlpha(frostTransparency)

    Box(Modifier.fillMaxSize()) {
        AppBackground(
            path = homeBg,
            modifier = Modifier.fillMaxSize(),
            scrimAlpha = (1f - frostTransparency).coerceIn(0.02f, 0.95f)
        )
        CompositionLocalProvider(LocalFrostTransparency provides frostTransparency) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回图书馆")
                        }
                        Text(
                            "图书详情",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    when {
                        ui.loading && book == null -> {
                            Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        ui.error != null && book == null -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(ui.error ?: "加载失败", color = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = vm::load) { Text("重试") }
                            }
                        }
                        book != null -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = frostAlpha),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(108.dp)
                                            .height(150.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .then(
                                                if (isOwner) {
                                                    Modifier.clickable {
                                                        if (!localCoverBusy) coverPicker.launch(arrayOf("image/*"))
                                                    }
                                                } else Modifier
                                            )
                                    ) {
                                        CloudCoverImage(
                                            url = book.coverUrl,
                                            title = book.title,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isOwner) {
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.55f),
                                                contentColor = Color.White,
                                                shape = RoundedCornerShape(topStart = 8.dp),
                                                modifier = Modifier.align(Alignment.BottomEnd)
                                            ) {
                                                Text(
                                                    "更换封面",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            book.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (isOwner) {
                                                        Modifier.clickable {
                                                            authorDraft = book.author.orEmpty()
                                                            editingAuthor = true
                                                        }
                                                    } else Modifier
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "作者",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                book.author?.takeIf { it.isNotBlank() } ?: "未知作者",
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isOwner) {
                                                Icon(
                                                    Icons.Filled.Edit,
                                                    contentDescription = "编辑作者",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        DetailRow("上传者", book.ownerNickname?.takeIf { it.isNotBlank() } ?: "未知")
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (isOwner) {
                                                        Modifier.clickable { editingCategory = true }
                                                    } else Modifier
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "分类",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                book.category?.takeIf { it.isNotBlank() } ?: "未分类",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isOwner) {
                                                Icon(
                                                    Icons.Filled.Edit,
                                                    contentDescription = "编辑分类",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        DetailRow("格式", book.format)
                                        DetailRow("大小", formatSize(book.size))
                                        if (book.createdAt > 0L) {
                                            DetailRow(
                                                "上传时间",
                                                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                                    .format(Date(book.createdAt))
                                            )
                                        }
                                    }
                                }
                            }

                            if (localBook != null) {
                                Button(
                                    onClick = { onOpenBook(localBook!!.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("打开阅读") }
                            } else {
                                Button(
                                    onClick = {
                                        if (authState.loggedIn) {
                                            vm.download()
                                        } else {
                                            pendingDownload = true
                                            authVisible = true
                                        }
                                    },
                                    enabled = !ui.downloading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (ui.downloading) "下载中 ${ui.downloadProgress}%" else "下载到书架",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                if (ui.downloading) {
                                    LinearProgressIndicator(
                                        progress = { ui.downloadProgress / 100f },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingAuthor) {
        val book = ui.book
        if (book != null) {
            AlertDialog(
                onDismissRequest = { editingAuthor = false },
                title = { Text("修改作者") },
                text = {
                    OutlinedTextField(
                        value = authorDraft,
                        onValueChange = { authorDraft = it },
                        label = { Text("作者") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        editingAuthor = false
                        vm.updateAuthor(authorDraft.trim())
                    }) { Text("保存") }
                },
                dismissButton = {
                    TextButton(onClick = { editingAuthor = false }) { Text("取消") }
                }
            )
        }
    }

    if (authVisible) {
        AuthDialog(
            authRepository = container.authRepository,
            onDismiss = {
                authVisible = false
                pendingDownload = false
            },
            onSuccess = {
                authVisible = false
                if (pendingDownload) {
                    pendingDownload = false
                    vm.download()
                }
            }
        )
    }

    if (editingCategory) {
        val current = ui.book
        if (current != null) {
            CategoryPickerDialog(
                categories = categories,
                initial = current.category,
                title = "修改图书分类",
                confirmLabel = "保存",
                onDismiss = { editingCategory = false },
                onConfirm = { category ->
                    editingCategory = false
                    vm.updateCategory(category)
                }
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
