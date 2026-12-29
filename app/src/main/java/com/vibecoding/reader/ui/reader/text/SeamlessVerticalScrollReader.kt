package com.vibecoding.reader.ui.reader.text

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibecoding.reader.domain.model.PageTurnMode
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.reader.AutoPageTurn
import com.vibecoding.reader.domain.reader.ReadingGestures
import com.vibecoding.reader.domain.reader.TextSource
import com.vibecoding.reader.ui.common.ReadingLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private data class LoadedChapter(
    val index: Int,
    val title: String,
    val start: Int,
    val end: Int,
    val blocks: List<TextBlock>
)

private sealed interface VerticalItem {
    val key: String
    val offset: Int

    data class Header(val chapter: LoadedChapter) : VerticalItem {
        override val key: String = "chapter-${chapter.index}"
        override val offset: Int = chapter.start
    }

    data class BlockItem(
        val chapterIndex: Int,
        val block: TextBlock,
        val paragraphIndex: Int = 0,
        val text: String = block.content
    ) : VerticalItem {
        override val key: String = "block-$chapterIndex-${block.startOffset}-$paragraphIndex"
        override val offset: Int = block.startOffset
    }
}

private data class ScrollAnchor(val key: String, val offset: Int)

/**
 * 上下滚动阅读：把相邻章节的正文块连续拼在同一个 LazyColumn 中，
 * 滚动接近底部/顶部时自动加载下一章/上一章，章节切换不再打断滚动。
 */
@OptIn(FlowPreview::class)
@Composable
internal fun SeamlessVerticalScrollReader(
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
    val initialOffset = remember(initialPosition) {
        (ReaderPosition.parse(initialPosition) as? ReaderPosition.CharOffset)?.offset ?: 0
    }
    var sections by remember(source, totalLength, toc) { mutableStateOf<List<LoadedChapter>>(emptyList()) }
    var pendingScrollOffset by remember(source, totalLength, toc) { mutableStateOf<Int?>(initialOffset) }
    var restoreAnchor by remember { mutableStateOf<ScrollAnchor?>(null) }
    var loadingNext by remember { mutableStateOf(false) }
    var loadingPrev by remember { mutableStateOf(false) }
    var isFingerDown by remember { mutableStateOf(false) }
    var touchPaused by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val chapterByIndex = remember(chapters) { chapters.associateBy { it.index } }
    val loadedText = remember(sections) {
        buildString {
            sections.forEach { chapter -> chapter.blocks.forEach { append(it.content) } }
        }
    }
    val bodyFamily = rememberReaderFontFamily(settings.fontFamilyId, sample = loadedText)
    val sidePad = rememberReaderSidePadding(settings.horizontalPaddingDp, settings.fontSizeSp)
    val trackingEm = ReaderFont.fromId(settings.fontFamilyId).trackingEm()
    val lineSpacing = settings.lineSpacingMultiplier.coerceIn(1.35f, 2.2f)
    val paragraphGap = with(density) { (settings.fontSizeSp * ReaderMeasure.PARAGRAPH_GAP_EM).sp.toDp() }
    val secondaryColor = ReaderPalette.secondary(
        Color(settings.textColor),
        Color(settings.backgroundColor)
    )
    val items = remember(sections) {
        buildList {
            sections.forEach { chapter ->
                add(VerticalItem.Header(chapter))
                chapter.blocks.forEach { block ->
                    var paragraphIndex = 0
                    block.content.split('\n').forEach { raw ->
                        val paragraph = raw.trimEnd('\r')
                        if (paragraph.isNotBlank()) {
                            add(
                                VerticalItem.BlockItem(
                                    chapterIndex = chapter.index,
                                    block = block,
                                    paragraphIndex = paragraphIndex++,
                                    text = paragraph
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    val itemsState = rememberUpdatedState(items)

    suspend fun loadChapter(index: Int): LoadedChapter? {
        val ch = chapters.getOrNull(index) ?: return null
        return withContext(Dispatchers.IO) {
            val win = loadChapterWindow(source, chapters, index)
            val blocks = TextPaginator.splitBlocksWindow(win, ch.start, ch.end)
            LoadedChapter(index, ch.title, ch.start, ch.end, blocks)
        }
    }

    suspend fun ensureNext(): Boolean {
        if (loadingNext) return false
        val current = sections
        val nextIndex = (current.maxOfOrNull { it.index } ?: return false) + 1
        if (nextIndex > chapters.lastIndex) return false
        loadingNext = true
        return try {
            val loaded = loadChapter(nextIndex) ?: return false
            if (sections.none { it.index == loaded.index }) {
                sections = (sections + loaded).sortedBy { it.index }
            }
            true
        } finally {
            loadingNext = false
        }
    }

    suspend fun ensurePrev(): Boolean {
        if (loadingPrev) return false
        val current = sections
        val prevIndex = (current.minOfOrNull { it.index } ?: return false) - 1
        if (prevIndex < 0) return false
        val firstInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull()
        val anchorKey = firstInfo?.key as? String
        val anchor = if (anchorKey != null) ScrollAnchor(anchorKey, firstInfo.offset) else null
        loadingPrev = true
        return try {
            val loaded = loadChapter(prevIndex) ?: return false
            if (sections.none { it.index == loaded.index }) {
                restoreAnchor = anchor
                sections = (listOf(loaded) + sections).sortedBy { it.index }
            }
            true
        } finally {
            loadingPrev = false
        }
    }

    LaunchedEffect(source, totalLength, chapters) {
        if (chapters.isEmpty()) {
            sections = emptyList()
            return@LaunchedEffect
        }
        val targetIdx = TextPaginator.chapterIndexForOffset(chapters, initialOffset)
        val initial = ArrayList<LoadedChapter>()
        for (i in (targetIdx - 1)..(targetIdx + 1)) {
            if (i in chapters.indices) loadChapter(i)?.let { initial += it }
        }
        sections = initial.sortedBy { it.index }
    }

    LaunchedEffect(items, pendingScrollOffset) {
        val target = pendingScrollOffset ?: return@LaunchedEffect
        if (items.isEmpty()) return@LaunchedEffect
        val idx = items.indexOfLast { it.offset <= target }.coerceAtLeast(0)
        listState.scrollToItem(idx)
        pendingScrollOffset = null
    }

    LaunchedEffect(items, restoreAnchor) {
        val anchor = restoreAnchor ?: return@LaunchedEffect
        val idx = items.indexOfFirst { it.key == anchor.key }
        if (idx >= 0) listState.scrollToItem(idx, anchor.offset)
        restoreAnchor = null
    }

    LaunchedEffect(jumpPosition) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val offset = (ReaderPosition.parse(jump) as? ReaderPosition.CharOffset)?.offset
        if (offset != null && chapters.isNotEmpty()) {
            val targetIdx = TextPaginator.chapterIndexForOffset(chapters, offset)
            val loaded = ArrayList<LoadedChapter>()
            for (i in (targetIdx - 1)..(targetIdx + 1)) {
                if (i in chapters.indices) loadChapter(i)?.let { loaded += it }
            }
            sections = loaded.sortedBy { it.index }
            pendingScrollOffset = offset
        }
        onJumpConsumed()
    }

    LaunchedEffect(listState, chapters, source) {
        snapshotFlow {
            val info = listState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()?.index ?: -1
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            Triple(first, last, info.totalItemsCount)
        }
            .distinctUntilChanged()
            .collect { (first, last, total) ->
                if (total > 0 && last >= total - 4) ensureNext()
                if (first in 0..2) ensurePrev()
            }
    }

    LaunchedEffect(listState, chapters, totalLength) {
        snapshotFlow {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            val item = info?.let { itemsState.value.getOrNull(it.index) }
            item?.offset ?: 0
        }
            .distinctUntilChanged()
            .sample(400)
            .collect { offset ->
                if (offset > 0) {
                    onProgress(
                        ReaderPosition.CharOffset(offset).serialize(),
                        TextPaginator.progressForOffset(offset, totalLength)
                    )
                }
            }
    }

    LaunchedEffect(isFingerDown) {
        if (isFingerDown) {
            touchPaused = true
        } else if (touchPaused) {
            delay(1500L)
            touchPaused = false
        }
    }

    val autoActive = settings.autoPageTurnEnabled && !pauseAutoTurn
    LaunchedEffect(
        autoActive,
        settings.autoScrollLinesPerSec,
        settings.fontSizeSp,
        lineSpacing
    ) {
        if (!autoActive) return@LaunchedEffect
        val frameMs = 16L
        while (isActive) {
            if (touchPaused || sections.isEmpty()) {
                delay(100L)
                continue
            }
            if (!listState.canScrollForward) {
                if (!ensureNext()) {
                    onStopAutoTurn()
                    break
                }
                delay(120L)
                continue
            }
            val px = AutoPageTurn.scrollPxPerFrame(
                fontSizeSp = settings.fontSizeSp,
                lineSpacing = lineSpacing,
                density = density.density,
                linesPerSec = settings.autoScrollLinesPerSec,
                frameMs = frameMs
            )
            listState.scroll { scrollBy(px) }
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
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = sidePad,
                    end = sidePad,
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
                items(items, key = { it.key }) { item ->
                    when (item) {
                        is VerticalItem.Header -> {
                            Text(
                                text = item.chapter.title,
                                color = secondaryColor,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp, bottom = 10.dp)
                            )
                        }
                        is VerticalItem.BlockItem -> {
                            Text(
                                text = item.text,
                                color = Color(settings.textColor),
                                fontSize = settings.fontSizeSp.sp,
                                lineHeight = (settings.fontSizeSp * lineSpacing).sp,
                                letterSpacing = (settings.fontSizeSp * trackingEm).sp,
                                fontFamily = bodyFamily,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = paragraphGap)
                            )
                        }
                    }
                }
                if (loadingNext) {
                    item(key = "loading-next") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }
        }
    }
}
