package com.vibecoding.reader.ui.bookshelf

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibecoding.reader.data.import.CoverGenerator
import com.vibecoding.reader.data.import.ImportPhase
import com.vibecoding.reader.data.import.ImportProgress
import com.vibecoding.reader.domain.bookshelf.ShelfDragSelect
import com.vibecoding.reader.domain.bookshelf.ShelfMovePick
import com.vibecoding.reader.domain.bookshelf.ShelfMoveTarget
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.ShelfItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.roundToInt

val BookshelfImportMimeTypes = arrayOf(
    "text/plain",
    "text/markdown",
    "text/x-markdown",
    "application/epub+zip",
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "*/*"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    viewModel: BookshelfViewModel,
    onOpenBook: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onBackFromFolder: (() -> Unit)? = null,
    rootFolders: List<BookFolder> = emptyList(),
    embeddedInHome: Boolean = false,
    transparentBackground: Boolean = false,
    movePickViewModel: ShelfMovePickViewModel,
    onDragSelectActive: (Boolean) -> Unit = {},
    onShowMessage: ((String) -> Unit)? = null
) {
    val shelfItems by viewModel.shelfItems.collectAsStateWithLifecycle()
    val isShelfEmpty by viewModel.isShelfEmpty.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val movePick by movePickViewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    var pendingDeleteBooks by remember { mutableStateOf<List<Book>?>(null) }
    var pendingFolderAction by remember { mutableStateOf<ShelfItem.Folder?>(null) }
    var pendingDeleteFolderAll by remember { mutableStateOf<ShelfItem.Folder?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf<BookFolder?>(null) }
    var renameBook by remember { mutableStateOf<Book?>(null) }
    var coverSheetBook by remember { mutableStateOf<Book?>(null) }
    var pickingCoverFor by remember { mutableStateOf<Book?>(null) }
    var pendingMergeBooks by remember { mutableStateOf<List<Book>?>(null) }
    var pendingSplitBook by remember { mutableStateOf<Book?>(null) }
    var showImportSheet by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.import(uris) }

    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.importFromTree(uri)
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val book = pickingCoverFor
        pickingCoverFor = null
        if (uri != null && book != null) {
            viewModel.setBookCover(book, uri)
            viewModel.exitMultiSelect()
        }
    }

    LaunchedEffect(ui.message) {
        if (embeddedInHome) return@LaunchedEffect
        ui.message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    val latestShelfItems by rememberUpdatedState(shelfItems)
    LaunchedEffect(ui.highlightBookId, ui.highlightFolderId) {
        val targetBookId = ui.highlightBookId
        val targetFolderId = ui.highlightFolderId
        if (targetBookId == null && targetFolderId == null) return@LaunchedEffect
        val index = withTimeoutOrNull(3_000L) {
            snapshotFlow {
                latestShelfItems.indexOfFirst { item ->
                    when (item) {
                        is ShelfItem.BookItem -> targetBookId != null && item.book.id == targetBookId
                        is ShelfItem.Folder -> targetFolderId != null && item.folder.id == targetFolderId
                    }
                }
            }.first { it >= 0 }
        }
        if (index != null && index >= 0) {
            gridState.animateScrollToItem(index)
        }
        delay(2_500L)
        viewModel.clearHighlight()
    }

    val inFolder = ui.currentFolderId != null
    val showTopBar = inFolder || !embeddedInHome
    val visibleBookIds = shelfItems.mapNotNull { item ->
        (item as? ShelfItem.BookItem)?.book?.id
    }
    val selectedBooks = viewModel.resolveBooks(selection.selectedIds)
    val existingFolderIds = rootFolders.map { it.id }.toSet()
    val pickingMove = movePick.active

    LaunchedEffect(pickingMove) {
        if (pickingMove && searchQuery.isNotBlank()) {
            viewModel.setSearchQuery("")
        }
    }

    fun showMessage(msg: String) {
        if (onShowMessage != null) {
            onShowMessage(msg)
        } else {
            scope.launch { snackbar.showSnackbar(msg) }
        }
    }

    fun handleBack() {
        when {
            movePick.confirming -> movePickViewModel.cancelConfirm()
            movePick.active -> movePickViewModel.exit()
            selection.active -> viewModel.exitMultiSelect()
        }
    }

    fun proposeMove(target: ShelfMoveTarget) {
        movePickViewModel.propose(target, existingFolderIds)?.let { reason ->
            showMessage(reason)
        }
    }

    fun startMovePick(books: List<Book>) {
        if (books.isEmpty()) return
        movePickViewModel.begin(books)
        if (inFolder) onBackFromFolder?.invoke()
    }

    BackHandler(enabled = !embeddedInHome && (movePick.active || selection.active)) {
        handleBack()
    }

    Scaffold(
        containerColor = if (embeddedInHome || transparentBackground) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
        contentWindowInsets = if (embeddedInHome) {
            WindowInsets(0, 0, 0, 0)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        topBar = {
            if (pickingMove && !embeddedInHome) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "移动 ${movePick.books.size} 本书",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "点选目标文件夹",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { movePickViewModel.exit() }) {
                            Icon(Icons.Filled.Close, contentDescription = "取消移动")
                        }
                    }
                )
            } else if (selection.active && !embeddedInHome) {
                ShelfSelectionTopBar(
                    state = selection,
                    visibleBookIds = visibleBookIds,
                    onExit = viewModel::exitMultiSelect,
                    onToggleSelectAll = viewModel::toggleSelectAllVisible
                )
            } else if (showTopBar) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (inFolder) ui.currentFolderName ?: "文件夹" else "我的书架",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "匹配 ${shelfItems.size} / 共 ${ui.totalBookCountInScope} 本"
                                } else {
                                    "共 ${ui.totalBookCountInScope} 本书"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        if (inFolder && onBackFromFolder != null) {
                            IconButton(onClick = onBackFromFolder) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "返回书架"
                                )
                            }
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { viewModel.applySelection(emptySet()) },
                            enabled = visibleBookIds.isNotEmpty()
                        ) {
                            Text("整理")
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!embeddedInHome && pickingMove) {
                ShelfMovePickBottomBar(
                    canOfferRoot = ShelfMovePick.canOfferRoot(movePick.books),
                    onPickRoot = { proposeMove(ShelfMoveTarget(null, ShelfMovePick.ROOT_LABEL)) },
                    onCancel = { movePickViewModel.exit() },
                    selectedCount = movePick.books.size,
                    onCreateFolder = if (!inFolder) {
                        { showCreateFolder = true }
                    } else null
                )
            } else if (!embeddedInHome && selection.active) {
                ShelfActionBottomBar(
                    state = selection,
                    selectedBooks = selectedBooks,
                    onRename = {
                        selectedBooks.singleOrNull()?.let { renameBook = it }
                    },
                    onSetCover = {
                        selectedBooks.singleOrNull()?.let { coverSheetBook = it }
                    },
                    onDelete = { pendingDeleteBooks = selectedBooks },
                    onMove = { startMovePick(selectedBooks) },
                    onMerge = { pendingMergeBooks = selectedBooks },
                    onSplit = { pendingSplitBook = selectedBooks.singleOrNull() },
                    onDisabledAction = { message -> showMessage(message) },
                    visibleBookIds = visibleBookIds,
                    onToggleSelectAll = viewModel::toggleSelectAllVisible,
                    onExit = viewModel::exitMultiSelect
                )
            }
        },
        floatingActionButton = {
            if (!selection.active && !pickingMove && !ui.isImporting) {
                FloatingActionButton(onClick = { showImportSheet = true }) {
                    Icon(Icons.Default.Add, contentDescription = "导入或新建")
                }
            }
        },
        snackbarHost = {
            if (!embeddedInHome) {
                SnackbarHost(snackbar)
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isShelfEmpty && !ui.isImporting && searchQuery.isBlank()) {
                EmptyBookshelf(
                    inFolder = inFolder,
                    modifier = Modifier.align(Alignment.Center),
                    onImport = { picker.launch(BookshelfImportMimeTypes) },
                    onImportTree = { treePicker.launch(null) },
                    onCreateFolder = if (!inFolder) {
                        { showCreateFolder = true }
                    } else null
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (!selection.active && !pickingMove) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            singleLine = true,
                            placeholder = {
                                Text(
                                    if (inFolder) "在此文件夹中搜索书名或作者"
                                    else "搜索书名、作者或文件夹",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "清除搜索")
                                    }
                                }
                            }
                        )
                    }
                    if (shelfItems.isEmpty() && searchQuery.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "没有匹配「$searchQuery」的内容",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            FilledTonalButton(onClick = { viewModel.setSearchQuery("") }) {
                                Text("清除搜索")
                            }
                        }
                    } else {
                        val columnCount = shelfGridColumnCount()
                        val dragSession = rememberShelfDragSessionState()
                        val dragCards = remember(shelfItems) {
                            shelfItems.map { item ->
                                when (item) {
                                    is ShelfItem.Folder ->
                                        ShelfDragSelect.Card("f-${item.folder.id}", selectable = false)
                                    is ShelfItem.BookItem ->
                                        ShelfDragSelect.Card(item.book.id, selectable = true)
                                }
                            }
                        }
                        val gridBottomPadding = if (!selection.active && !pickingMove) 96.dp else 24.dp
                        val cardGestures = pickingMove
                        ShelfDragAutoScroll(
                            session = dragSession,
                            gridState = gridState,
                            columnCount = columnCount,
                            cards = dragCards,
                            bottomInset = 0.dp,
                            onSelectionChange = viewModel::applySelection
                        )
                        LazyVerticalGrid(
                            columns = shelfGridCells(),
                            state = gridState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = gridBottomPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .shelfGridSelectGestures(
                                    enabled = !pickingMove && !ui.isImporting,
                                    gridState = gridState,
                                    columnCount = columnCount,
                                    cards = dragCards,
                                    selectedIds = selection.selectedIds,
                                    selectionActive = selection.active,
                                    session = dragSession,
                                    onTap = { index ->
                                        when (val item = shelfItems.getOrNull(index)) {
                                            is ShelfItem.Folder -> when {
                                                pickingMove -> proposeMove(
                                                    ShelfMoveTarget(item.folder.id, item.folder.name)
                                                )
                                                !selection.active -> onOpenFolder(item.folder.id)
                                            }
                                            is ShelfItem.BookItem -> when {
                                                pickingMove -> Unit
                                                selection.active -> viewModel.toggleSelection(item.book.id)
                                                else -> onOpenBook(item.book.id)
                                            }
                                            null -> Unit
                                        }
                                    },
                                    onLongPressTap = { index ->
                                        val item = shelfItems.getOrNull(index)
                                        if (item is ShelfItem.Folder && !pickingMove && !selection.active) {
                                            pendingFolderAction = item
                                        }
                                    },
                                    onSelectionChange = viewModel::applySelection,
                                    onDragActive = onDragSelectActive
                                )
                        ) {
                            items(
                                shelfItems,
                                key = {
                                    when (it) {
                                        is ShelfItem.Folder -> "f-${it.folder.id}"
                                        is ShelfItem.BookItem -> "b-${it.book.id}"
                                    }
                                }
                            ) { item ->
                                when (item) {
                                    is ShelfItem.Folder -> {
                                        val isCurrentSource = pickingMove &&
                                            movePick.books.isNotEmpty() &&
                                            movePick.books.all { it.folderId == item.folder.id }
                                        FolderCard(
                                            item = item,
                                            gesturesEnabled = cardGestures,
                                            highlighted = ui.highlightFolderId == item.folder.id,
                                            moveCandidate = pickingMove && !isCurrentSource,
                                            isCurrentMoveSource = isCurrentSource,
                                            onClick = {
                                                when {
                                                    pickingMove -> proposeMove(
                                                        ShelfMoveTarget(item.folder.id, item.folder.name)
                                                    )
                                                    !selection.active -> onOpenFolder(item.folder.id)
                                                }
                                            },
                                            onLongClick = {
                                                if (!pickingMove && !selection.active) {
                                                    pendingFolderAction = item
                                                }
                                            }
                                        )
                                    }
                                    is ShelfItem.BookItem -> {
                                        val folderLabel = if (!inFolder && searchQuery.isNotBlank()) {
                                            item.book.folderId?.let { ui.folderNames[it] }
                                        } else {
                                            null
                                        }
                                        ShelfBookCard(
                                            book = item.book,
                                            selected = item.book.id in selection.selectedIds,
                                            selectionMode = selection.active,
                                            gesturesEnabled = cardGestures,
                                            dimmed = pickingMove,
                                            highlighted = ui.highlightBookId == item.book.id,
                                            folderLabel = folderLabel,
                                            onClick = {
                                                when {
                                                    pickingMove -> Unit
                                                    selection.active -> viewModel.toggleSelection(item.book.id)
                                                    else -> onOpenBook(item.book.id)
                                                }
                                            },
                                            onLongClick = {
                                                when {
                                                    pickingMove -> Unit
                                                    selection.active -> viewModel.toggleSelection(item.book.id)
                                                    else -> viewModel.enterMultiSelect(item.book.id)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        ImportEntrySheet(
            inFolder = inFolder,
            onDismiss = { showImportSheet = false },
            onPickFiles = {
                showImportSheet = false
                picker.launch(BookshelfImportMimeTypes)
            },
            onPickFolderTree = {
                showImportSheet = false
                treePicker.launch(null)
            },
            onCreateFolder = if (!inFolder) {
                {
                    showImportSheet = false
                    showCreateFolder = true
                }
            } else null
        )
    }

    if (ui.isImporting || ui.importProgress != null) {
        ImportProgressDialog(
            progress = ui.importProgress,
            onCancel = viewModel::cancelImport
        )
    }

    ui.importSummary?.let { summary ->
        ImportSummarySheet(
            summary = summary,
            currentFolderId = ui.currentFolderId,
            folderNames = ui.folderNames,
            onDismiss = viewModel::dismissImportSummary,
            onOpenFolder = { folderId ->
                viewModel.dismissImportSummary()
                onOpenFolder(folderId)
            },
            onMoveBookHere = viewModel::moveBookToCurrentFolder,
            onRetryFailed = viewModel::retryFailedImport
        )
    }

    pendingDeleteBooks?.let { books ->
        DeleteBooksConfirmDialog(
            books = books,
            onDismiss = { pendingDeleteBooks = null },
            onConfirm = {
                viewModel.deleteBooks(books)
                pendingDeleteBooks = null
            }
        )
    }

    pendingMergeBooks?.let { books ->
        MergeCollectionDialog(
            books = books,
            onDismiss = { pendingMergeBooks = null },
            onConfirm = { title ->
                viewModel.mergeBooks(books, title)
                pendingMergeBooks = null
            }
        )
    }

    pendingSplitBook?.let { book ->
        DeleteBooksConfirmDialog(
            books = listOf(book),
            onDismiss = { pendingSplitBook = null },
            onConfirm = {
                viewModel.splitCollection(book)
                pendingSplitBook = null
            }
        )
    }

    renameBook?.let { book ->
        FolderNameDialog(
            title = "重命名书籍",
            initial = book.title,
            onDismiss = { renameBook = null },
            onConfirm = { title ->
                viewModel.renameBook(book, title)
                viewModel.exitMultiSelect()
                renameBook = null
            }
        )
    }

    coverSheetBook?.let { book ->
        BookCoverActionSheet(
            book = book,
            onDismiss = { coverSheetBook = null },
            onPickFromGallery = {
                pickingCoverFor = book
                coverSheetBook = null
                coverPicker.launch(arrayOf("image/*"))
            },
            onResetDefault = {
                viewModel.resetCustomCover(book)
                viewModel.exitMultiSelect()
                coverSheetBook = null
            }
        )
    }

    pendingFolderAction?.let { folderItem ->
        FolderActionSheet(
            item = folderItem,
            onDismiss = { pendingFolderAction = null },
            onRename = {
                renameFolder = folderItem.folder
                pendingFolderAction = null
            },
            onDissolve = {
                viewModel.deleteFolder(folderItem.folder, deleteBooks = false)
                pendingFolderAction = null
            },
            onDeleteAll = {
                pendingDeleteFolderAll = folderItem
                pendingFolderAction = null
            }
        )
    }

    pendingDeleteFolderAll?.let { folderItem ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFolderAll = null },
            title = { Text("删除「${folderItem.folder.name}」及其中书籍？") },
            text = {
                Text(
                    "将从书架移除该文件夹及其中共 ${folderItem.bookCount} 本书的进度与书签，不会删除手机原文件。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteFolder(folderItem.folder, deleteBooks = true)
                        pendingDeleteFolderAll = null
                    }
                ) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFolderAll = null }) { Text("取消") }
            }
        )
    }

    if (showCreateFolder) {
        FolderNameDialog(
            title = "新建文件夹",
            initial = "",
            onDismiss = { showCreateFolder = false },
            onConfirm = {
                viewModel.createFolder(it)
                showCreateFolder = false
            }
        )
    }

    renameFolder?.let { folder ->
        FolderNameDialog(
            title = "重命名文件夹",
            initial = folder.name,
            onDismiss = { renameFolder = null },
            onConfirm = {
                viewModel.renameFolder(folder, it)
                renameFolder = null
            }
        )
    }

    if (!embeddedInHome && movePick.confirming) {
        MoveConfirmDialog(
            state = movePick,
            onDismiss = { movePickViewModel.cancelConfirm() },
            onConfirm = {
                val target = movePick.pendingTarget
                val books = movePick.books
                if (target != null && books.isNotEmpty()) {
                    viewModel.moveBooks(books, target.folderId)
                }
                movePickViewModel.exit()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportEntrySheet(
    inFolder: Boolean,
    onDismiss: () -> Unit,
    onPickFiles: () -> Unit,
    onPickFolderTree: () -> Unit,
    onCreateFolder: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = if (inFolder) "导入到此文件夹" else "添加到书架",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            HorizontalDivider()
            SheetOptionRow(
                icon = Icons.Filled.UploadFile,
                title = "导入电子书",
                subtitle = "支持多选 · TXT / MD / EPUB / PDF / DOCX",
                onClick = onPickFiles
            )
            SheetOptionRow(
                icon = Icons.Filled.FolderOpen,
                title = if (inFolder) "从系统文件夹导入到此处" else "从系统文件夹导入",
                subtitle = if (inFolder) {
                    "连带导入子目录中的电子书与 Markdown 本地配图"
                } else {
                    "自动创建同名文件夹，连带导入子目录与 Markdown 本地配图"
                },
                onClick = onPickFolderTree
            )
            if (onCreateFolder != null) {
                SheetOptionRow(
                    icon = Icons.Filled.CreateNewFolder,
                    title = "新建空文件夹",
                    subtitle = "手动创建书架分类文件夹",
                    onClick = onCreateFolder
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderActionSheet(
    item: ShelfItem.Folder,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDissolve: () -> Unit,
    onDeleteAll: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = item.folder.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp)
            )
            Text(
                text = "共 ${item.bookCount} 本书",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            )
            HorizontalDivider()
            SheetOptionRow(
                icon = Icons.Filled.DriveFileRenameOutline,
                title = "重命名文件夹",
                subtitle = "修改文件夹名称",
                onClick = onRename
            )
            SheetOptionRow(
                icon = Icons.Filled.FolderOff,
                title = "解散文件夹（书籍移回根书架）",
                subtitle = "仅移除文件夹，保留其中全部书籍与阅读进度",
                onClick = onDissolve
            )
            SheetOptionRow(
                icon = Icons.Filled.Delete,
                title = "删除文件夹及书架书籍",
                subtitle = "移除此文件夹与其中书籍记录（不删除手机原文件）",
                destructive = true,
                onClick = onDeleteAll
            )
        }
    }
}

@Composable
private fun SheetOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ImportProgressDialog(
    progress: ImportProgress?,
    onCancel: () -> Unit
) {
    var cancelPending by remember { mutableStateOf(false) }
    val active = progress?.takeIf { it.phase == ImportPhase.IMPORTING }
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                if (active == null) "正在扫描文件夹…"
                else "正在导入 ${active.current} / ${active.total}"
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (active == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    val name = progress?.currentName.orEmpty()
                    if (name.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val fraction = if (active.total > 0) {
                        (active.current.toFloat() / active.total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = active.currentName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = {
                    cancelPending = true
                    onCancel()
                },
                enabled = !cancelPending
            ) {
                Text(if (cancelPending) "正在取消…" else "取消剩余导入")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportSummarySheet(
    summary: ImportSummary,
    currentFolderId: String?,
    folderNames: Map<String, String>,
    onDismiss: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onMoveBookHere: (Book) -> Unit,
    onRetryFailed: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var movedBookIds by remember(summary) { mutableStateOf(emptySet<String>()) }
    val heading = when {
        summary.cancelled -> "导入已取消"
        summary.importedBooks.isEmpty() && summary.reusedBooks.isEmpty() && summary.errors.isNotEmpty() -> "导入未成功"
        else -> "导入完成"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.headlineSmall
            )

            if (summary.importedBooks.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "新增成功 ${summary.importedBooks.size} 本",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        summary.createdFolder?.let { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "已归入文件夹「${folder.name}」",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                FilledTonalButton(onClick = { onOpenFolder(folder.id) }) {
                                    Text("打开文件夹")
                                }
                            }
                        }
                    }
                }
            }

            if (summary.reusedBooks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "已在书架跳过 ${summary.reusedBooks.size} 本",
                        style = MaterialTheme.typography.titleSmall
                    )
                    summary.reusedBooks.forEach { book ->
                        val location = book.folderId?.let { folderNames[it] ?: "文件夹" } ?: "根书架"
                        val alreadyHere = book.folderId == currentFolderId
                        val moved = book.id in movedBookIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = book.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "当前位于：$location",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!alreadyHere && !moved) {
                                TextButton(
                                    onClick = {
                                        onMoveBookHere(book)
                                        movedBookIds = movedBookIds + book.id
                                    }
                                ) {
                                    Text("移到此处")
                                }
                            } else if (moved) {
                                Text(
                                    text = "已移到此处",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (summary.missingImageBooks.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Markdown 本地配图缺失",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        summary.missingImageBooks.forEach { (title, count) ->
                            Text(
                                text = "• 「$title」缺少 $count 张本地图片",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = "建议改用「从系统文件夹导入」，选择包含文档和图片目录的文件夹即可一并导入配图。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            if (summary.errors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "失败 ${summary.errors.size} 项",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    summary.errors.forEach { err ->
                        Text(
                            text = "• $err",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (summary.failedUris.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        FilledTonalButton(onClick = onRetryFailed) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("重试失败项")
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("完成")
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EmptyBookshelf(
    inFolder: Boolean,
    modifier: Modifier = Modifier,
    onImport: () -> Unit,
    onImportTree: () -> Unit,
    onCreateFolder: (() -> Unit)?
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            if (inFolder) Icons.Default.Folder else Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (inFolder) "文件夹还是空的" else "书架还是空的",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "支持 TXT / MD / EPUB / PDF / DOCX",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onImport) {
            Text("导入电子书")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onImportTree) {
            Text(if (inFolder) "从系统文件夹导入到此处" else "从系统文件夹导入")
        }
        if (onCreateFolder != null) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onCreateFolder) { Text("新建空文件夹") }
        }
    }
}

@Composable
fun shelfGridColumnCount(): Int {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return (widthDp / 140).coerceIn(3, 8)
}

@Composable
fun shelfGridCells(): GridCells = GridCells.Fixed(shelfGridColumnCount())

internal const val ShelfCardCoverAspect = 0.72f
internal val ShelfCardFooterHeight = 96.dp

@Composable
private fun ShelfCardFooter(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(ShelfCardFooterHeight)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.weight(1f))
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    item: ShelfItem.Folder,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    gesturesEnabled: Boolean = true,
    highlighted: Boolean = false,
    moveCandidate: Boolean = false,
    isCurrentMoveSource: Boolean = false
) {
    val borderColor = if (highlighted || moveCandidate) {
        MaterialTheme.colorScheme.primary
    } else {
        null
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (isCurrentMoveSource) 0.45f else 1f }
            .then(
                if (borderColor != null) {
                    Modifier.border(2.5.dp, borderColor, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
            )
            .then(
                if (gesturesEnabled) {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier
                }
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ShelfCardCoverAspect)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFFBBF24), Color(0xFFD97706))
                        )
                    )
            ) {
                val covers = item.previewCoverPaths
                if (covers.isNotEmpty()) {
                    FolderCoverCollage(
                        paths = covers,
                        revision = item.folder.updatedAt,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    )
                } else {
                    Icon(
                        Icons.Default.Folder,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(72.dp)
                    )
                }
                val badgeText = when {
                    moveCandidate -> "点此移入"
                    isCurrentMoveSource -> "当前所在"
                    else -> "文件夹"
                }
                val badgeBg = if (moveCandidate) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Black.copy(alpha = 0.45f)
                }
                val badgeFg = if (moveCandidate) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    Color.White
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeFg,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            ShelfCardFooter(title = item.folder.name) {
                Text(
                    "${item.bookCount} 本",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FolderCoverCollage(
    paths: List<String>,
    modifier: Modifier = Modifier,
    revision: Long = 0L
) {
    val bitmaps = paths.take(4).mapNotNull { p ->
        rememberDecodedCover(p, maxEdge = 240, revision = revision)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.2f))
    ) {
        when (bitmaps.size) {
            0 -> Unit
            1 -> Image(
                bitmap = bitmaps[0],
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            else -> {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        bitmaps.getOrNull(0)?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .padding(1.dp)
                            )
                        }
                        bitmaps.getOrNull(1)?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .padding(1.dp)
                            )
                        }
                    }
                    if (bitmaps.size > 2) {
                        Row(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            bitmaps.getOrNull(2)?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .padding(1.dp)
                                )
                            }
                            bitmaps.getOrNull(3)?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .padding(1.dp)
                                )
                            } ?: Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShelfBookCard(
    book: Book,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    selected: Boolean = false,
    selectionMode: Boolean = false,
    gesturesEnabled: Boolean = true,
    dimmed: Boolean = false,
    highlighted: Boolean = false,
    folderLabel: String? = null
) {
    val bookDir = remember(book.localPath) { CoverGenerator.bookDirOf(book.localPath) }
    val coverFile = remember(book.coverPath, bookDir) {
        when {
            !book.coverPath.isNullOrBlank() && File(book.coverPath).exists() ->
                File(book.coverPath)
            bookDir != null && CoverGenerator.coverFile(bookDir).exists() ->
                CoverGenerator.coverFile(bookDir)
            else -> null
        }
    }
    val excerpt = remember(book.id, bookDir, book.coverPath) {
        CoverGenerator.loadExcerpt(bookDir)
    }
    val coverBitmap = rememberDecodedCover(
        path = coverFile?.absolutePath,
        revision = book.updatedAt
    )

    val progressText = when {
        book.lastOpenedAt == 0L -> "未读"
        book.progressPercent >= 0.995f -> "已读完"
        else -> "已读 ${(book.progressPercent.coerceIn(0f, 1f) * 100f).roundToInt()}%"
    }
    val subtitleText = if (!folderLabel.isNullOrBlank()) {
        "$progressText · $folderLabel"
    } else {
        progressText
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (dimmed) 0.38f else 1f }
            .then(
                when {
                    highlighted -> Modifier.border(
                        2.5.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(16.dp)
                    )
                    selected -> Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(16.dp)
                    )
                    else -> Modifier
                }
            )
            .then(
                if (gesturesEnabled) {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier
                }
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ShelfCardCoverAspect)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            ) {
                when {
                    coverBitmap != null -> {
                        Image(
                            bitmap = coverBitmap,
                            contentDescription = "${book.title} 封面",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    !excerpt.isNullOrBlank() && book.format.isEbook -> {
                        TextExcerptCover(
                            title = book.title,
                            excerpt = excerpt,
                            format = book.format,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        FallbackCover(
                            title = book.title,
                            format = book.format,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    )
                }

                FormatBadge(
                    format = book.format,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                )

                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.surface
                                else Color.Black.copy(alpha = 0.45f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selected) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Outlined.Circle
                            },
                            contentDescription = if (selected) "已选中" else "未选中",
                            tint = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            ShelfCardFooter(title = book.title) {
                LinearProgressIndicator(
                    progress = { book.progressPercent.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TextExcerptCover(
    title: String,
    excerpt: String,
    format: BookFormat,
    modifier: Modifier = Modifier
) {
    val bg = when (format) {
        BookFormat.TXT -> listOf(Color(0xFFEEF4FF), Color(0xFFD6E6FF))
        BookFormat.MD -> listOf(Color(0xFFF3EEFF), Color(0xFFE4D9FF))
        BookFormat.EPUB -> listOf(Color(0xFFFFF1E8), Color(0xFFFFDCC8))
        BookFormat.DOCX -> listOf(Color(0xFFE8F7FC), Color(0xFFCDECF7))
        else -> listOf(Color(0xFFF5F5F5), Color(0xFFE0E0E0))
    }
    Box(
        modifier = modifier.background(Brush.verticalGradient(bg))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFFFCF5))
                .padding(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color(0x332563EB))
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = excerpt,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Serif,
                color = Color(0xFF334155),
                lineHeight = 16.sp,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FallbackCover(
    title: String,
    format: BookFormat,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(coverBrush(format))
            .padding(14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart)
        )
    }
}

@Composable
private fun FormatBadge(
    format: BookFormat,
    modifier: Modifier = Modifier
) {
    Text(
        text = format.displayLabel,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.95f),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

private fun coverBrush(format: BookFormat): Brush {
    val colors = when (format) {
        BookFormat.TXT -> listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8))
        BookFormat.MD -> listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))
        BookFormat.EPUB -> listOf(Color(0xFFF97316), Color(0xFFC2410C))
        BookFormat.PDF -> listOf(Color(0xFFEF4444), Color(0xFFB91C1C))
        BookFormat.DOCX -> listOf(Color(0xFF0EA5E9), Color(0xFF0369A1))
        BookFormat.COLLECTION -> listOf(Color(0xFF14B8A6), Color(0xFF0F766E))
    }
    return Brush.linearGradient(colors)
}
