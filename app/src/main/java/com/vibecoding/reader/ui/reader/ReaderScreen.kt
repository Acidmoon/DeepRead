package com.vibecoding.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibecoding.reader.domain.bookshelf.BookCollection
import com.vibecoding.reader.domain.bookshelf.TocNavigation
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.Bookmark
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind
import com.vibecoding.reader.domain.reader.ReadingProgress
import com.vibecoding.reader.domain.reader.ScreenDim
import com.vibecoding.reader.domain.reader.StatusOverlayTitle
import com.vibecoding.reader.domain.reader.StatusOverlayVisibility
import com.vibecoding.reader.domain.search.TextSearch
import com.vibecoding.reader.ui.common.AppBottomStatusBar
import com.vibecoding.reader.ui.common.contrastOn
import com.vibecoding.reader.ui.common.rememberReadingBottomSafeInset
import com.vibecoding.reader.ui.reader.pdf.PdfReader
import com.vibecoding.reader.ui.reader.text.TextReader
import com.vibecoding.reader.ui.theme.ReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
    // 控制层明暗自适应当前阅读纸面亮度，避免夜间纸面弹出高亮白面板
    val chromeDark = pageBg.luminance() < 0.35f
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

    ReaderTheme(darkTheme = chromeDark) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = pageBg
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when {
                    content.loading -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(pageBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    content.loadingMessage ?: "正在打开…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = contrastOn(pageBg),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 32.dp)
                                )
                            }
                        }
                    }
                    content.error != null -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(pageBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Text(
                                    content.error ?: "打开失败",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = contrastOn(pageBg),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(20.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TextButton(onClick = onBack) {
                                        Text("返回书架")
                                    }
                                    FilledTonalButton(onClick = { viewModel.reload() }) {
                                        Text("重新加载")
                                    }
                                }
                            }
                        }
                    }
                    book == null -> {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(pageBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("书籍不存在", color = contrastOn(pageBg))
                        }
                    }
                    else -> {
                        val dimAlpha = ScreenDim.overlayAlpha(settings.screenDim)
                        val isEbook = readingBook!!.format.isEbook
                        val textLen = content.totalLength
                        val canSeekEbook = isEbook && textLen > 0
                        val canSeekPdf = readingBook!!.format == BookFormat.PDF && pdfPageCount > 0
                        val nextVolume = BookCollection.nextMember(
                            collectionMembers,
                            currentMember?.id.orEmpty()
                        )

                        Box(Modifier.fillMaxSize()) {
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

                            AnimatedVisibility(
                                visible = showChrome,
                                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .zIndex(2f)
                            ) {
                                ReaderTopChrome(
                                    title = if (currentMember != null) {
                                        "${book?.title ?: "合集"} · ${currentMember!!.title}"
                                    } else {
                                        book?.title ?: "阅读"
                                    },
                                    subtitle = overlayChapterTitle,
                                    bookmarkCount = bookmarks.size,
                                    onBack = {
                                        if (currentPosition.isNotBlank()) {
                                            viewModel.saveProgressNow(
                                                currentPosition,
                                                currentProgress
                                            )
                                        }
                                        onBack()
                                    },
                                    onOpenBookmarks = { sheetKind = SheetKind.BOOKMARKS },
                                    onAddBookmark = { addBookmarkAtCurrent() }
                                )
                            }

                            AnimatedVisibility(
                                visible = showChrome,
                                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .zIndex(2f)
                            ) {
                                ReaderBottomChrome(
                                    progressPercent = currentProgress,
                                    formatProgressLabel = { pct ->
                                        buildString {
                                            append("${(pct.coerceIn(0f, 1f) * 100).roundToInt()}%")
                                            if (canSeekEbook) {
                                                val estOff = (pct.coerceIn(0f, 1f) * textLen)
                                                    .roundToInt()
                                                    .coerceIn(0, textLen)
                                                append(" · $estOff / $textLen 字")
                                            } else if (canSeekPdf) {
                                                val estPage = ((pct.coerceIn(0f, 1f) * (pdfPageCount - 1))
                                                    .roundToInt()
                                                    .coerceIn(0, (pdfPageCount - 1).coerceAtLeast(0))) + 1
                                                append(" · 第 $estPage / $pdfPageCount 页")
                                            }
                                        }
                                    },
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
                                    },
                                    hasChapters = content.toc.isNotEmpty(),
                                    canPrevChapter = chapterNav.prev != null,
                                    canNextChapter = chapterNav.next != null ||
                                        (currentProgress >= 0.999f && nextVolume != null),
                                    onPrevChapter = {
                                        chapterNav.prev?.let { viewModel.jumpTo(it.position) }
                                    },
                                    onNextChapter = {
                                        val next = chapterNav.next
                                        if (next != null) {
                                            viewModel.jumpTo(next.position)
                                        } else if (nextVolume != null && viewModel.openNextVolume()) {
                                            snackMsg = "已进入下一分卷：${nextVolume.title}"
                                        }
                                    },
                                    onOpenToc = { sheetKind = SheetKind.TOC },
                                    onOpenSettings = { sheetKind = SheetKind.SETTINGS },
                                    showSearch = isEbook || readingBook!!.format == BookFormat.PDF,
                                    onOpenSearch = { sheetKind = SheetKind.SEARCH },
                                    onOpenBrightness = { sheetKind = SheetKind.BRIGHTNESS },
                                    autoPageTurnEnabled = settings.autoPageTurnEnabled
                                )
                            }
                        }
                    }
                }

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

        val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow
        val sheetFg = MaterialTheme.colorScheme.onSurface

        when (val kind = sheetKind) {
            SheetKind.SETTINGS -> {
                ModalBottomSheet(
                    onDismissRequest = { sheetKind = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = sheetShape,
                    containerColor = sheetBg,
                    contentColor = sheetFg,
                    dragHandle = { BottomSheetDefaults.DragHandle() }
                ) {
                    ReaderSettingsPanel(
                        settings = settings,
                        format = readingBook?.format ?: BookFormat.TXT,
                        onChange = viewModel::updateSettings
                    )
                }
            }
            SheetKind.SEARCH -> {
                ModalBottomSheet(
                    onDismissRequest = { sheetKind = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = sheetShape,
                    containerColor = sheetBg,
                    contentColor = sheetFg,
                    dragHandle = { BottomSheetDefaults.DragHandle() }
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
                }
            }
            SheetKind.BRIGHTNESS -> {
                ModalBottomSheet(
                    onDismissRequest = { sheetKind = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = sheetShape,
                    containerColor = sheetBg,
                    contentColor = sheetFg,
                    dragHandle = { BottomSheetDefaults.DragHandle() }
                ) {
                    BrightnessSheet(
                        settings = settings,
                        isEbook = readingBook?.format?.isEbook != false,
                        onChange = viewModel::updateSettings
                    )
                }
            }
            SheetKind.TOC, SheetKind.BOOKMARKS -> {
                ModalBottomSheet(
                    onDismissRequest = { sheetKind = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = sheetShape,
                    containerColor = sheetBg,
                    contentColor = sheetFg,
                    dragHandle = { BottomSheetDefaults.DragHandle() }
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
                        onAddBookmark = { addBookmarkAtCurrent() },
                        onDeleteBookmark = viewModel::deleteBookmark
                    )
                }
            }
            null -> Unit
        }
    }
}

@Composable
private fun ReaderTopChrome(
    title: String,
    subtitle: String?,
    bookmarkCount: Int,
    onBack: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onAddBookmark: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回书架"
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onAddBookmark) {
                    Icon(
                        Icons.Default.BookmarkAdd,
                        contentDescription = "添加书签"
                    )
                }
                IconButton(onClick = onOpenBookmarks) {
                    Icon(
                        Icons.Default.Bookmark,
                        contentDescription = if (bookmarkCount > 0) "书签列表，共 $bookmarkCount 条" else "书签列表"
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun ReaderBottomChrome(
    progressPercent: Float,
    formatProgressLabel: (Float) -> String,
    onSeekProgress: ((Float) -> Unit)?,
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
    autoPageTurnEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    var draftProgress by remember { mutableStateOf<Float?>(null) }
    val displayProgress = (draftProgress ?: progressPercent).coerceIn(0f, 1f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 8.dp)
        ) {
            if (onSeekProgress != null || hasChapters) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatProgressLabel(displayProgress),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (autoPageTurnEnabled) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "自动翻页中",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasChapters) {
                            IconButton(
                                onClick = onPrevChapter,
                                enabled = canPrevChapter
                            ) {
                                Icon(
                                    Icons.Default.ChevronLeft,
                                    contentDescription = "上一章"
                                )
                            }
                        }
                        if (onSeekProgress != null) {
                            Slider(
                                value = displayProgress,
                                onValueChange = { draftProgress = it },
                                onValueChangeFinished = {
                                    val target = draftProgress
                                    draftProgress = null
                                    if (target != null) {
                                        onSeekProgress(target.coerceIn(0f, 1f))
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = if (hasChapters) 4.dp else 8.dp)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (hasChapters) {
                            IconButton(
                                onClick = onNextChapter,
                                enabled = canNextChapter
                            ) {
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = "下一章"
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomAction(
                    icon = Icons.AutoMirrored.Filled.List,
                    label = "目录",
                    onClick = onOpenToc,
                    modifier = Modifier.weight(1f)
                )
                if (showSearch) {
                    BottomAction(
                        icon = Icons.Default.Search,
                        label = "搜索",
                        onClick = onOpenSearch,
                        modifier = Modifier.weight(1f)
                    )
                }
                BottomAction(
                    icon = Icons.Default.BrightnessMedium,
                    label = "亮度",
                    onClick = onOpenBrightness,
                    modifier = Modifier.weight(1f)
                )
                BottomAction(
                    icon = Icons.Default.Settings,
                    label = "设置",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BrightnessSheet(
    settings: ReadingSettings,
    isEbook: Boolean,
    onChange: (ReadingSettings) -> Unit
) {
    val percent = ScreenDim.toPercent(settings.screenDim)
    val dimmed = settings.screenDim > 0.001f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("亮度与纸色", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary
                )
                if (dimmed) {
                    Spacer(Modifier.width(4.dp))
                    TextButton(
                        onClick = { onChange(settings.copy(screenDim = 0f)) }
                    ) {
                        Text("恢复最亮")
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BrightnessLow,
                        contentDescription = "较暗",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Slider(
                        value = percent.toFloat(),
                        onValueChange = { p ->
                            onChange(
                                settings.copy(
                                    screenDim = ScreenDim.clamp(
                                        ScreenDim.fromBrightnessPercent(p.roundToInt())
                                    )
                                )
                            )
                        },
                        valueRange = 30f..100f,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.BrightnessHigh,
                        contentDescription = "较亮",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "应用内柔和叠暗，不改动系统亮度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = if (isEbook) "快捷切换纸面" else "页边背景",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))
                if (isEbook) {
                    EbookThemeSwatchRow(settings = settings, onChange = onChange)
                } else {
                    PdfBgSwatchRow(settings = settings, onChange = onChange)
                }
            }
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
    var submittedQuery by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<TextSearch.Hit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || searching) return
        submittedQuery = trimmed
        scope.launch {
            searching = true
            hits = withContext(Dispatchers.Default) {
                onSearch(trimmed)
            }
            searching = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 380.dp, max = 560.dp)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Text(
            text = "全文搜索",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        if (!indexMessage.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                indexMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text("输入关键词") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = ""
                                submittedQuery = ""
                                hits = emptyList()
                            }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "清空关键词")
                        }
                    }
                    IconButton(
                        onClick = { runSearch() },
                        enabled = query.isNotBlank() && !searching
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "执行搜索")
                    }
                }
            }
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = when {
                searching -> "正在搜索…"
                submittedQuery.isBlank() -> "输入关键词后按键盘搜索键或点击右侧图标"
                hits.isEmpty() -> "未找到“$submittedQuery”相关内容"
                else -> "找到 ${hits.size} 处匹配（最多显示 100 条）"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(10.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            if (hits.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (searching) "搜索中…" else "结果将显示在这里",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val highlightColor = MaterialTheme.colorScheme.primary
                LazyColumn(Modifier.fillMaxSize()) {
                    items(hits, key = { "${it.offset}-${it.snippet}" }) { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onHit(hit) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = highlightSnippet(hit.snippet, submittedQuery, highlightColor),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "位置 ${hit.offset}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

private fun highlightSnippet(snippet: String, query: String, color: Color) = buildAnnotatedString {
    if (query.isBlank()) {
        append(snippet)
        return@buildAnnotatedString
    }
    var start = 0
    while (start < snippet.length) {
        val idx = snippet.indexOf(query, startIndex = start, ignoreCase = true)
        if (idx < 0) {
            append(snippet.substring(start))
            break
        }
        if (idx > start) {
            append(snippet.substring(start, idx))
        }
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) {
            append(snippet.substring(idx, idx + query.length))
        }
        start = idx + query.length
    }
}

@Composable
private fun BottomAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class ChapterNav(
    val prev: TocEntry?,
    val next: TocEntry?,
    val current: TocEntry?
)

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
    onAddBookmark: () -> Unit,
    onDeleteBookmark: (String) -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val currentIndex = remember(toc, currentPosition) {
        indexOfCurrentTocEntry(toc, currentPosition)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(tab, toc, currentIndex) {
        if (tab == 0 && toc.isNotEmpty()) {
            val target = currentIndex.coerceIn(0, toc.lastIndex)
            val scrollTo = (target - 3).coerceAtLeast(0)
            listState.scrollToItem(scrollTo)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 380.dp, max = 560.dp)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SheetTab(
                    selected = tab == 0,
                    label = if (toc.isNotEmpty()) "目录 (${toc.size})" else "目录",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    onClick = { tab = 0 },
                    modifier = Modifier.weight(1f)
                )
                SheetTab(
                    selected = tab == 1,
                    label = if (bookmarks.isNotEmpty()) "书签 (${bookmarks.size})" else "书签",
                    icon = Icons.Default.Bookmark,
                    onClick = { tab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            when (tab) {
                0 -> {
                    if (toc.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "暂无目录\n仅自动识别「第X章 / Chapter X」与「第X卷 / Volume X」",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .background(bg)
                                        .clickable { onTocClick(entry) }
                                        .padding(
                                            start = (16 + entry.level * 14).dp,
                                            end = 16.dp,
                                            top = 12.dp,
                                            bottom = 12.dp
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Text(
                                        text = entry.title,
                                        color = titleColor,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = when {
                                            selected -> FontWeight.SemiBold
                                            entry.kind == TocKind.VOLUME -> FontWeight.Bold
                                            entry.level == 0 -> FontWeight.Medium
                                            else -> FontWeight.Normal
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (bookmarks.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Text(
                                    "还没有添加书签",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(14.dp))
                                FilledTonalButton(onClick = onAddBookmark) {
                                    Icon(
                                        Icons.Default.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("收藏当前位置")
                                }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(bookmarks, key = { it.id }) { bm ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .padding(start = 4.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = bm.label ?: bm.position,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onBookmarkClick(bm) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                    )
                                    IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "删除书签",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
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
    val bg = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(11.dp))
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            ),
        shape = RoundedCornerShape(11.dp),
        color = bg,
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = fg,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
