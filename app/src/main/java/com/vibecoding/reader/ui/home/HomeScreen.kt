package com.vibecoding.reader.ui.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibecoding.reader.di.AppContainer
import com.vibecoding.reader.domain.bookshelf.ShelfMovePick
import com.vibecoding.reader.domain.bookshelf.ShelfMoveTarget
import com.vibecoding.reader.domain.bookshelf.BookCollection
import com.vibecoding.reader.domain.bookshelf.ShelfDragSelect
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.ShelfItem
import com.vibecoding.reader.domain.reader.StatusOverlayVisibility
import com.vibecoding.reader.ui.bookshelf.BookshelfScreen
import com.vibecoding.reader.ui.bookshelf.ShelfDragAutoScroll
import com.vibecoding.reader.ui.bookshelf.rememberShelfDragSessionState
import com.vibecoding.reader.ui.bookshelf.shelfGridColumnCount
import com.vibecoding.reader.ui.bookshelf.shelfGridSelectGestures
import com.vibecoding.reader.ui.bookshelf.DeleteBooksConfirmDialog
import com.vibecoding.reader.ui.bookshelf.FolderNameDialog
import com.vibecoding.reader.ui.bookshelf.MoveConfirmDialog
import com.vibecoding.reader.ui.bookshelf.ShelfActionBottomBar
import com.vibecoding.reader.ui.bookshelf.ShelfMovePickBottomBar
import com.vibecoding.reader.ui.bookshelf.ShelfMovePickViewModel
import com.vibecoding.reader.ui.bookshelf.ShelfSelectionTopBar
import com.vibecoding.reader.ui.bookshelf.shelfGridCells
import com.vibecoding.reader.ui.bookshelf.BookshelfViewModel
import com.vibecoding.reader.ui.bookshelf.ShelfBookCard
import com.vibecoding.reader.ui.common.AppBottomStatusBar
import com.vibecoding.reader.ui.update.UpdateHost
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    container: AppContainer,
    rootFolders: List<BookFolder>,
    onOpenBook: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    movePickViewModel: ShelfMovePickViewModel
) {
    val tabs = listOf("最近阅读", "我的书架")
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // ViewModels 提到 Pager 外，避免左右滑时重复创建
    val recentVm: RecentViewModel = viewModel(
        factory = RecentViewModel.Factory(container.bookRepository)
    )
    val shelfVm: BookshelfViewModel = viewModel(
        key = "home-shelf-root",
        factory = BookshelfViewModel.Factory(
            bookRepository = container.bookRepository,
            folderRepository = container.folderRepository,
            shelfRepository = container.shelfRepository,
            bookImporter = container.bookImporter,
            folderId = null
        )
    )
    val recent by recentVm.recentBooks.collectAsStateWithLifecycle()
    val shelfUi by shelfVm.ui.collectAsStateWithLifecycle()
    val shelfItems by shelfVm.shelfItems.collectAsStateWithLifecycle()
    val recentSelection by recentVm.selection.collectAsStateWithLifecycle()
    val shelfSelection by shelfVm.selection.collectAsStateWithLifecycle()
    val movePick by movePickViewModel.state.collectAsStateWithLifecycle()
    var moreMenu by remember { mutableStateOf(false) }

    val onRecentTab = pagerState.currentPage == 0
    val selection = if (onRecentTab) recentSelection else shelfSelection
    val visibleBooks = if (onRecentTab) {
        recent
    } else {
        shelfItems.mapNotNull { (it as? ShelfItem.BookItem)?.book }
    }
    val selectedBooks = if (onRecentTab) {
        recent.filter { it.id in selection.selectedIds }
    } else {
        shelfVm.resolveBooks(selection.selectedIds)
    }
    val selecting = selection.active
    var dragSelectActive by remember { mutableStateOf(false) }
    val pickingMove = movePick.active
    val existingFolderIds = rootFolders.map { it.id }.toSet()

    var pendingDeleteBooks by remember { mutableStateOf<List<Book>?>(null) }
    var renameBook by remember { mutableStateOf<Book?>(null) }
    var pickingCoverFor by remember { mutableStateOf<Book?>(null) }
    var pendingMergeBooks by remember { mutableStateOf<List<Book>?>(null) }
    var pendingSplitBook by remember { mutableStateOf<Book?>(null) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val book = pickingCoverFor
        pickingCoverFor = null
        if (uri != null && book != null) {
            shelfVm.setBookCover(book, uri)
        }
    }

    fun exitSelection() {
        if (onRecentTab) recentVm.exitMultiSelect() else shelfVm.exitMultiSelect()
    }

    fun handleBack() {
        when {
            movePick.confirming -> movePickViewModel.cancelConfirm()
            movePick.active -> movePickViewModel.exit()
            else -> exitSelection()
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
    }

    BackHandler(enabled = pickingMove || selecting) { handleBack() }

    LaunchedEffect(pickingMove) {
        if (pickingMove && pagerState.currentPage != 1) {
            pagerState.scrollToPage(1)
        }
    }

    LaunchedEffect(shelfUi.message) {
        shelfUi.message?.let {
            snackbar.showSnackbar(it)
            shelfVm.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            if (pickingMove) {
                TopAppBar(
                    title = { Text("选择目标文件夹", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = { movePickViewModel.exit() }) {
                            Icon(Icons.Filled.Close, contentDescription = "取消移动")
                        }
                    }
                )
            } else if (selecting) {
                ShelfSelectionTopBar(
                    state = selection,
                    visibleBookIds = visibleBooks.map { it.id },
                    onExit = { exitSelection() },
                    onToggleSelectAll = {
                        if (onRecentTab) recentVm.toggleSelectAllVisible()
                        else shelfVm.toggleSelectAllVisible()
                    }
                )
            } else {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PrimaryTabRow(
                            selectedTabIndex = pagerState.currentPage,
                            modifier = Modifier.weight(1f)
                        ) {
                            tabs.forEachIndexed { index, title ->
                                Tab(
                                    selected = pagerState.currentPage == index,
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    },
                                    text = {
                                        Text(
                                            text = title,
                                            fontWeight = if (pagerState.currentPage == index) {
                                                FontWeight.SemiBold
                                            } else {
                                                FontWeight.Normal
                                            }
                                        )
                                    }
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { moreMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("检查更新") },
                                    onClick = {
                                        moreMenu = false
                                        container.updateController.checkManually()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        UpdateHost(
            controller = container.updateController,
            autoCheckOnEnter = true
        )
        // 内容全屏；底部状态叠在内容之上（不占 Scaffold bottomBar 条）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !selecting && !pickingMove && !dragSelectActive,
                beyondViewportPageCount = 1
            ) { page ->
                when (page) {
                    0 -> RecentReadingContent(
                        books = recent,
                        selectionActive = recentSelection.active,
                        selectedIds = recentSelection.selectedIds,
                        onOpenBook = onOpenBook,
                        onToggleSelect = recentVm::toggleSelection,
                        onApplySelection = recentVm::applySelection,
                        onDragSelectActive = { dragSelectActive = it },
                        onGoShelf = {
                            scope.launch { pagerState.animateScrollToPage(1) }
                        }
                    )
                    else -> BookshelfScreen(
                        viewModel = shelfVm,
                        onOpenBook = onOpenBook,
                        onOpenFolder = onOpenFolder,
                        rootFolders = rootFolders,
                        embeddedInHome = true,
                        movePickViewModel = movePickViewModel,
                        onDragSelectActive = { dragSelectActive = it }
                    )
                }
            }
            if (pickingMove) {
                ShelfMovePickBottomBar(
                    canOfferRoot = ShelfMovePick.canOfferRoot(movePick.books),
                    onPickRoot = { proposeMove(ShelfMoveTarget(null, ShelfMovePick.ROOT_LABEL)) },
                    onCancel = { movePickViewModel.exit() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            } else if (selecting) {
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
            } else if (StatusOverlayVisibility.visibleOnShelfHome(
                    importing = shelfUi.isImporting,
                    multiSelecting = selecting,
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
                shelfVm.deleteBooks(books)
                if (onRecentTab) recentVm.exitMultiSelect()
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
                shelfVm.mergeBooks(books, it)
                pendingMergeBooks = null
            }
        )
    }

    pendingSplitBook?.let { book ->
        DeleteBooksConfirmDialog(
            books = listOf(book),
            onDismiss = { pendingSplitBook = null },
            onConfirm = {
                shelfVm.splitCollection(book)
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
                shelfVm.renameBook(book, it)
                renameBook = null
            }
        )
    }

    if (movePick.confirming) {
        MoveConfirmDialog(
            state = movePick,
            onDismiss = { movePickViewModel.cancelConfirm() },
            onConfirm = {
                val target = movePick.pendingTarget
                val books = movePick.books
                if (target != null && books.isNotEmpty()) {
                    shelfVm.moveBooks(books, target.folderId)
                    recentVm.exitMultiSelect()
                }
                movePickViewModel.exit()
            }
        )
    }
}

@Composable
private fun RecentReadingContent(
    books: List<Book>,
    selectionActive: Boolean,
    selectedIds: Set<String>,
    onOpenBook: (String) -> Unit,
    onToggleSelect: (String) -> Unit,
    onApplySelection: (Set<String>) -> Unit,
    onDragSelectActive: (Boolean) -> Unit,
    onGoShelf: () -> Unit
) {
    if (books.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text("还没有最近阅读", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "打开任意书籍后，会出现在这里（最多 6 本）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(20.dp))
            TextButton(onClick = onGoShelf) { Text("去我的书架") }
        }
    } else {
        val gridState = rememberLazyGridState()
        val columnCount = shelfGridColumnCount()
        val dragSession = rememberShelfDragSessionState()
        val dragCards = remember(books) {
            books.map { ShelfDragSelect.Card(it.id, selectable = true) }
        }
        ShelfDragAutoScroll(
            session = dragSession,
            gridState = gridState,
            columnCount = columnCount,
            cards = dragCards,
            bottomInset = if (selectionActive) 96.dp else 0.dp,
            onSelectionChange = onApplySelection
        )
        LazyVerticalGrid(
            columns = shelfGridCells(),
            state = gridState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = if (selectionActive) 96.dp else 40.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .shelfGridSelectGestures(
                    enabled = true,
                    gridState = gridState,
                    columnCount = columnCount,
                    cards = dragCards,
                    selectedIds = selectedIds,
                    selectionActive = selectionActive,
                    session = dragSession,
                    onTap = { index ->
                        val book = books.getOrNull(index)
                        if (book != null) {
                            if (selectionActive) onToggleSelect(book.id) else onOpenBook(book.id)
                        }
                    },
                    onSelectionChange = onApplySelection,
                    onDragActive = onDragSelectActive
                )
        ) {
            items(books, key = { it.id }) { book ->
                ShelfBookCard(
                    book = book,
                    selected = book.id in selectedIds,
                    selectionMode = selectionActive,
                    gesturesEnabled = false,
                    onClick = {},
                    onLongClick = {}
                )
            }
        }
    }
}
