package com.vibecoding.reader.ui.reader.text

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibecoding.reader.domain.model.EbookBlock
import com.vibecoding.reader.domain.model.PageTurnMode
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.reader.AutoPageTurn
import com.vibecoding.reader.domain.reader.InMemoryTextSource
import com.vibecoding.reader.domain.reader.ReadingGestures
import com.vibecoding.reader.domain.reader.TextSource
import com.vibecoding.reader.domain.reader.WindowedText
import com.vibecoding.reader.ui.common.ReadingLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

@Composable
fun TextReader(
    text: String,
    toc: List<TocEntry>,
    settings: ReadingSettings,
    textSource: TextSource? = null,
    totalLength: Int = textSource?.totalLength ?: text.length,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    blocks: List<EbookBlock> = emptyList(),
    @Suppress("UNUSED_PARAMETER")
    markdownSource: String? = null,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false,
    onStopAutoTurn: () -> Unit = {}
) {
    if (blocks.isNotEmpty()) {
        RichEbookReader(
            blocks = blocks,
            plainText = text,
            settings = settings,
            initialPosition = initialPosition,
            jumpPosition = jumpPosition,
            onJumpConsumed = onJumpConsumed,
            onProgress = onProgress,
            onToggleChrome = onToggleChrome,
            onDoubleTap = onDoubleTap,
            modifier = modifier,
            bottomSafeInset = bottomSafeInset,
            pauseAutoTurn = pauseAutoTurn,
            onStopAutoTurn = onStopAutoTurn
        )
        return
    }

    val source = textSource ?: InMemoryTextSource(text, toc)
    val length = if (totalLength > 0) totalLength else source.totalLength

    if (settings.pageTurnMode == PageTurnMode.VERTICAL) {
        SeamlessVerticalScrollReader(
            source = source,
            totalLength = length,
            toc = toc,
            settings = settings,
            initialPosition = initialPosition,
            jumpPosition = jumpPosition,
            onJumpConsumed = onJumpConsumed,
            onProgress = onProgress,
            onToggleChrome = onToggleChrome,
            onStopAutoTurn = onStopAutoTurn,
            modifier = modifier,
            bottomSafeInset = bottomSafeInset,
            pauseAutoTurn = pauseAutoTurn
        )
    } else {
        PagedTextReader(
            source = source,
            totalLength = length,
            toc = toc,
            settings = settings,
            initialPosition = initialPosition,
            jumpPosition = jumpPosition,
            onJumpConsumed = onJumpConsumed,
            onProgress = onProgress,
            onToggleChrome = onToggleChrome,
            onStopAutoTurn = onStopAutoTurn,
            modifier = modifier,
            bottomSafeInset = bottomSafeInset,
            pauseAutoTurn = pauseAutoTurn
        )
    }
}

private fun memoryWindow(source: TextSource): WindowedText? {
    val full = source.fullText ?: return null
    return WindowedText(full, 0, full.length, source.totalLength)
}

internal suspend fun loadChapterWindow(
    source: TextSource,
    chapters: List<ChapterRange>,
    index: Int
): WindowedText {
    memoryWindow(source)?.let { return it }
    if (chapters.isEmpty()) {
        return WindowedText("", 0, 0, source.totalLength)
    }
    val startIdx = (index - 1).coerceAtLeast(0)
    val endIdx = (index + 1).coerceAtMost(chapters.lastIndex)
    val start = chapters[startIdx].start
    val end = chapters[endIdx].end
    return withContext(Dispatchers.IO) {
        source.readRange(start, end)
    }
}

@Composable
internal fun rememberAlignedChapters(
    source: TextSource,
    totalLength: Int,
    toc: List<TocEntry>
): List<ChapterRange> {
    var chapters by remember(source, totalLength, toc) {
        mutableStateOf(
            if (source.fullText != null) {
                TextPaginator.buildChapters(totalLength, toc, source = source)
            } else {
                TextPaginator.buildChapters(totalLength, toc)
            }
        )
    }
    LaunchedEffect(source, totalLength, toc) {
        if (source.fullText == null) {
            chapters = withContext(Dispatchers.IO) {
                TextPaginator.buildChapters(totalLength, toc, source = source)
            }
        }
    }
    return chapters
}

private fun Modifier.readerEdgeGestureExclusion(edgePx: Float, bandHeightPx: Float): Modifier = this
    .systemGestureExclusion { coords ->
        val h = coords.size.height.toFloat()
        val bandH = min(h, bandHeightPx)
        val bottom = (h * 0.92f).coerceIn(bandH, h)
        val top = (bottom - bandH).coerceAtLeast(0f)
        Rect(left = 0f, top = top, right = edgePx, bottom = bottom)
    }
    .systemGestureExclusion { coords ->
        val w = coords.size.width.toFloat()
        val h = coords.size.height.toFloat()
        val bandH = min(h, bandHeightPx)
        val bottom = (h * 0.92f).coerceIn(bandH, h)
        val top = (bottom - bandH).coerceAtLeast(0f)
        Rect(left = (w - edgePx).coerceAtLeast(0f), top = top, right = w, bottom = bottom)
    }

@Composable
private fun ReaderBottomHintPill(
    text: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.72f),
            contentColor = Color.White,
            shadowElevation = 2.dp
        ) {
            Text(
                text = text.orEmpty(),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun PagedTextReader(
    source: TextSource,
    totalLength: Int,
    toc: List<TocEntry>,
    settings: ReadingSettings,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit,
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false
) {
    val density = LocalDensity.current
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val chapters = rememberAlignedChapters(source, totalLength, toc)
    var window by remember(totalLength) {
        mutableStateOf(memoryWindow(source) ?: WindowedText("", 0, 0, totalLength))
    }
    val bodyTypeface = rememberReaderTypeface(settings.fontFamilyId, sample = window.text)

    var chapterIndex by remember { mutableIntStateOf(0) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pages by remember { mutableStateOf<List<TextPageBreak>>(emptyList()) }
    var paginating by remember { mutableStateOf(true) }
    var showChapterLoadingHint by remember { mutableStateOf(false) }
    var boundaryHint by remember { mutableStateOf<String?>(null) }
    var boundaryHintSeq by remember { mutableIntStateOf(0) }
    var chapterLoadJob by remember { mutableStateOf<Job?>(null) }
    var preloadJob by remember { mutableStateOf<Job?>(null) }
    val pageCache = remember(
        source,
        chapters,
        viewport.width,
        viewport.height,
        settings.fontSizeSp,
        settings.lineSpacingMultiplier,
        settings.horizontalPaddingDp,
        settings.verticalPaddingDp,
        bodyTypeface,
        bottomSafeInset
    ) { mutableMapOf<Int, List<TextPageBreak>>() }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    val hPadPx = with(density) { settings.horizontalPaddingDp.dp.roundToPx() }
    val vPadPx = with(density) { settings.verticalPaddingDp.dp.roundToPx() }
    val footerPx = with(density) { ReadingLayout.pageFooterHeight.roundToPx() }
    val bottomSafePx = with(density) { bottomSafeInset.roundToPx() }
    val fontPx = with(density) { settings.fontSizeSp.sp.toPx() }
    val slideThresholdPx = with(density) { ReadingGestures.SLIDE_THRESHOLD_DP.dp.toPx() }
    val edgePx = with(density) { 24.dp.toPx() }
    val bandHeightPx = with(density) { 180.dp.toPx() }

    fun contentWidth(): Int = (viewport.width - hPadPx * 2).coerceAtLeast(1)
    fun contentHeight(): Int =
        (viewport.height - vPadPx * 2 - footerPx - bottomSafePx).coerceAtLeast(1)

    suspend fun paginateWindow(win: WindowedText, index: Int): List<TextPageBreak> {
        val ch = chapters.getOrNull(index) ?: return emptyList()
        val w = contentWidth()
        val h = contentHeight()
        val lineSpacing = settings.lineSpacingMultiplier
        return withContext(Dispatchers.Default) {
            val localPaint = TextPaginator.createPaint(fontPx, typeface = bodyTypeface)
            TextPaginator.paginateChapterWindow(
                window = win,
                chapterStart = ch.start,
                chapterEnd = ch.end,
                widthPx = w,
                heightPx = h,
                paint = localPaint,
                lineSpacingMultiplier = lineSpacing
            )
        }
    }

    suspend fun buildPages(index: Int): List<TextPageBreak> {
        val ch = chapters.getOrNull(index) ?: return emptyList()
        pageCache[index]?.let { cached ->
            if (window.contains(ch.start, ch.end)) return cached
            val loaded = loadChapterWindow(source, chapters, index)
            window = loaded
            return cached
        }
        val loaded = loadChapterWindow(source, chapters, index)
        window = loaded
        val result = paginateWindow(loaded, index)
        pageCache[index] = result
        return result
    }

    fun preloadAround(index: Int, win: WindowedText) {
        preloadJob?.cancel()
        preloadJob = scope.launch {
            for (target in listOf(index - 1, index + 1)) {
                if (target !in chapters.indices || pageCache.containsKey(target)) continue
                val ch = chapters[target]
                if (!win.contains(ch.start, ch.end)) continue
                val result = paginateWindow(win, target)
                if (!pageCache.containsKey(target)) pageCache[target] = result
            }
        }
    }

    fun showTransientHint(message: String) {
        boundaryHint = message
        boundaryHintSeq++
    }

    LaunchedEffect(boundaryHintSeq) {
        if (boundaryHint != null) {
            delay(1400L)
            boundaryHint = null
        }
    }

    fun switchChapter(targetChapter: Int, jumpToLastPage: Boolean) {
        val targetCh = chapters.getOrNull(targetChapter) ?: return
        val cached = pageCache[targetChapter]
        if (cached != null && window.contains(targetCh.start, targetCh.end)) {
            chapterLoadJob?.cancel()
            preloadJob?.cancel()
            chapterIndex = targetChapter
            pages = cached
            pageIndex = if (jumpToLastPage) {
                (cached.size - 1).coerceAtLeast(0)
            } else {
                0
            }
            paginating = false
            chapterLoadJob = scope.launch {
                val loaded = loadChapterWindow(source, chapters, targetChapter)
                if (chapterIndex == targetChapter) {
                    window = loaded
                    preloadAround(targetChapter, loaded)
                }
            }
            return
        }
        chapterLoadJob?.cancel()
        chapterLoadJob = scope.launch {
            paginating = true
            val hintJob = launch {
                delay(150L)
                showChapterLoadingHint = true
            }
            try {
                val result = buildPages(targetChapter)
                chapterIndex = targetChapter
                pages = result
                pageIndex = if (jumpToLastPage) {
                    (result.size - 1).coerceAtLeast(0)
                } else {
                    0
                }
                preloadAround(targetChapter, window)
            } finally {
                hintJob.cancel()
                showChapterLoadingHint = false
                paginating = false
            }
        }
    }

    LaunchedEffect(
        source,
        totalLength,
        chapters,
        viewport.width,
        viewport.height,
        settings.fontSizeSp,
        settings.lineSpacingMultiplier,
        settings.horizontalPaddingDp,
        settings.verticalPaddingDp,
        bodyTypeface,
        bottomSafeInset
    ) {
        chapterLoadJob?.cancel()
        preloadJob?.cancel()
        if (viewport.width <= 0 || viewport.height <= 0 || totalLength <= 0) {
            pages = emptyList()
            paginating = false
            return@LaunchedEffect
        }
        paginating = true
        val offset = pages.getOrNull(pageIndex)?.startOffset
            ?: (ReaderPosition.parse(initialPosition) as? ReaderPosition.CharOffset)?.offset
            ?: 0
        val chIdx = TextPaginator.chapterIndexForOffset(chapters, offset)
        chapterIndex = chIdx
        val result = buildPages(chIdx)
        pages = result
        pageIndex = TextPaginator.pageIndexForOffset(result, offset)
        paginating = false
        preloadAround(chIdx, window)
    }

    LaunchedEffect(jumpPosition) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val offset = (ReaderPosition.parse(jump) as? ReaderPosition.CharOffset)?.offset
        if (offset != null && viewport.width > 0 && totalLength > 0) {
            chapterLoadJob?.cancel()
            preloadJob?.cancel()
            paginating = true
            val chIdx = TextPaginator.chapterIndexForOffset(chapters, offset)
            chapterIndex = chIdx
            val result = buildPages(chIdx)
            pages = result
            pageIndex = TextPaginator.pageIndexForOffset(result, offset)
            paginating = false
            preloadAround(chIdx, window)
        }
        onJumpConsumed()
    }

    LaunchedEffect(pageIndex, pages, totalLength) {
        val page = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        onProgress(
            ReaderPosition.CharOffset(page.startOffset).serialize(),
            TextPaginator.progressForOffset(page.startOffset, totalLength)
        )
    }

    val allowSlide = ReadingGestures.allowsSlidePageTurn(settings.pageTurnMode)
    val autoActive = settings.autoPageTurnEnabled && !pauseAutoTurn && !paginating

    fun goPrev() {
        if (pageIndex > 0) {
            pageIndex--
            return
        }
        if (chapterIndex > 0) {
            switchChapter(chapterIndex - 1, jumpToLastPage = true)
        } else {
            showTransientHint("已是第一页")
        }
    }

    fun goNext(): Boolean {
        if (pageIndex < pages.lastIndex) {
            pageIndex++
            return true
        }
        if (chapterIndex < chapters.lastIndex) {
            switchChapter(chapterIndex + 1, jumpToLastPage = false)
            return true
        }
        showTransientHint("已读完全书")
        return false
    }

    LaunchedEffect(
        autoActive,
        settings.autoPageIntervalSec,
        pageIndex,
        chapterIndex,
        pages.size
    ) {
        if (!autoActive) return@LaunchedEffect
        while (isActive) {
            delay(AutoPageTurn.intervalMs(settings.autoPageIntervalSec))
            if (!goNext()) {
                onStopAutoTurn()
                break
            }
        }
    }

    val page = pages.getOrNull(pageIndex)
    val chapter = chapters.getOrNull(chapterIndex)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(settings.backgroundColor))
            .onSizeChanged { viewport = it }
            .readerEdgeGestureExclusion(edgePx, bandHeightPx)
            .pointerInput(pageIndex, pages.size, chapterIndex, settings.pageTurnMode) {
                detectTapGestures(
                    onTap = { offset ->
                        val action = ReadingGestures.resolveTap(
                            x = offset.x,
                            y = offset.y,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            mode = settings.pageTurnMode,
                            rightToLeft = false
                        )
                        when (action) {
                            ReadingGestures.TapAction.TOGGLE_CHROME -> onToggleChrome()
                            ReadingGestures.TapAction.PREV -> goPrev()
                            ReadingGestures.TapAction.NEXT -> goNext()
                            ReadingGestures.TapAction.NONE -> Unit
                        }
                    }
                )
            }
            .then(
                if (allowSlide) {
                    Modifier.pointerInput(pageIndex, pages.size, chapterIndex, slideThresholdPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onDragEnd = {
                                when (ReadingGestures.resolveHorizontalDrag(dragAccum, slideThresholdPx)) {
                                    ReadingGestures.SlideTurn.PREV -> goPrev()
                                    ReadingGestures.SlideTurn.NEXT -> goNext()
                                    null -> Unit
                                }
                                dragAccum = 0f
                            },
                            onDragCancel = { dragAccum = 0f },
                            onHorizontalDrag = { _, dx -> dragAccum += dx }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        when {
            paginating && pages.isEmpty() -> {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            page != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = settings.horizontalPaddingDp.dp,
                            end = settings.horizontalPaddingDp.dp,
                            top = settings.verticalPaddingDp.dp,
                            bottom = settings.verticalPaddingDp.dp + bottomSafeInset
                        )
                ) {
                    PageTextView(
                        text = window.text,
                        startOffset = window.toLocal(page.startOffset),
                        endOffset = window.toLocal(page.endOffset),
                        fontSizePx = fontPx,
                        lineSpacingMultiplier = settings.lineSpacingMultiplier,
                        textColor = Color(settings.textColor),
                        typeface = bodyTypeface,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                    val totalInChapter = pages.size.coerceAtLeast(1)
                    val label = if (settings.showStatusOverlay) {
                        "本章 ${pageIndex + 1} / $totalInChapter"
                    } else {
                        buildString {
                            append(pageIndex + 1)
                            append(" / ")
                            append(totalInChapter)
                            if (chapters.size > 1) {
                                append(" · ")
                                append(chapter?.title?.take(18).orEmpty())
                            }
                        }
                    }
                    Text(
                        text = label,
                        color = Color(settings.textColor).copy(alpha = 0.68f),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
            else -> {
                Text(
                    "暂无内容",
                    color = Color(settings.textColor),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        val activeHint = if (showChapterLoadingHint) "正在加载章节…" else boundaryHint
        ReaderBottomHintPill(
            text = activeHint,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomSafeInset + 20.dp)
        )
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun VerticalScrollReader(
    source: TextSource,
    totalLength: Int,
    toc: List<TocEntry>,
    settings: ReadingSettings,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit,
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val chapters = rememberAlignedChapters(source, totalLength, toc)
    var window by remember(totalLength) {
        mutableStateOf(memoryWindow(source) ?: WindowedText("", 0, 0, totalLength))
    }
    var chapterIndex by remember {
        mutableIntStateOf(
            TextPaginator.chapterIndexForOffset(
                chapters,
                (ReaderPosition.parse(initialPosition) as? ReaderPosition.CharOffset)?.offset ?: 0
            )
        )
    }
    var isFingerDown by remember { mutableStateOf(false) }
    var touchPaused by remember { mutableStateOf(false) }

    LaunchedEffect(isFingerDown) {
        if (isFingerDown) {
            touchPaused = true
        } else if (touchPaused) {
            delay(1500L)
            touchPaused = false
        }
    }

    val chapter = chapters.getOrNull(chapterIndex)
    LaunchedEffect(chapterIndex, chapters, source, totalLength) {
        window = loadChapterWindow(source, chapters, chapterIndex)
    }
    val blocks = remember(chapterIndex, window, chapters) {
        val ch = chapters.getOrNull(chapterIndex) ?: return@remember emptyList()
        if (!window.contains(ch.start, ch.end) && memoryWindow(source) == null) {
            return@remember emptyList()
        }
        val w = memoryWindow(source) ?: window
        TextPaginator.splitBlocksWindow(w, ch.start, ch.end)
    }

    val legacyBodyFamily = rememberReaderFontFamily(settings.fontFamilyId, sample = window.text)
    val listState = rememberLazyListState()
    var pendingScrollOffset by remember {
        mutableIntStateOf(
            (ReaderPosition.parse(initialPosition) as? ReaderPosition.CharOffset)?.offset ?: 0
        )
    }

    LaunchedEffect(blocks, pendingScrollOffset, chapterIndex) {
        if (blocks.isEmpty()) return@LaunchedEffect
        val target = pendingScrollOffset
        val idx = blocks.indexOfLast { it.startOffset <= target }.coerceAtLeast(0)
        listState.scrollToItem(idx)
    }

    LaunchedEffect(jumpPosition) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val offset = (ReaderPosition.parse(jump) as? ReaderPosition.CharOffset)?.offset
        if (offset != null) {
            chapterIndex = TextPaginator.chapterIndexForOffset(chapters, offset)
            pendingScrollOffset = offset
        }
        onJumpConsumed()
    }

    LaunchedEffect(listState, blocks, totalLength, chapterIndex) {
        snapshotFlow {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            val block = info?.index?.let { blocks.getOrNull(it) }
            block?.startOffset ?: chapter?.start ?: 0
        }
            .distinctUntilChanged()
            .sample(400)
            .collect { offset ->
                onProgress(
                    ReaderPosition.CharOffset(offset).serialize(),
                    TextPaginator.progressForOffset(offset, totalLength)
                )
            }
    }

    val autoActive = settings.autoPageTurnEnabled && !pauseAutoTurn
    val currentChapterReady = blocks.isNotEmpty() && chapter != null &&
        blocks.first().startOffset in chapter.start until chapter.end

    LaunchedEffect(
        autoActive,
        settings.autoScrollLinesPerSec,
        settings.fontSizeSp,
        settings.lineSpacingMultiplier,
        chapterIndex,
        currentChapterReady
    ) {
        if (!autoActive) return@LaunchedEffect
        val frameMs = 16L
        while (isActive) {
            if (touchPaused || !currentChapterReady) {
                delay(100L)
                continue
            }
            if (!listState.canScrollForward) {
                if (chapterIndex < chapters.lastIndex) {
                    chapterIndex++
                    pendingScrollOffset = chapters[chapterIndex].start
                    delay(200L)
                    continue
                } else {
                    onStopAutoTurn()
                    break
                }
            }
            val px = AutoPageTurn.scrollPxPerFrame(
                fontSizeSp = settings.fontSizeSp,
                lineSpacing = settings.lineSpacingMultiplier,
                density = density.density,
                linesPerSec = settings.autoScrollLinesPerSec,
                frameMs = frameMs
            )
            listState.scroll {
                scrollBy(px)
            }
            delay(frameMs)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(settings.backgroundColor))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    isFingerDown = true
                    touchPaused = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    isFingerDown = false
                }
            }
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = settings.horizontalPaddingDp.dp,
                end = settings.horizontalPaddingDp.dp,
                top = settings.verticalPaddingDp.dp,
                bottom = bottomSafeInset + 24.dp
            ),
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.pageTurnMode) {
                    detectTapGestures(
                        onTap = { offset ->
                            val action = ReadingGestures.resolveTap(
                                x = offset.x,
                                y = offset.y,
                                width = size.width.toFloat(),
                                height = size.height.toFloat(),
                                mode = settings.pageTurnMode,
                                rightToLeft = false
                            )
                            when (action) {
                                ReadingGestures.TapAction.TOGGLE_CHROME -> onToggleChrome()
                                ReadingGestures.TapAction.PREV -> {
                                    scope.launch {
                                        listState.animateScrollBy(-(size.height * 0.85f))
                                    }
                                }
                                ReadingGestures.TapAction.NEXT -> {
                                    scope.launch {
                                        listState.animateScrollBy(size.height * 0.85f)
                                    }
                                }
                                ReadingGestures.TapAction.NONE -> Unit
                            }
                        }
                    )
                }
        ) {
            if (chapters.size > 1) {
                item(key = "chapter-title") {
                    Text(
                        text = chapter?.title.orEmpty(),
                        color = Color(settings.textColor).copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    )
                }
            }

            items(items = blocks, key = { it.startOffset }) { block ->
                Text(
                    text = block.content,
                    color = Color(settings.textColor),
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp,
                    fontFamily = legacyBodyFamily,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (chapters.size > 1) {
                item(key = "chapter-nav") {
                    Spacer(Modifier.height(28.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasPrev = chapterIndex > 0
                        val hasNext = chapterIndex < chapters.lastIndex
                        TextButton(
                            onClick = {
                                if (hasPrev) {
                                    chapterIndex--
                                    pendingScrollOffset = chapters[chapterIndex].start
                                }
                            },
                            enabled = hasPrev
                        ) {
                            Text(
                                "‹ 上一章",
                                color = Color(settings.textColor).copy(alpha = if (hasPrev) 0.9f else 0.35f)
                            )
                        }
                        Text(
                            text = "${chapterIndex + 1} / ${chapters.size}",
                            color = Color(settings.textColor).copy(alpha = 0.68f),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        TextButton(
                            onClick = {
                                if (hasNext) {
                                    chapterIndex++
                                    pendingScrollOffset = chapters[chapterIndex].start
                                }
                            },
                            enabled = hasNext
                        ) {
                            Text(
                                "下一章 ›",
                                color = Color(settings.textColor).copy(alpha = if (hasNext) 0.9f else 0.35f)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}
