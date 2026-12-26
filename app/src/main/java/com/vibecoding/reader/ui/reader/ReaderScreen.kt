package com.vibecoding.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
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
import com.vibecoding.reader.domain.reader.ReadingGestures
import com.vibecoding.reader.domain.reader.ReadingProgress
import com.vibecoding.reader.domain.reader.ScreenDim
import com.vibecoding.reader.domain.reader.StatusOverlayTitle
import com.vibecoding.reader.domain.reader.StatusOverlayVisibility
import com.vibecoding.reader.domain.search.TextSearch
import com.vibecoding.reader.ui.common.AppBottomStatusBar
import com.vibecoding.reader.ui.common.AppBackground
import com.vibecoding.reader.ui.common.frostSurfaceAlpha
import com.vibecoding.reader.ui.common.contrastOn
import com.vibecoding.reader.ui.common.rememberReadingBottomSafeInset
import com.vibecoding.reader.ui.reader.pdf.PdfReader
import com.vibecoding.reader.ui.reader.text.TextReader
import com.vibecoding.reader.ui.theme.ReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class SheetKind {
    TOC,
    BOOKMARKS,
    SETTINGS,
    SEARCH,
    BRIGHTNESS
}

private data class SnackRequest(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

private data class InlineNotice(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    readerBackgroundPath: String? = null,
    readerFrostTransparency: Float = 0.65f
) {
    val book by viewModel.book.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val jumpPosition by viewModel.jumpPosition.collectAsStateWithLifecycle()
    val pdfPageTexts by viewModel.pdfPageTexts.collectAsStateWithLifecycle()
    val pdfIndexError by viewModel.pdfIndexError.collectAsStateWithLifecycle()
    val pdfUnlockPassword by viewModel.pdfUnlockPassword.collectAsStateWithLifecycle()
    val collectionMembers by viewModel.collectionMembers.collectAsStateWithLifecycle()
    val currentMember by viewModel.currentMember.collectAsStateWithLifecycle()
    val readingBook = currentMember ?: book
    val useReaderBackground = !readerBackgroundPath.isNullOrBlank() &&
        readingBook?.format?.isEbook == true
    val readerTextSettings = remember(settings, useReaderBackground) {
        if (useReaderBackground) {
            settings.copy(backgroundColor = settings.backgroundColor and 0x00FFFFFF)
        } else {
            settings
        }
    }

    var showChrome by remember { mutableStateOf(false) }
    var sheetKind by remember { mutableStateOf<SheetKind?>(null) }
    var currentPosition by remember { mutableStateOf("") }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var pdfPageCount by remember { mutableIntStateOf(0) }
    var lastJumpAnchor by remember(readingBook?.id) { mutableStateOf<Pair<String, String>?>(null) }
    var snackRequest by remember { mutableStateOf<SnackRequest?>(null) }
    var settingsNotice by remember { mutableStateOf<InlineNotice?>(null) }
    var tapGuideShown by remember { mutableStateOf(false) }
    var pendingTapGuide by remember { mutableStateOf(false) }
    var showTapGuide by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    fun showSnack(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        snackRequest = SnackRequest(
            id = System.nanoTime(),
            message = message,
            actionLabel = actionLabel,
            onAction = onAction
        )
    }

    LaunchedEffect(snackRequest?.id) {
        val req = snackRequest ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = req.message,
            actionLabel = req.actionLabel,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            req.onAction?.invoke()
        }
        if (snackRequest?.id == req.id) {
            snackRequest = null
        }
    }

    LaunchedEffect(settingsNotice?.id) {
        val notice = settingsNotice ?: return@LaunchedEffect
        delay(3000L)
        if (settingsNotice?.id == notice.id) {
            settingsNotice = null
        }
    }

    LaunchedEffect(sheetKind) {
        if (sheetKind != SheetKind.SETTINGS) {
            settingsNotice = null
        }
    }

    LaunchedEffect(pendingTapGuide, sheetKind, showChrome) {
        if (pendingTapGuide && sheetKind == null && !showChrome && !tapGuideShown) {
            tapGuideShown = true
            pendingTapGuide = false
            showTapGuide = true
        }
    }

    LaunchedEffect(showTapGuide) {
        if (showTapGuide) {
            delay(1800L)
            showTapGuide = false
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
    val memberOrder = remember(collectionMembers) { collectionMembers.map { it.id } }
    val memberTitleMap = remember(collectionMembers) { collectionMembers.associate { it.id to it.title } }
    val charOffset = (ReaderPosition.parse(innerPosition) as? ReaderPosition.CharOffset)?.offset
    val pdfPageIndex = (ReaderPosition.parse(innerPosition) as? ReaderPosition.PageIndex)?.page
    val chapterNav = remember(content.toc, tocPosition, memberOrder) {
        val nav = TocNavigation.resolveChapterNav(content.toc, tocPosition, memberOrder)
        ChapterNav(prev = nav.prev, next = nav.next, current = nav.current)
    }
    val memberToc = remember(content.toc, currentMember?.id) {
        val memberId = currentMember?.id
        if (memberId == null) {
            content.toc
        } else {
            content.toc.mapNotNull { entry ->
                val parsed = ReaderPosition.parse(entry.position) as? ReaderPosition.Collection
                    ?: return@mapNotNull null
                if (parsed.memberId != memberId) return@mapNotNull null
                entry.copy(position = parsed.inner.serialize())
            }
        }
    }
    val overlayChapterTitle = remember(
        readingBook?.format,
        content.toc,
        tocPosition,
        charOffset,
        pdfPageIndex,
        currentMember
    ) {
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
    val isPdfBook = readingBook?.format == BookFormat.PDF
    val pageBg = remember(readingBook?.format, settings.backgroundColor, settings.pdfBackgroundColor) {
        when (readingBook?.format) {
            BookFormat.PDF -> Color(settings.pdfBackgroundColor)
            null -> Color(settings.backgroundColor)
            else -> Color(settings.backgroundColor)
        }
    }
    val chromeDark = pageBg.luminance() < 0.35f
    val showStatusOverlay = StatusOverlayVisibility.visibleInReader(
        settingEnabled = settings.showStatusOverlay,
        chromeVisible = showChrome,
        overlaySheetVisible = sheetKind != null
    )
    val bottomSafeInset = rememberReadingBottomSafeInset(includeStatusOverlay = showStatusOverlay)
    val pauseAutoTurn = showChrome || sheetKind != null
    val snackbarBottomOffset by animateDpAsState(
        targetValue = if (showChrome) 188.dp else 0.dp,
        label = "snackbarBottomOffset"
    )

    fun currentAnchor(): Pair<String, String>? {
        val pos = currentPosition.ifBlank { content.initialPosition }
        if (pos.isBlank()) return null
        val label = if (isPdfBook && pdfPageCount > 0) {
            val page = (pdfPageIndex ?: ReadingProgress.pdfPageFromSliderValue(currentProgress, pdfPageCount))
                .coerceIn(0, pdfPageCount - 1)
            "第 ${page + 1} 页"
        } else {
            "${(currentProgress.coerceIn(0f, 1f) * 100f).roundToInt()}%"
        }
        return pos to label
    }

    fun recordJumpAnchor() {
        currentAnchor()?.let { lastJumpAnchor = it }
    }

    fun returnToLastAnchor() {
        val target = lastJumpAnchor ?: return
        val back = currentAnchor()
        lastJumpAnchor = if (back != null && back.first != target.first) back else null
        viewModel.jumpTo(target.first)
    }

    fun toggleAutoPageTurn() {
        val next = !settings.autoPageTurnEnabled
        viewModel.updateSettings(settings.copy(autoPageTurnEnabled = next))
        showSnack(if (next) "已开启自动翻页" else "已关闭自动翻页")
    }

    fun disableAutoPageTurn() {
        if (!settings.autoPageTurnEnabled) return
        viewModel.updateSettings(settings.copy(autoPageTurnEnabled = false))
        showSnack("已关闭自动翻页")
    }

    fun addBookmarkAtCurrent(showGlobalSnack: Boolean = true): Boolean {
        val pos = currentPosition.ifBlank { content.initialPosition }
        if (pos.isBlank()) {
            if (showGlobalSnack) showSnack("暂无位置可收藏")
            return false
        }
        viewModel.addBookmarkAt(pos)
        if (showGlobalSnack) showSnack("已添加书签")
        return true
    }

    fun handleSettingsChange(updated: ReadingSettings) {
        val oldMode = if (isPdfBook) settings.pdfPageTurnMode else settings.pageTurnMode
        val newMode = if (isPdfBook) updated.pdfPageTurnMode else updated.pageTurnMode
        if (newMode != oldMode && ReadingGestures.allowsTapPageTurn(newMode) && !tapGuideShown) {
            pendingTapGuide = true
        }
        viewModel.updateSettings(updated)
    }

    ReaderTheme(darkTheme = chromeDark) {
        Box(Modifier.fillMaxSize()) {
            if (useReaderBackground) {
                AppBackground(
                    path = readerBackgroundPath,
                    modifier = Modifier.matchParentSize(),
                    scrimAlpha = (1f - readerFrostTransparency).coerceIn(0.02f, 0.95f),
                    blurRadius = 16.dp
                )
            }
            Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = snackbarBottomOffset)
                )
            },
            containerColor = if (useReaderBackground) Color.Transparent else pageBg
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
                        val currentPdfPage = if (canSeekPdf) {
                            (pdfPageIndex ?: ReadingProgress.pdfPageFromSliderValue(currentProgress, pdfPageCount))
                                .coerceIn(0, pdfPageCount - 1)
                        } else {
                            0
                        }
                        val sliderProgress = if (canSeekPdf) {
                            ReadingProgress.sliderValueFromPdfPage(currentPdfPage, pdfPageCount)
                        } else {
                            currentProgress
                        }
                        val prevVolume = BookCollection.previousMember(
                            collectionMembers,
                            currentMember?.id.orEmpty()
                        )
                        val nextVolume = BookCollection.nextMember(
                            collectionMembers,
                            currentMember?.id.orEmpty()
                        )
                        val prevTargetMemberId = (ReaderPosition.parse(chapterNav.prev?.position)
                            as? ReaderPosition.Collection)?.memberId
                        val nextTargetMemberId = (ReaderPosition.parse(chapterNav.next?.position)
                            as? ReaderPosition.Collection)?.memberId
                        val willPrevCrossVolume = currentMember != null && (
                            (prevTargetMemberId != null && prevTargetMemberId != currentMember!!.id) ||
                                (chapterNav.prev == null && prevVolume != null)
                            )
                        val willNextCrossVolume = currentMember != null && (
                            (nextTargetMemberId != null && nextTargetMemberId != currentMember!!.id) ||
                                (chapterNav.next == null && nextVolume != null)
                            )
                        val showChapterButtons = content.toc.isNotEmpty() || prevVolume != null || nextVolume != null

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
                                            settings = readerTextSettings,
                                            initialPosition = content.initialPosition,
                                            jumpPosition = jumpPosition,
                                            onJumpConsumed = viewModel::consumeJump,
                                            onProgress = { pos, progress ->
                                                currentPosition = pos
                                                currentProgress = progress
                                                viewModel.saveProgress(pos, progress)
                                            },
                                            onToggleChrome = { showChrome = !showChrome },
                                            onDoubleTap = {},
                                            modifier = Modifier.fillMaxSize(),
                                            blocks = content.blocks,
                                            markdownSource = content.markdownSource,
                                            bottomSafeInset = bottomSafeInset,
                                            pauseAutoTurn = pauseAutoTurn,
                                            onStopAutoTurn = {
                                                if (settings.autoPageTurnEnabled) {
                                                    viewModel.updateSettings(settings.copy(autoPageTurnEnabled = false))
                                                }
                                            }
                                        )
                                    }
                                    BookFormat.COLLECTION -> {}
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
                                            onDoubleTap = {},
                                            onPageCount = { pdfPageCount = it },
                                            modifier = Modifier.fillMaxSize(),
                                            bottomSafeInset = bottomSafeInset,
                                            pauseAutoTurn = pauseAutoTurn,
                                            storedPassword = pdfUnlockPassword,
                                            onPasswordVerified = viewModel::savePdfPassword,
                                            onStopAutoTurn = {
                                                if (settings.autoPageTurnEnabled) {
                                                    viewModel.updateSettings(settings.copy(autoPageTurnEnabled = false))
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = showTapGuide,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(4f)
                            ) {
                                TapZoneGuideOverlay(
                                    rightToLeft = isPdfBook && settings.pdfRightToLeft,
                                    onDismiss = { showTapGuide = false }
                                )
                            }

                            AnimatedVisibility(
                                visible = readingReady &&
                                    settings.autoPageTurnEnabled &&
                                    !pauseAutoTurn &&
                                    !showChrome &&
                                    sheetKind == null,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 16.dp, bottom = bottomSafeInset + 10.dp)
                                    .zIndex(2f)
                            ) {
                                Surface(
                                    onClick = { disableAutoPageTurn() },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.78f),
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                    shadowElevation = 2.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PauseCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "自动翻页中 · 轻点停止",
                                            style = MaterialTheme.typography.labelMedium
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
                                    .zIndex(3f)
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
                                    .zIndex(3f)
                            ) {
                                ReaderBottomChrome(
                                    sliderProgress = sliderProgress,
                                    formatProgressLabel = { pct, isDragging ->
                                        buildString {
                                            val clamped = pct.coerceIn(0f, 1f)
                                            append("${(clamped * 100f).roundToInt()}%")
                                            if (canSeekEbook) {
                                                val estOff = (clamped * textLen)
                                                    .roundToInt()
                                                    .coerceIn(0, textLen)
                                                append(" · $estOff / $textLen 字")
                                            } else if (canSeekPdf) {
                                                val displayPage = if (isDragging) {
                                                    ReadingProgress.pdfPageFromSliderValue(clamped, pdfPageCount) + 1
                                                } else {
                                                    currentPdfPage + 1
                                                }
                                                append(" · 第 $displayPage / $pdfPageCount 页")
                                            }
                                        }
                                    },
                                    onSeekProgress = when {
                                        canSeekEbook -> { p ->
                                            recordJumpAnchor()
                                            val pos = ReadingProgress.positionFromProgress(p, textLen)
                                            currentPosition = pos
                                            currentProgress = p
                                            viewModel.jumpTo(pos)
                                            viewModel.saveProgress(pos, p)
                                        }
                                        canSeekPdf -> { p ->
                                            recordJumpAnchor()
                                            val targetPage = ReadingProgress.pdfPageFromSliderValue(p, pdfPageCount)
                                            val pos = ReaderPosition.PageIndex(targetPage).serialize()
                                            val progress = ReadingProgress.progressFromPdfPage(targetPage, pdfPageCount)
                                            currentPosition = pos
                                            currentProgress = progress
                                            viewModel.jumpTo(pos)
                                            viewModel.saveProgress(pos, progress)
                                        }
                                        else -> null
                                    },
                                    showChapterButtons = showChapterButtons,
                                    canPrevChapter = chapterNav.prev != null || prevVolume != null,
                                    canNextChapter = chapterNav.next != null || nextVolume != null,
                                    prevLabel = if (willPrevCrossVolume) "上一分卷" else "上一章",
                                    nextLabel = if (willNextCrossVolume) "下一分卷" else "下一章",
                                    isPrevCrossVolume = willPrevCrossVolume,
                                    isNextCrossVolume = willNextCrossVolume,
                                    onPrevChapter = {
                                        val prev = chapterNav.prev
                                        if (prev != null) {
                                            if (!willPrevCrossVolume) recordJumpAnchor()
                                            viewModel.jumpTo(prev.position)
                                            if (willPrevCrossVolume) {
                                                val targetTitle = prevTargetMemberId?.let { memberTitleMap[it] }
                                                showSnack(
                                                    if (!targetTitle.isNullOrBlank()) "已切换到上一分卷：$targetTitle"
                                                    else "已切换到上一分卷"
                                                )
                                            }
                                        } else if (prevVolume != null && viewModel.openPreviousVolume()) {
                                            showSnack("已进入上一分卷：${prevVolume.title}")
                                        }
                                    },
                                    onNextChapter = {
                                        val next = chapterNav.next
                                        if (next != null) {
                                            if (!willNextCrossVolume) recordJumpAnchor()
                                            viewModel.jumpTo(next.position)
                                            if (willNextCrossVolume) {
                                                val targetTitle = nextTargetMemberId?.let { memberTitleMap[it] }
                                                showSnack(
                                                    if (!targetTitle.isNullOrBlank()) "已切换到下一分卷：$targetTitle"
                                                    else "已切换到下一分卷"
                                                )
                                            }
                                        } else if (nextVolume != null && viewModel.openNextVolume()) {
                                            showSnack("已进入下一分卷：${nextVolume.title}")
                                        }
                                    },
                                    lastJumpAnchorLabel = lastJumpAnchor?.second,
                                    onReturnToLastAnchor = { returnToLastAnchor() },
                                    onOpenToc = { sheetKind = SheetKind.TOC },
                                    onOpenSettings = { sheetKind = SheetKind.SETTINGS },
                                    showSearch = isEbook || readingBook!!.format == BookFormat.PDF,
                                    onOpenSearch = { sheetKind = SheetKind.SEARCH },
                                    onOpenBrightness = { sheetKind = SheetKind.BRIGHTNESS },
                                    autoPageTurnEnabled = settings.autoPageTurnEnabled,
                                    onToggleAutoPageTurn = { toggleAutoPageTurn() },
                                    onDisableAutoPageTurn = { disableAutoPageTurn() }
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
                            showSnack(
                                message = "已隐藏底部状态栏",
                                actionLabel = "撤销",
                                onAction = {
                                    viewModel.updateSettings(
                                        viewModel.settings.value.copy(showStatusOverlay = true)
                                    )
                                }
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(1f)
                    )
                }
            }
        }
        }

        val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        val sheetBg = MaterialTheme.colorScheme.surfaceContainerLow.copy(
            alpha = frostSurfaceAlpha(readerFrostTransparency)
        )
        val sheetFg = MaterialTheme.colorScheme.onSurface
        val sheetBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)

        when (val kind = sheetKind) {
            SheetKind.SETTINGS -> {
                ModalBottomSheet(
                    onDismissRequest = { sheetKind = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = sheetShape,
                    containerColor = Color.Transparent,
                    contentColor = sheetFg,
                    tonalElevation = 0.dp,
                    scrimColor = Color.Transparent,
                    dragHandle = null
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = sheetShape,
                        color = sheetBg,
                        contentColor = sheetFg,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, sheetBorderColor)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BottomSheetDefaults.DragHandle()
                            AnimatedVisibility(visible = settingsNotice != null) {
                                settingsNotice?.let { notice ->
                                    InlineNoticeBar(
                                        notice = notice,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 8.dp)
                                    )
                                }
                            }
                            ReaderSettingsPanel(
                                settings = settings,
                                format = readingBook?.format ?: BookFormat.TXT,
                                onChange = ::handleSettingsChange,
                                onResetDefaults = {
                                    val snapshot = if (isPdfBook) {
                                        viewModel.resetPdfSettings()
                                    } else {
                                        viewModel.resetEbookSettings()
                                    }
                                    settingsNotice = InlineNotice(
                                        id = System.nanoTime(),
                                        message = "已恢复默认设置",
                                        actionLabel = "撤销",
                                        onAction = {
                                            viewModel.restoreSettings(snapshot)
                                            settingsNotice = null
                                        }
                                    )
                                }
                            )
                        }
                    }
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
                        isPdf = isPdfBook,
                        totalLength = content.totalLength,
                        toc = memberToc,
                        pdfIndexing = isPdfBook && pdfPageTexts == null && pdfIndexError == null,
                        indexError = if (isPdfBook) pdfIndexError else null,
                        onSearch = { query -> viewModel.searchBook(query) },
                        onHit = { hit ->
                            recordJumpAnchor()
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
                    containerColor = Color.Transparent,
                    contentColor = sheetFg,
                    tonalElevation = 0.dp,
                    scrimColor = Color.Transparent,
                    dragHandle = null
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = sheetShape,
                        color = sheetBg,
                        contentColor = sheetFg,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.dp, sheetBorderColor)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BottomSheetDefaults.DragHandle()
                            BrightnessSheet(
                                settings = settings,
                                isEbook = readingBook?.format?.isEbook != false,
                                onChange = viewModel::updateSettings
                            )
                        }
                    }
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
                        format = readingBook?.format ?: BookFormat.TXT,
                        toc = content.toc,
                        bookmarks = bookmarks,
                        currentPosition = tocPosition,
                        totalLength = content.totalLength,
                        memberOrder = memberOrder,
                        memberTitles = memberTitleMap,
                        onTocClick = {
                            recordJumpAnchor()
                            viewModel.jumpTo(it.position)
                            sheetKind = null
                            showChrome = false
                        },
                        onBookmarkClick = {
                            recordJumpAnchor()
                            viewModel.jumpTo(it.position)
                            sheetKind = null
                            showChrome = false
                        },
                        onAddBookmark = { addBookmarkAtCurrent(showGlobalSnack = false) },
                        onDeleteBookmark = viewModel::deleteBookmark,
                        onRestoreBookmark = viewModel::restoreBookmark
                    )
                }
            }
            null -> Unit
        }
    }
}

@Composable
private fun TapZoneGuideOverlay(
    rightToLeft: Boolean,
    onDismiss: () -> Unit
) {
    val leftLabel = if (rightToLeft) "下一页" else "上一页"
    val rightLabel = if (rightToLeft) "上一页" else "下一页"
    val borderColor = Color.White.copy(alpha = 0.42f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDismiss() })
            }
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(0.30f)
                    .fillMaxHeight()
                    .border(0.5.dp, borderColor),
                contentAlignment = Alignment.Center
            ) {
                TapZoneLabel(text = leftLabel)
            }
            Column(
                modifier = Modifier
                    .weight(0.40f)
                    .fillMaxHeight()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.22f)
                        .border(0.5.dp, borderColor),
                    contentAlignment = Alignment.Center
                ) {
                    TapZoneLabel(text = "上一页")
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.56f)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TapZoneLabel(text = "菜单")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (rightToLeft) "日漫阅读顺序 · 轻点任意处关闭" else "轻点任意处关闭",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.22f)
                        .border(0.5.dp, borderColor),
                    contentAlignment = Alignment.Center
                ) {
                    TapZoneLabel(text = "下一页")
                }
            }
            Box(
                modifier = Modifier
                    .weight(0.30f)
                    .fillMaxHeight()
                    .border(0.5.dp, borderColor),
                contentAlignment = Alignment.Center
            ) {
                TapZoneLabel(text = rightLabel)
            }
        }
    }
}

@Composable
private fun TapZoneLabel(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun InlineNoticeBar(
    notice: InlineNotice,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = notice.message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            if (!notice.actionLabel.isNullOrBlank() && notice.onAction != null) {
                TextButton(
                    onClick = notice.onAction,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = notice.actionLabel,
                        color = MaterialTheme.colorScheme.inversePrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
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
                    if (bookmarkCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(if (bookmarkCount > 99) "99+" else "$bookmarkCount")
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.Bookmark,
                                contentDescription = "书签列表，共 $bookmarkCount 条"
                            )
                        }
                    } else {
                        Icon(
                            Icons.Default.Bookmark,
                            contentDescription = "书签列表"
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun ReaderBottomChrome(
    sliderProgress: Float,
    formatProgressLabel: (Float, Boolean) -> String,
    onSeekProgress: ((Float) -> Unit)?,
    showChapterButtons: Boolean,
    canPrevChapter: Boolean,
    canNextChapter: Boolean,
    prevLabel: String,
    nextLabel: String,
    isPrevCrossVolume: Boolean,
    isNextCrossVolume: Boolean,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    lastJumpAnchorLabel: String?,
    onReturnToLastAnchor: () -> Unit,
    onOpenToc: () -> Unit,
    onOpenSettings: () -> Unit,
    showSearch: Boolean = false,
    onOpenSearch: () -> Unit = {},
    onOpenBrightness: () -> Unit = {},
    autoPageTurnEnabled: Boolean = false,
    onToggleAutoPageTurn: () -> Unit = {},
    onDisableAutoPageTurn: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var draftProgress by remember { mutableStateOf<Float?>(null) }
    val isDragging = draftProgress != null
    val displayProgress = (draftProgress ?: sliderProgress).coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} },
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
            if (onSeekProgress != null || showChapterButtons) {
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
                            text = formatProgressLabel(displayProgress, isDragging),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!lastJumpAnchorLabel.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                onClick = onReturnToLastAnchor,
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "返回 $lastJumpAnchorLabel",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (autoPageTurnEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                onClick = onDisableAutoPageTurn,
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    text = "自动翻页（已暂停） ×",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showChapterButtons) {
                            if (isPrevCrossVolume) {
                                TextButton(
                                    onClick = onPrevChapter,
                                    enabled = canPrevChapter,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ChevronLeft,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = prevLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onPrevChapter,
                                    enabled = canPrevChapter
                                ) {
                                    Icon(
                                        Icons.Default.ChevronLeft,
                                        contentDescription = prevLabel
                                    )
                                }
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
                                    .padding(horizontal = if (showChapterButtons) 4.dp else 8.dp)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (showChapterButtons) {
                            if (isNextCrossVolume) {
                                TextButton(
                                    onClick = onNextChapter,
                                    enabled = canNextChapter,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = nextLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onNextChapter,
                                    enabled = canNextChapter
                                ) {
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = nextLabel
                                    )
                                }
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
                    .padding(horizontal = 6.dp),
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
                    icon = if (autoPageTurnEnabled) {
                        Icons.Default.PauseCircleOutline
                    } else {
                        Icons.Default.PlayCircleOutline
                    },
                    label = if (autoPageTurnEnabled) "停止翻页" else "自动翻页",
                    active = autoPageTurnEnabled,
                    onClick = onToggleAutoPageTurn,
                    modifier = Modifier.weight(1f)
                )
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
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            val next = (percent - 10).coerceAtLeast(30)
                            onChange(
                                settings.copy(
                                    screenDim = ScreenDim.clamp(ScreenDim.fromBrightnessPercent(next))
                                )
                            )
                        },
                        enabled = percent > 30,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrightnessLow,
                            contentDescription = "降低亮度 10%",
                            modifier = Modifier.size(22.dp)
                        )
                    }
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
                    IconButton(
                        onClick = {
                            val next = (percent + 10).coerceAtMost(100)
                            onChange(
                                settings.copy(
                                    screenDim = ScreenDim.clamp(ScreenDim.fromBrightnessPercent(next))
                                )
                            )
                        },
                        enabled = percent < 100,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrightnessHigh,
                            contentDescription = "提高亮度 10%",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "应用内柔和叠暗，不改动系统亮度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    text = if (isEbook) "快捷切换纸面" else "页边背景",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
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
    isPdf: Boolean,
    totalLength: Int,
    toc: List<TocEntry>,
    pdfIndexing: Boolean,
    indexError: String?,
    onSearch: (String) -> List<TextSearch.Hit>,
    onHit: (TextSearch.Hit) -> Unit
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
                        enabled = query.isNotBlank() && !searching && !pdfIndexing
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "执行搜索")
                    }
                }
            }
        )

        if (pdfIndexing) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "正在建立全文索引，完成后即可搜索…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else if (!indexError.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = indexError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = when {
                searching -> "正在搜索…"
                pdfIndexing -> "索引准备完成后即可搜索"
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
                    itemsIndexed(hits, key = { idx, hit -> "$idx-${hit.position}" }) { _, hit ->
                        val displaySnippet = if (isPdf) {
                            hit.snippet.removePrefix("第 ${hit.offset + 1} 页：")
                        } else {
                            hit.snippet
                        }
                        val metaText = if (isPdf) {
                            val outline = StatusOverlayTitle.forPdf(toc, hit.offset)
                            if (!outline.isNullOrBlank()) {
                                "第 ${hit.offset + 1} 页 · $outline"
                            } else {
                                "第 ${hit.offset + 1} 页"
                            }
                        } else {
                            val chapter = StatusOverlayTitle.forEbook(toc, hit.offset)
                            val pct = (ReadingProgress.progressFromCharOffset(hit.offset, totalLength) * 100f)
                                .roundToInt()
                            if (!chapter.isNullOrBlank()) {
                                "$chapter · $pct%"
                            } else {
                                "进度 $pct%"
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onHit(hit) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = highlightSnippet(displaySnippet, submittedQuery, highlightColor),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
    active: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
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

private fun indexOfCurrentTocEntry(
    toc: List<TocEntry>,
    position: String?,
    memberOrder: List<String>
): Int = TocNavigation.indexOfCurrent(toc, position, memberOrder)

@Composable
private fun PanelSheet(
    initialTab: Int,
    format: BookFormat,
    toc: List<TocEntry>,
    bookmarks: List<Bookmark>,
    currentPosition: String,
    totalLength: Int,
    memberOrder: List<String>,
    memberTitles: Map<String, String>,
    onTocClick: (TocEntry) -> Unit,
    onBookmarkClick: (Bookmark) -> Unit,
    onAddBookmark: () -> Boolean,
    onDeleteBookmark: (String) -> Unit,
    onRestoreBookmark: (Bookmark) -> Unit
) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var inlineNotice by remember { mutableStateOf<InlineNotice?>(null) }
    val currentIndex = remember(toc, currentPosition, memberOrder) {
        indexOfCurrentTocEntry(toc, currentPosition, memberOrder)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(inlineNotice?.id) {
        val notice = inlineNotice ?: return@LaunchedEffect
        delay(3000L)
        if (inlineNotice?.id == notice.id) {
            inlineNotice = null
        }
    }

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

        AnimatedVisibility(visible = inlineNotice != null) {
            inlineNotice?.let { notice ->
                InlineNoticeBar(
                    notice = notice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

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
                        val emptyText = when (format) {
                            BookFormat.PDF -> "该 PDF 未包含内嵌目录"
                            BookFormat.EPUB, BookFormat.DOCX -> "该文档未包含目录信息"
                            else -> "暂无目录\n仅自动识别「第X章 / Chapter X」与「第X卷 / Volume X」"
                        }
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "当前第 ${currentIndex + 1} / ${toc.size} 项",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            val target = (currentIndex - 2).coerceAtLeast(0)
                                            listState.animateScrollToItem(target)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("定位当前章")
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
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
                                                start = (16 + entry.level.coerceIn(0, 8) * 14).dp,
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
                }
                else -> {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (bookmarks.isEmpty()) "暂无书签" else "共 ${bookmarks.size} 条书签",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            FilledTonalButton(
                                onClick = {
                                    if (onAddBookmark()) {
                                        inlineNotice = InlineNotice(
                                            id = System.nanoTime(),
                                            message = "已收藏当前位置"
                                        )
                                    } else {
                                        inlineNotice = InlineNotice(
                                            id = System.nanoTime(),
                                            message = "暂无位置可收藏"
                                        )
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.BookmarkAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("收藏当前位置")
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        if (bookmarks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "点击右上角按钮即可记录当前阅读位置",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                items(bookmarks, key = { it.id }) { bm ->
                                    val title = formatBookmarkTitle(bm, totalLength, memberTitles)
                                    val subtitle = formatBookmarkSubtitle(bm, toc, memberOrder, memberTitles)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(start = 4.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onBookmarkClick(bm) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (subtitle.isNotBlank()) {
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                val deleted = bm
                                                onDeleteBookmark(deleted.id)
                                                inlineNotice = InlineNotice(
                                                    id = System.nanoTime(),
                                                    message = "已删除书签",
                                                    actionLabel = "撤销",
                                                    onAction = {
                                                        onRestoreBookmark(deleted)
                                                        inlineNotice = null
                                                    }
                                                )
                                            }
                                        ) {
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
}

private fun isRawPositionToken(text: String): Boolean {
    return text.startsWith("char:") || text.startsWith("page:") || text.startsWith("coll:")
}

private fun formatReadablePosition(
    parsed: ReaderPosition?,
    totalLength: Int,
    memberTitles: Map<String, String>
): String {
    return when (parsed) {
        is ReaderPosition.PageIndex -> "第 ${parsed.page + 1} 页"
        is ReaderPosition.CharOffset -> {
            if (totalLength > 0) {
                val pct = (ReadingProgress.progressFromCharOffset(parsed.offset, totalLength) * 100f)
                    .roundToInt()
                "进度 $pct%"
            } else {
                "正文书签"
            }
        }
        is ReaderPosition.Collection -> {
            val innerText = formatReadablePosition(parsed.inner, totalLength, memberTitles)
            val vol = memberTitles[parsed.memberId]
            if (!vol.isNullOrBlank()) "$vol · $innerText" else innerText
        }
        null -> "书签位置"
    }
}

private fun formatBookmarkTitle(
    bm: Bookmark,
    totalLength: Int,
    memberTitles: Map<String, String>
): String {
    val cleanLabel = bm.label?.trim().orEmpty()
    if (cleanLabel.isNotEmpty() && !isRawPositionToken(cleanLabel)) {
        return cleanLabel
    }
    return formatReadablePosition(ReaderPosition.parse(bm.position), totalLength, memberTitles)
}

private fun formatBookmarkSubtitle(
    bm: Bookmark,
    toc: List<TocEntry>,
    memberOrder: List<String>,
    memberTitles: Map<String, String>
): String {
    val chapterTitle = when (val parsed = ReaderPosition.parse(bm.position)) {
        is ReaderPosition.Collection -> {
            val navTitle = TocNavigation.resolveChapterNav(toc, bm.position, memberOrder).current?.title
            val volTitle = memberTitles[parsed.memberId]
            listOfNotNull(volTitle, navTitle).distinct().joinToString(" · ").takeIf { it.isNotBlank() }
        }
        is ReaderPosition.PageIndex -> StatusOverlayTitle.forPdf(toc, parsed.page)
        is ReaderPosition.CharOffset -> StatusOverlayTitle.forEbook(toc, parsed.offset)
        null -> null
    }
    val timeText = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(bm.createdAt))
    return listOfNotNull(chapterTitle, timeText).joinToString(" · ")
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
            .heightIn(min = 48.dp)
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
