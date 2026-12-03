package com.vibecoding.reader.ui.reader.text

import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** 富内容块（含图片）；非空时优先用 RichEbookReader */
    blocks: List<EbookBlock> = emptyList(),
    @Suppress("UNUSED_PARAMETER")
    markdownSource: String? = null,
    /** 正文底部安全区：避开状态浮层 + 系统导航 */
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    /** 菜单/弹层打开时暂停自动翻页 */
    pauseAutoTurn: Boolean = false
) {
    // MD / EPUB 等带结构或图片的内容走富阅读器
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
            pauseAutoTurn = pauseAutoTurn
        )
        return
    }

    val source = textSource ?: InMemoryTextSource(text, toc)
    val length = if (totalLength > 0) totalLength else source.totalLength

    if (settings.pageTurnMode == PageTurnMode.VERTICAL) {
        VerticalScrollReader(
            source = source,
            totalLength = length,
            toc = toc,
            settings = settings,
            initialPosition = initialPosition,
            jumpPosition = jumpPosition,
            onJumpConsumed = onJumpConsumed,
            onProgress = onProgress,
            onToggleChrome = onToggleChrome,
            onDoubleTap = onDoubleTap,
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
            onDoubleTap = onDoubleTap,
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

private suspend fun loadChapterWindow(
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

/**
 * 左右翻页：只对当前章分页；StaticLayout 绘制；避免巨量 pageCount 的 Pager。
 * 窗口化 TXT 只解码当前章及前后各一章。
 */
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
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false
) {
    val density = LocalDensity.current
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val chapters = remember(totalLength, toc) {
        TextPaginator.buildChapters(totalLength, toc)
    }
    var window by remember(totalLength) {
        mutableStateOf(memoryWindow(source) ?: WindowedText("", 0, 0, totalLength))
    }

    var chapterIndex by remember { mutableIntStateOf(0) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pages by remember { mutableStateOf<List<TextPageBreak>>(emptyList()) }
    var paginating by remember { mutableStateOf(true) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    val hPadPx = with(density) { settings.horizontalPaddingDp.dp.roundToPx() }
    val vPadPx = with(density) { settings.verticalPaddingDp.dp.roundToPx() }
    val footerPx = with(density) { ReadingLayout.pageFooterHeight.roundToPx() }
    val bottomSafePx = with(density) { bottomSafeInset.roundToPx() }
    val fontPx = with(density) { settings.fontSizeSp.sp.toPx() }
    val textPaint = remember(fontPx) { TextPaginator.createPaint(fontPx) }

    fun contentWidth(): Int = (viewport.width - hPadPx * 2).coerceAtLeast(1)
    // 底边：版心下边距 + 页脚 + 状态浮层安全区
    fun contentHeight(): Int =
        (viewport.height - vPadPx * 2 - footerPx - bottomSafePx).coerceAtLeast(1)

    suspend fun buildPages(index: Int): List<TextPageBreak> {
        val ch = chapters.getOrNull(index) ?: return emptyList()
        val loaded = loadChapterWindow(source, chapters, index)
        window = loaded
        textPaint.textSize = fontPx
        return withContext(Dispatchers.Default) {
            TextPaginator.paginateChapterWindow(
                window = loaded,
                chapterStart = ch.start,
                chapterEnd = ch.end,
                widthPx = contentWidth(),
                heightPx = contentHeight(),
                paint = textPaint,
                lineSpacingMultiplier = settings.lineSpacingMultiplier
            )
        }
    }

    // 视口 / 版式变化：按当前偏移所在章重分页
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
        bottomSafeInset
    ) {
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
    }

    // 目录 / 书签跳转
    LaunchedEffect(jumpPosition) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val offset = (ReaderPosition.parse(jump) as? ReaderPosition.CharOffset)?.offset
        if (offset != null && viewport.width > 0 && totalLength > 0) {
            paginating = true
            val chIdx = TextPaginator.chapterIndexForOffset(chapters, offset)
            chapterIndex = chIdx
            val result = buildPages(chIdx)
            pages = result
            pageIndex = TextPaginator.pageIndexForOffset(result, offset)
            paginating = false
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
            scope.launch {
                paginating = true
                val prev = chapterIndex - 1
                val result = buildPages(prev)
                chapterIndex = prev
                pages = result
                pageIndex = (result.size - 1).coerceAtLeast(0)
                paginating = false
            }
        }
    }

    fun goNext(): Boolean {
        if (pageIndex < pages.lastIndex) {
            pageIndex++
            return true
        }
        if (chapterIndex < chapters.lastIndex) {
            scope.launch {
                paginating = true
                val next = chapterIndex + 1
                val result = buildPages(next)
                chapterIndex = next
                pages = result
                pageIndex = 0
                paginating = false
            }
            return true
        }
        return false
    }

    // 自动翻页：固定间隔下一页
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
            if (!goNext()) break
        }
    }

    val page = pages.getOrNull(pageIndex)
    val chapter = chapters.getOrNull(chapterIndex)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(settings.backgroundColor))
            .onSizeChanged { viewport = it }
            .pointerInput(pageIndex, pages.size, chapterIndex) {
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() },
                    onTap = { offset ->
                        if (
                            ReadingGestures.resolveTap(offset.x, size.width.toFloat()) ==
                            ReadingGestures.TapAction.TOGGLE_CHROME
                        ) {
                            onToggleChrome()
                        }
                    }
                )
            }
            .then(
                if (allowSlide) {
                    Modifier.pointerInput(pageIndex, pages.size, chapterIndex) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onDragEnd = {
                                when (ReadingGestures.resolveHorizontalDrag(dragAccum)) {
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
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                    val label = buildString {
                        append(pageIndex + 1)
                        append(" / ")
                        append(pages.size.coerceAtLeast(1))
                        if (chapters.size > 1) {
                            append(" · ")
                            append(chapter?.title?.take(18).orEmpty())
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
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false
) {
    val density = LocalDensity.current
    val chapters = remember(totalLength, toc) {
        TextPaginator.buildChapters(totalLength, toc)
    }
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
    // 竖滑自动滚：按行速换算像素
    LaunchedEffect(
        autoActive,
        settings.autoScrollLinesPerSec,
        settings.fontSizeSp,
        settings.lineSpacingMultiplier
    ) {
        if (!autoActive) return@LaunchedEffect
        val frameMs = 16L
        while (isActive) {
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
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { onDoubleTap() },
                        onTap = { offset ->
                            if (
                                ReadingGestures.resolveTap(offset.x, size.width.toFloat()) ==
                                ReadingGestures.TapAction.TOGGLE_CHROME
                            ) {
                                onToggleChrome()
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
                    fontFamily = FontFamily.Serif,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (chapters.size > 1) {
                item(key = "chapter-nav") {
                    Spacer(Modifier.height(28.dp))
                    // 左：上一章 · 右：下一章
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
