package com.vibecoding.reader.ui.bookshelf

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibecoding.reader.data.import.CoverGenerator
import com.vibecoding.reader.domain.bookshelf.BookCollection
import com.vibecoding.reader.domain.bookshelf.ShelfDragSelect
import com.vibecoding.reader.domain.bookshelf.ShelfMovePick
import com.vibecoding.reader.domain.bookshelf.ShelfMoveTarget
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.ShelfItem
import com.vibecoding.reader.domain.reader.StatusOverlayVisibility
import com.vibecoding.reader.ui.common.AppBottomStatusBar
import kotlinx.coroutines.launch
import java.io.File

private val importMimeTypes = arrayOf(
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
    /** 嵌入首页 Tab 时：根书架不显示独立顶栏（由首页 Tab 顶栏替代） */
    embeddedInHome: Boolean = false,
    movePickViewModel: ShelfMovePickViewModel,
    /** 拖选进行中：首页应关掉左右滑切 Tab，避免误切。 */
    onDragSelectActive: (Boolean) -> Unit = {}
) {
    val shelfItems by viewModel.shelfItems.collectAsStateWithLifecycle()
    val isShelfEmpty by viewModel.isShelfEmpty.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val movePick by movePickViewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingDeleteBooks by remember { mutableStateOf<List<Book>?>(null) }
    var pendingFolderAction by remember { mutableStateOf<BookFolder?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf<BookFolder?>(null) }
    var renameBook by remember { mutableStateOf<Book?>(null) }
    var pickingCoverFor by remember { mutableStateOf<Book?>(null) }
    var pendingMergeBooks by remember { mutableStateOf<List<Book>?>(null) }
    var pendingSplitBook by remember { mutableStateOf<Book?>(null) }
    var fabMenu by remember { mutableStateOf(false) }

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
        }
    }

    LaunchedEffect(ui.message) {
        // 嵌入首页时由 HomeScreen 统一展示，避免提示落在不可见的书架页
        if (embeddedInHome) return@LaunchedEffect
        ui.message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    val inFolder = ui.currentFolderId != null
    val showTopBar = inFolder || !embeddedInHome
    val visibleBookIds = shelfItems.mapNotNull { item ->
        (item as? ShelfItem.BookItem)?.book?.id
    }
    val selectedBooks = viewModel.resolveBooks(selection.selectedIds)
    val existingFolderIds = rootFolders.map { it.id }.toSet()
    val pickingMove = movePick.active

    fun handleBack() {
        when {
            movePick.confirming -> movePickViewModel.cancelConfirm()
            movePick.active -> movePickViewModel.exit()
            selection.active -> viewModel.exitMultiSelect()
        }
    }

    fun proposeMove(target: ShelfMoveTarget) {
        movePickViewModel.propose(target, existingFolderIds)?.let { reason ->
            scope.launch { snackbar.showSnackbar(reason) }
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
        topBar = {
            if (pickingMove && !embeddedInHome) {
                TopAppBar(
                    title = {
                        Text("选择目标文件夹", fontWeight = FontWeight.SemiBold)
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
                                if (inFolder) ui.currentFolderName ?: "文件夹"
                                else "我的书架",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (inFolder) "文件夹内 · 可继续导入"
                                else "本地阅读 · 文件夹与电子书",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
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
                    }
                )
            }
        },
        floatingActionButton = {
            if (!selection.active && !pickingMove) Box {
                FloatingActionButton(onClick = { fabMenu = true }) {
                    Icon(Icons.Default.Add, contentDescription = "添加")
                }
                DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("导入文件") },
                        onClick = {
                            fabMenu = false
                            picker.launch(importMimeTypes)
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Add, contentDescription = null)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (inFolder) "从系统文件夹导入到此处"
                                else "从系统文件夹导入"
                            )
                        },
                        onClick = {
                            fabMenu = false
                            treePicker.launch(null)
                        },
                        leadingIcon = {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                        }
                    )
                    if (!inFolder) {
                        DropdownMenuItem(
                            text = { Text("新建空文件夹") },
                            onClick = {
                                fabMenu = false
                                showCreateFolder = true
                            },
                            leadingIcon = {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                            }
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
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
                    onImport = { picker.launch(importMimeTypes) },
                    onCreateFolder = if (!inFolder) {
                        { showCreateFolder = true }
                    } else null
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        singleLine = true,
                        label = { Text("搜索书名或作者") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "清除搜索")
                                }
                            }
                        }
                    )
                    if (shelfItems.isEmpty() && searchQuery.isNotBlank()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "没有匹配「$searchQuery」的书或文件夹",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    } else {
                val gridState = rememberLazyGridState()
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
                val gridBottomPadding = when {
                    pickingMove || selection.active -> 96.dp
                    embeddedInHome -> 40.dp
                    else -> 16.dp
                }
                val cardGestures = pickingMove
                ShelfDragAutoScroll(
                    session = dragSession,
                    gridState = gridState,
                    columnCount = columnCount,
                    cards = dragCards,
                    bottomInset = if (pickingMove || selection.active) 96.dp else 0.dp,
                    onSelectionChange = viewModel::applySelection
                )
                LazyVerticalGrid(
                    columns = shelfGridCells(),
                    state = gridState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        // 嵌入首页时给底部状态浮层留一点滚动余量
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
                                        pickingMove -> { }
                                        selection.active -> viewModel.toggleSelection(item.book.id)
                                        else -> onOpenBook(item.book.id)
                                    }
                                    null -> { }
                                }
                            },
                            onLongPressTap = { index ->
                                val item = shelfItems.getOrNull(index)
                                if (item is ShelfItem.Folder && !pickingMove && !selection.active) {
                                    pendingFolderAction = item.folder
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
                                FolderCard(
                                    item = item,
                                    gesturesEnabled = cardGestures,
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
                                            pendingFolderAction = item.folder
                                        }
                                    }
                                )
                            }
                            is ShelfItem.BookItem -> {
                                ShelfBookCard(
                                    book = item.book,
                                    selected = item.book.id in selection.selectedIds,
                                    selectionMode = selection.active,
                                    gesturesEnabled = cardGestures,
                                    onClick = {
                                        when {
                                            pickingMove -> { }
                                            selection.active -> viewModel.toggleSelection(item.book.id)
                                            else -> onOpenBook(item.book.id)
                                        }
                                    },
                                    onLongClick = {
                                        when {
                                            pickingMove -> { }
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

            if (ui.isImporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("正在导入…")
                        }
                    }
                }
            }

            // 独立文件夹页：多选 / 点选移动目标底栏取代状态浮层；首页嵌入时由 HomeScreen 统一画
            if (!embeddedInHome && pickingMove) {
                ShelfMovePickBottomBar(
                    canOfferRoot = ShelfMovePick.canOfferRoot(movePick.books),
                    onPickRoot = { proposeMove(ShelfMoveTarget(null, ShelfMovePick.ROOT_LABEL)) },
                    onCancel = { movePickViewModel.exit() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            } else if (!embeddedInHome && selection.active) {
                ShelfActionBottomBar(
                    state = selection,
                    selectedBooks = selectedBooks,
                    onRename = {
                        selectedBooks.singleOrNull()?.let { renameBook = it }
                    },
                    onSetCover = {
                        selectedBooks.singleOrNull()?.let { book ->
                            pickingCoverFor = book
                            coverPicker.launch(arrayOf("image/*"))
                        }
                    },
                    onDelete = { pendingDeleteBooks = selectedBooks },
                    onMove = { startMovePick(selectedBooks) },
                    onMerge = { pendingMergeBooks = selectedBooks },
                    onSplit = { pendingSplitBook = selectedBooks.singleOrNull() },
                    onDisabledAction = { message ->
                        scope.launch { snackbar.showSnackbar(message) }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            } else if (!embeddedInHome &&
                StatusOverlayVisibility.visibleOnShelfHome(
                    importing = ui.isImporting,
                    multiSelecting = selection.active,
                    pickingMoveTarget = pickingMove
                )
            ) {
                AppBottomStatusBar(
                    progressPercent = null,
                    onBackground = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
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
        FolderNameDialog(
            title = "合并为合集",
            initial = BookCollection.defaultTitle(books),
            onDismiss = { pendingMergeBooks = null },
            onConfirm = {
                viewModel.mergeBooks(books, it)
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
            onConfirm = {
                viewModel.renameBook(book, it)
                renameBook = null
            }
        )
    }

    // 文件夹操作
    pendingFolderAction?.let { folder ->
        AlertDialog(
            onDismissRequest = { pendingFolderAction = null },
            title = { Text(folder.name) },
            text = { Text("管理此文件夹") },
            confirmButton = {
                TextButton(onClick = {
                    renameFolder = folder
                    pendingFolderAction = null
                }) { Text("重命名") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.deleteFolder(folder, deleteBooks = false)
                        pendingFolderAction = null
                    }) { Text("删除(书籍保留)") }
                    TextButton(onClick = {
                        viewModel.deleteFolder(folder, deleteBooks = true)
                        pendingFolderAction = null
                    }) { Text("删除全部") }
                    TextButton(onClick = { pendingFolderAction = null }) { Text("取消") }
                }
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

@Composable
private fun EmptyBookshelf(
    inFolder: Boolean,
    modifier: Modifier = Modifier,
    onImport: () -> Unit,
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
            modifier = Modifier.height(64.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (inFolder) "文件夹还是空的" else "书架还是空的",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (inFolder) "可导入文件，或从系统文件夹批量导入到此处"
            else "可导入文件 / 从系统文件夹导入，或新建空文件夹",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onImport) { Text("导入文件") }
        if (onCreateFolder != null) {
            TextButton(onClick = onCreateFolder) { Text("新建空文件夹") }
        }
    }
}

/**
 * 书架网格列数：卡片宽度随屏宽相对变化（约 1/3 屏宽起步），不写死 dp。
 * 手机约 3 列，大屏/平板 5–8 列。
 */
@Composable
fun shelfGridColumnCount(): Int {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return (widthDp / 140).coerceIn(3, 8)
}

@Composable
fun shelfGridCells(): GridCells = GridCells.Fixed(shelfGridColumnCount())

/** 书籍与文件夹卡片共用的封面比例、底部信息区高度，保证同一网格行视觉等高。 */
internal const val ShelfCardCoverAspect = 0.72f
internal val ShelfCardFooterHeight = 80.dp

@Composable
private fun ShelfCardFooter(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(ShelfCardFooterHeight)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    item: ShelfItem.Folder,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    gesturesEnabled: Boolean = true
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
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
                // 封面预览拼贴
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
                Text(
                    text = "文件夹",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            ShelfCardFooter(title = item.folder.name) {
                Text(
                    "${item.bookCount} 本",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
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
                // 2x2
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        bitmaps.getOrNull(0)?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.weight(1f).fillMaxSize().padding(1.dp)
                            )
                        }
                        bitmaps.getOrNull(1)?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.weight(1f).fillMaxSize().padding(1.dp)
                            )
                        }
                    }
                    if (bitmaps.size > 2) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            bitmaps.getOrNull(2)?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxSize().padding(1.dp)
                                )
                            }
                            bitmaps.getOrNull(3)?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxSize().padding(1.dp)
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
    onMove: () -> Unit = {},
    showMove: Boolean = false,
    gesturesEnabled: Boolean = true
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(16.dp)
                    )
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
            ) {
                when {
                    coverBitmap != null -> {
                        Image(
                            bitmap = coverBitmap,
                            contentDescription = "${book.title} 封面",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                    )
                                )
                        )
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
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

                FormatBadge(
                    format = book.format,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                )

                if (selectionMode) {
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
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    )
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
                    "${(book.progressPercent * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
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
