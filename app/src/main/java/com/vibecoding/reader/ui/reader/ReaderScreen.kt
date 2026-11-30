package com.vibecoding.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Slider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibecoding.reader.domain.bookshelf.BookCollection
import com.vibecoding.reader.domain.bookshelf.TocNavigation
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.Bookmark
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind
import com.vibecoding.reader.domain.reader.ReadingProgress
import com.vibecoding.reader.domain.reader.ScreenDim
import com.vibecoding.reader.domain.reader.StatusOverlayTitle
import com.vibecoding.reader.domain.reader.StatusOverlayVisibility
import com.vibecoding.reader.domain.search.TextSearch
import com.vibecoding.reader.ui.common.AppBottomStatusBar
import com.vibecoding.reader.ui.common.rememberReadingBottomSafeInset
import com.vibecoding.reader.ui.reader.pdf.PdfReader
import com.vibecoding.reader.ui.reader.text.TextReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.zIndex

private enum class SheetKind {
    TOC,
    BOOKMARKS,
    SETTINGS,
    SEARCH,
    BRIGHTNESS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit
) {
    val book by viewModel.book.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val jumpPosition by viewModel.jumpPosition.collectAsStateWithLifecycle()
    val pdfPageTexts by viewModel.pdfPageTexts.collectAsStateWithLifecycle()
    val pdfIndexMessage by viewModel.pdfIndexMessage.collectAsStateWithLifecycle()
    val pdfUnlockPassword by viewModel.pdfUnlockPassword.collectAsStateWithLifecycle()
    val collectionMembers by viewModel.collectionMembers.collectAsStateWithLifecycle()
    val currentMember by viewModel.currentMember.collectAsStateWithLifecycle()
    val readingBook = currentMember ?: book

    var showChrome by remember { mutableStateOf(false) }
    var sheetKind by remember { mutableStateOf<SheetKind?>(null) }
    var currentPosition by remember { mutableStateOf("") }
    var currentProgress by remember { mutableStateOf(0f) }
    var pdfPageCount by remember { mutableIntStateOf(0) }
    var snackMsg by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(snackMsg) {
        snackMsg?.let {
            snackbar.showSnackbar(it)
            snackMsg = null
        }
    }

    LaunchedEffect(currentMember?.id) {
        currentPosition = ""
        currentProgress = 0f
        pdfPageCount = 0
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (currentPosition.isNotBlank()) {
                    viewModel.saveProgressNow(currentPosition, currentProgress)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (currentPosition.isNotBlank()) {
                viewModel.saveProgressNow(currentPosition, currentProgress)
            }
        }
    }

    // 阅读不息屏：设置开启或自动翻页时保持亮屏；离开阅读页后恢复
    val view = LocalView.current
    val wantKeepOn = settings.keepScreenOn || settings.autoPageTurnEnabled
    DisposableEffect(wantKeepOn, view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = wantKeepOn
        onDispose {
            view.keepScreenOn = previous
        }
    }

    val innerPosition = currentPosition.ifBlank { content.initialPosition }
    val tocPosition = TocNavigation.displayPosition(innerPosition, currentMember?.id) ?: innerPosition
    val memberOrder = collectionMembers.map { it.id }
    val charOffset = (ReaderPosition.parse(innerPosition) as? ReaderPosition.CharOffset)?.offset
    val pdfPageIndex = (ReaderPosition.parse(innerPosition) as? ReaderPosition.PageIndex)?.page
    val chapterNav = remember(content.toc, tocPosition, memberOrder) {
        val nav = TocNavigation.resolveChapterNav(content.toc, tocPosition, memberOrder)
        ChapterNav(prev = nav.prev, next = nav.next, current = nav.current)
    }
    // 状态浮层左侧章节名：电子书用章，PDF 用大纲；合集用当前分卷的目录
    val overlayChapterTitle = remember(readingBook?.format, content.toc, tocPosition, charOffset, pdfPageIndex, currentMember) {
        val tocCurrent = chapterNav.current?.title
        when {
            tocCurrent != null && currentMember != null ->
                listOfNotNull(currentMember?.title, tocCurrent).joinToString(" · ")
            readingBook?.format == BookFormat.PDF -> StatusOverlayTitle.forPdf(content.toc, pdfPageIndex)
            readingBook?.format?.isEbook == true -> StatusOverlayTitle.forEbook(content.toc, charOffset)
            else -> tocCurrent
        }
    }

    val readingReady = book != null && !content.loading && content.error == null
    val pageBg = remember(readingBook?.format, settings.backgroundColor, settings.pdfBackgroundColor) {
        when (readingBook?.format) {
            BookFormat.PDF -> Color(settings.pdfBackgroundColor)
            null -> Color(settings.backgroundColor)
            else -> Color(settings.backgroundColor)
        }
    }
    // 正文底边安全区与浮层实际可见性同步：唤起菜单/弹层时不留状态栏占位
    val showStatusOverlay = StatusOverlayVisibility.visibleInReader(
        settingEnabled = settings.showStatusOverlay,
        chromeVisible = showChrome,
        overlaySheetVisible = sheetKind != null
    )
    val bottomSafeInset = rememberReadingBottomSafeInset(includeStatusOverlay = showStatusOverlay)
    val pauseAutoTurn = showChrome || sheetKind != null

    fun toggleAutoPageTurn() {
        val next = !settings.autoPageTurnEnabled
        viewModel.updateSettings(settings.copy(autoPageTurnEnabled = next))
        snackMsg = if (next) "已开启自动翻页" else "已关闭自动翻页"
    }

    fun addBookmarkAtCurrent() {
        val pos = currentPosition.ifBlank { content.initialPosition }
        if (pos.isBlank()) {
            snackMsg = "暂无位置可收藏"
            return
        }
        viewModel.addBookmarkAt(pos)
        snackMsg = "已添加书签"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Color.Transparent
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                content.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(16.dp))
                            Text(
                                content.loadingMessage ?: "正在打开…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp)
                            )
                        }
                    }
                }
                content.error != null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Text(
                                content.error ?: "打开失败",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            TextButton(onClick = { viewModel.reload() }) {
                                Text("重试")
                            }
                            TextButton(onClick = onBack) {
                                Text("返回")
                            }
                        }
                    }
                }
                book == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("书籍不存在")
                    }
                }
                else -> {
                    val dimAlpha = ScreenDim.overlayAlpha(settings.screenDim)
                    Box(Modifier.fillMaxSize()) {
                        // 内容区叠暗：draw 层不拦截触摸
                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    drawContent()
                                    if (dimAlpha > 0.001f) {
                                        drawRect(Color.Black.copy(alpha = dimAlpha))
                                    }
                                }
                        ) {
                            when (readingBook!!.format) {
                                BookFormat.TXT, BookFormat.MD, BookFormat.EPUB, BookFormat.DOCX -> {
                                    TextReader(
                                        text = content.text,
                                        toc = content.toc,
                                        textSource = content.textSource,
                                        totalLength = content.totalLength,
                                        settings = settings,
                                        initialPosition = content.initialPosition,
                                        jumpPosition = jumpPosition,
                                        onJumpConsumed = viewModel::consumeJump,
                                        onProgress = { pos, progress ->
                                            currentPosition = pos
                                            currentProgress = progress
                                            viewModel.saveProgress(pos, progress)
                                        },
                                        onToggleChrome = { showChrome = !showChrome },
                                        onDoubleTap = { toggleAutoPageTurn() },
                                        modifier = Modifier.fillMaxSize(),
                                        blocks = content.blocks,
                                        markdownSource = content.markdownSource,
                                        bottomSafeInset = bottomSafeInset,
                                        pauseAutoTurn = pauseAutoTurn
                                    )
                                }
                                BookFormat.COLLECTION -> { }
                                BookFormat.PDF -> {
                                    PdfReader(
                                        filePath = readingBook!!.localPath,
                                        settings = settings,
                                        initialPosition = content.initialPosition,
                                        jumpPosition = jumpPosition,
                                        onJumpConsumed = viewModel::consumeJump,
                                        onProgress = { pos, progress, _, count ->
                                            currentPosition = pos
                                            currentProgress = progress
                                            if (count > 0) pdfPageCount = count
                                            viewModel.saveProgress(pos, progress)
                                        },
                                        onToggleChrome = { showChrome = !showChrome },
                                        onDoubleTap = { toggleAutoPageTurn() },
                                        onPageCount = { pdfPageCount = it },
                                        modifier = Modifier.fillMaxSize(),
                                        bottomSafeInset = bottomSafeInset,
                                        pauseAutoTurn = pauseAutoTurn,
                                        storedPassword = pdfUnlockPassword,
                                        onPasswordVerified = viewModel::savePdfPassword
                                    )
                                }
                            }
                        }

                        // 顶栏：滑入 + 淡入唤起，替代生硬的出现/消失
                        AnimatedVisibility(
                            visible = showChrome,
                            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .zIndex(2f)
                        ) {
                            val isEbook = readingBook!!.format.isEbook
                            val textLen = content.totalLength
                            val canSeekEbook = isEbook && textLen > 0
                            val canSeekPdf = readingBook!!.format == BookFormat.PDF && pdfPageCount > 0
                            ReaderTopChrome(
                                title = if (currentMember != null) {
                                    "${book?.title ?: "合集"} · ${currentMember!!.title}"
                                } else {
                                    book?.title ?: "阅读"
                                },
                                progressPercent = currentProgress,
                                progressLabel = buildString {
                                    append("${(currentProgress.coerceIn(0f, 1f) * 100).toInt()}%")
                                    if (canSeekEbook) {
                                        val off = (ReaderPosition.parse(
                                            currentPosition.ifBlank { content.initialPosition }
                                        ) as? ReaderPosition.CharOffset)?.offset ?: 0
                                        append(" · ")
                                        append(off.coerceIn(0, textLen))
                                        append("/")
                                        append(textLen)
                                    } else if (canSeekPdf) {
                                        val page = (ReaderPosition.parse(
                                            currentPosition.ifBlank { content.initialPosition }
                                        ) as? ReaderPosition.PageIndex)?.page ?: 0
                                        append(" · 第 ")
                                        append(page + 1)
                                        append("/")
                                        append(pdfPageCount)
                                        append(" 页")
                                    }
                                },
                                onBack = {
                                    if (currentPosition.isNotBlank()) {
                                        viewModel.saveProgressNow(
                                            currentPosition,
                                            currentProgress
                                        )
                                    }
                                    onBack()
                                },
                                onOpenBookmarks = {
                                    sheetKind = SheetKind.BOOKMARKS
                                },
                                onAddBookmark = { addBookmarkAtCurrent() },
                                onSeekProgress = when {
                                    canSeekEbook -> { p ->
                                        val pos = ReadingProgress.positionFromProgress(p, textLen)
                                        currentPosition = pos
                                        currentProgress = p
                                        viewModel.jumpTo(pos)
                                        viewModel.saveProgress(pos, p)
                                    }
                                    canSeekPdf -> { p ->
                                        val pos = ReadingProgress.pagePositionFromProgress(
                                            p,
                                            pdfPageCount
                                        )
                                        currentPosition = pos
                                        currentProgress = p
                                        viewModel.jumpTo(pos)
                                        viewModel.saveProgress(pos, p)
                                    }
                                    else -> null
                                }
                            )
                        }

                        // 底栏：目录 / 搜索 / 亮度 / 设置（书签在顶栏），自下滑入
                        AnimatedVisibility(
                            visible = showChrome,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(2f)
                        ) {
                            val nextVolume = BookCollection.nextMember(
                                collectionMembers,
                                currentMember?.id.orEmpty()
                            )
                            ReaderBottomChrome(
                                hasChapters = content.toc.isNotEmpty(),
                                canPrevChapter = chapterNav.prev != null,
                                canNextChapter = chapterNav.next != null ||
                                    (currentProgress >= 0.999f && nextVolume != null),
                                onPrevChapter = {
                                    chapterNav.prev?.let {
                                        viewModel.jumpTo(it.position)
                                    }
                                },
                                onNextChapter = {
                                    val next = chapterNav.next
                                    if (next != null) {
                                        viewModel.jumpTo(next.position)
                                    } else if (nextVolume != null && viewModel.openNextVolume()) {
                                        snackMsg = "已进入下一分卷：${nextVolume.title}"
                                    }
                                },
                                onOpenToc = {
                                    sheetKind = SheetKind.TOC
                                },
                                onOpenSettings = {
                                    sheetKind = SheetKind.SETTINGS
                                },
                                showSearch = readingBook!!.format.isEbook || readingBook!!.format == BookFormat.PDF,
                                onOpenSearch = {
                                    sheetKind = SheetKind.SEARCH
                                },
                                onOpenBrightness = {
                                    sheetKind = SheetKind.BRIGHTNESS
                                }
                            )
                        }
                    }
                }
            }

            // 仅在沉浸阅读时显示；唤起菜单或弹层时隐藏，避免与底栏重叠
            if (showStatusOverlay) {
                AppBottomStatusBar(
                    progressPercent = if (readingReady) currentProgress else null,
                    chapterTitle = if (readingReady) overlayChapterTitle else null,
                    onBackground = pageBg,
                    applyNavPadding = true,
                    onLongPressHide = {
                        viewModel.updateSettings(settings.copy(showStatusOverlay = false))
                        snackMsg = "已隐藏状态栏，可在设置中开启"
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(1f)
                )
            }
        }
    }

    when (val kind = sheetKind) {
        SheetKind.SETTINGS -> {
            ModalBottomSheet(
                onDismissRequest = { sheetKind = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                ReaderSettingsPanel(
                    settings = settings,
                    format = readingBook?.format ?: BookFormat.TXT,
                    onChange = viewModel::updateSettings
                )
                Spacer(Modifier.height(24.dp))
            }
        }
        SheetKind.SEARCH -> {
            ModalBottomSheet(
                onDismissRequest = { sheetKind = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                SearchSheet(
                    indexMessage = if (book?.format == BookFormat.PDF) {
                        when {
                            pdfIndexMessage != null -> pdfIndexMessage
                            pdfPageTexts == null -> "正在准备文字索引…"
                            else -> null
                        }
                    } else null,
                    onSearch = { query -> viewModel.searchBook(query) },
                    onHit = { hit ->
                        viewModel.jumpTo(hit.position)
                        sheetKind = null
                        showChrome = false
                    }
                )
                Spacer(Modifier.height(24.dp))
            }
        }
        SheetKind.BRIGHTNESS -> {
            ModalBottomSheet(
                onDismissRequest = { sheetKind = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                BrightnessSheet(
                    screenDim = settings.screenDim,
                    onChange = { dim ->
                        viewModel.updateSettings(
                            settings.copy(screenDim = ScreenDim.clamp(dim))
                        )
                    }
                )
                Spacer(Modifier.height(24.dp))
            }
        }
        SheetKind.TOC, SheetKind.BOOKMARKS -> {
            ModalBottomSheet(
                onDismissRequest = { sheetKind = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                PanelSheet(
                    initialTab = if (kind == SheetKind.TOC) 0 else 1,
                    toc = content.toc,
                    bookmarks = bookmarks,
                    currentPosition = tocPosition,
                    onTocClick = {
                        viewModel.jumpTo(it.position)
                        sheetKind = null
                        showChrome = false
                    },
                    onBookmarkClick = {
                        viewModel.jumpTo(it.position)
                        sheetKind = null
                        showChrome = false
                    },
                    onDeleteBookmark = viewModel::deleteBookmark
                )
            }
        }
        null -> Unit
    }
}

/**
 * 顶栏：返回 + 居中书名 + 书签图标 + 可拖动进度条。
 */
@Composable
private fun ReaderTopChrome(
    title: String,
    progressPercent: Float,
    onBack: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onAddBookmark: () -> Unit,
    onSeekProgress: ((Float) -> Unit)? = null,
    progressLabel: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 系统状态栏已隐藏；保留少量顶边距，避免贴边
                .padding(top = 8.dp, bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回"
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 100.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = progressLabel
                            ?: "${(progressPercent.coerceIn(0f, 1f) * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        textAlign = TextAlign.Center
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenBookmarks) {
                        Icon(
                            Icons.Default.Bookmark,
                            contentDescription = "书签列表"
                        )
                    }
                    IconButton(onClick = onAddBookmark) {
                        Icon(
                            Icons.Default.BookmarkAdd,
                            contentDescription = "添加书签"
                        )
                    }
                }
            }
            if (onSeekProgress != null) {
                Slider(
                    value = progressPercent.coerceIn(0f, 1f),
                    onValueChange = onSeekProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
        }
    }
}

/**
 * 底栏：上一章/下一章 + 目录 / 搜索 / 亮度 / 设置。
 */
@Composable
private fun ReaderBottomChrome(
    hasChapters: Boolean,
    canPrevChapter: Boolean,
    canNextChapter: Boolean,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onOpenToc: () -> Unit,
    onOpenSettings: () -> Unit,
    showSearch: Boolean = false,
    onOpenSearch: () -> Unit = {},
    onOpenBrightness: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 贴底覆盖状态浮层，需自行避开系统导航/手势条
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            if (hasChapters) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onPrevChapter,
                        enabled = canPrevChapter,
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 8.dp,
                            vertical = 4.dp
                        )
                    ) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("上一章", fontSize = 14.sp)
                    }
                    TextButton(
                        onClick = onNextChapter,
                        enabled = canNextChapter,
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 8.dp,
                            vertical = 4.dp
                        )
                    ) {
                        Text("下一章", fontSize = 14.sp)
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomAction(
                    icon = Icons.AutoMirrored.Filled.List,
                    label = "目录",
                    onClick = onOpenToc
                )
                if (showSearch) {
                    BottomAction(
                        icon = Icons.Default.Search,
                        label = "搜索",
                        onClick = onOpenSearch
                    )
                }
                BottomAction(
                    icon = Icons.Default.BrightnessMedium,
                    label = "亮度",
                    onClick = onOpenBrightness
                )
                BottomAction(
                    icon = Icons.Default.Settings,
                    label = "设置",
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun BrightnessSheet(
    screenDim: Float,
    onChange: (Float) -> Unit
) {
    val percent = ScreenDim.toPercent(screenDim)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
    ) {
        Text("阅读亮度（应用内）", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "当前约 $percent%（不修改系统亮度，夜间可调暗护眼）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(16.dp))
        Slider(
            value = percent.toFloat(),
            onValueChange = { p ->
                onChange(ScreenDim.fromBrightnessPercent(p.toInt()))
            },
            valueRange = 30f..100f
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("暗", style = MaterialTheme.typography.labelMedium)
            Text("亮", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SearchSheet(
    onSearch: (String) -> List<TextSearch.Hit>,
    onHit: (TextSearch.Hit) -> Unit,
    indexMessage: String? = null
) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<TextSearch.Hit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(460.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text("全文搜索", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (!indexMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                indexMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text("关键词") },
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                IconButton(
                    onClick = {
                        scope.launch {
                            searching = true
                            hits = withContext(Dispatchers.Default) {
                                onSearch(query)
                            }
                            searching = false
                        }
                    }
                ) {
                    Icon(Icons.Default.Search, contentDescription = "搜索")
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = {
                scope.launch {
                    searching = true
                    hits = withContext(Dispatchers.Default) {
                        onSearch(query)
                    }
                    searching = false
                }
            },
            enabled = query.isNotBlank() && !searching
        ) { Text(if (searching) "搜索中…" else "搜索") }

        Spacer(Modifier.height(8.dp))
        Text(
            when {
                searching -> "正在搜索…"
                query.isBlank() -> "输入关键词后点击搜索"
                hits.isEmpty() -> "无匹配结果"
                else -> "共 ${hits.size} 处（最多显示 100）"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize()) {
            items(hits, key = { "${it.offset}-${it.snippet}" }) { hit ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onHit(hit) }
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        hit.snippet,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "位置 ${hit.offset}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(0.4f))
            }
        }
    }
}

@Composable
private fun BottomAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .width(72.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}

private data class ChapterNav(
    val prev: TocEntry?,
    val next: TocEntry?,
    val current: TocEntry?
)

/**
 * 上一章/下一章只在「章」之间跳转，跳过卷标题。
 */
private fun resolveChapterNav(toc: List<TocEntry>, offset: Int?): ChapterNav {
    val position = offset?.let { "char:$it" }
    val nav = TocNavigation.resolveChapterNav(toc, position)
    return ChapterNav(prev = nav.prev, next = nav.next, current = nav.current)
}

/** 当前阅读位置对应的目录项下标（含卷），用于目录列表定位。 */
private fun indexOfCurrentTocEntry(toc: List<TocEntry>, position: String?): Int =
    TocNavigation.indexOfCurrent(toc, position)

@Composable
private fun PanelSheet(
    initialTab: Int,
    toc: List<TocEntry>,
    bookmarks: List<Bookmark>,
    currentPosition: String,
    onTocClick: (TocEntry) -> Unit,
    onBookmarkClick: (Bookmark) -> Unit,
    onDeleteBookmark: (String) -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val currentIndex = remember(toc, currentPosition) {
        indexOfCurrentTocEntry(toc, currentPosition)
    }
    val listState = rememberLazyListState()

    // 打开目录时滚到当前章节（尽量居中）
    LaunchedEffect(tab, toc, currentIndex) {
        if (tab == 0 && toc.isNotEmpty()) {
            val target = currentIndex.coerceIn(0, toc.lastIndex)
            // 略微提前一点，让当前章出现在可视区中部
            val scrollTo = (target - 3).coerceAtLeast(0)
            listState.scrollToItem(scrollTo)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(460.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SheetTab(
                selected = tab == 0,
                label = "目录",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                onClick = { tab = 0 },
                modifier = Modifier.weight(1f)
            )
            SheetTab(
                selected = tab == 1,
                label = "书签",
                icon = Icons.Default.Bookmark,
                onClick = { tab = 1 },
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider()
        when (tab) {
            0 -> {
                if (toc.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "暂无目录\n（仅识别「第X章 / Chapter X」与「第X卷 / Volume X」）",
                            color = MaterialTheme.colorScheme.onSurface.copy(0.55f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = toc,
                            key = { index, entry -> "${entry.position}|${entry.title}|$index" }
                        ) { index, entry ->
                            val selected = index == currentIndex
                            val bg = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                Color.Transparent
                            }
                            val titleColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            Text(
                                text = entry.title,
                                color = titleColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(bg)
                                    .clickable { onTocClick(entry) }
                                    .padding(
                                        start = (16 + entry.level * 16).dp,
                                        end = 16.dp,
                                        top = 12.dp,
                                        bottom = 12.dp
                                    ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = when {
                                    selected -> FontWeight.SemiBold
                                    entry.kind == TocKind.VOLUME -> FontWeight.Bold
                                    entry.level == 0 -> FontWeight.Medium
                                    else -> FontWeight.Normal
                                }
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(0.4f)
                            )
                        }
                    }
                }
            }
            else -> {
                if (bookmarks.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无书签", color = MaterialTheme.colorScheme.onSurface.copy(0.55f))
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = bm.label ?: bm.position,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onBookmarkClick(bm) }
                                        .padding(12.dp)
                                )
                                IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除书签")
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTab(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = fg, fontWeight = FontWeight.Medium)
    }
}
