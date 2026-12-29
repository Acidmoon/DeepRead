package com.vibecoding.reader.ui.reader.text

import android.graphics.Canvas
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.vibecoding.reader.domain.model.EbookBlock
import com.vibecoding.reader.domain.model.PageTurnMode
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.reader.AutoPageTurn
import com.vibecoding.reader.domain.reader.ReadingGestures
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

private val orderedBulletRegex = Regex("""^(\d+\.)\s+(.*)$""", RegexOption.DOT_MATCHES_ALL)

@Composable
fun RichEbookReader(
    blocks: List<EbookBlock>,
    plainText: String,
    settings: ReadingSettings,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false,
    onStopAutoTurn: () -> Unit = {}
) {
    if (settings.pageTurnMode == PageTurnMode.VERTICAL) {
        RichVertical(
            blocks = blocks,
            plainText = plainText,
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
        RichHorizontal(
            blocks = blocks,
            plainText = plainText,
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

@OptIn(FlowPreview::class)
@Composable
private fun RichVertical(
    blocks: List<EbookBlock>,
    plainText: String,
    settings: ReadingSettings,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit,
    modifier: Modifier,
    bottomSafeInset: Dp,
    pauseAutoTurn: Boolean
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val textColor = Color(settings.textColor)
    val bg = Color(settings.backgroundColor)

    var isFingerDown by remember { mutableStateOf(false) }
    var touchPaused by remember { mutableStateOf(false) }

    val bodyFamily = rememberReaderFontFamily(settings.fontFamilyId, sample = plainText)
    val headingFamily = rememberReaderFontFamily(settings.fontFamilyId, weight = ReaderFontWeight.MEDIUM)
    val headingWeight = FontWeight.Medium

    LaunchedEffect(isFingerDown) {
        if (isFingerDown) {
            touchPaused = true
        } else if (touchPaused) {
            delay(1500L)
            touchPaused = false
        }
    }

    fun indexForOffset(offset: Int): Int {
        if (blocks.isEmpty()) return 0
        val idx = blocks.indexOfLast { it.charOffset <= offset }
        return max(0, idx)
    }

    LaunchedEffect(blocks, initialPosition) {
        val offset = (ReaderPosition.parse(initialPosition) as? ReaderPosition.CharOffset)?.offset
            ?: return@LaunchedEffect
        listState.scrollToItem(indexForOffset(offset))
    }

    LaunchedEffect(jumpPosition, blocks) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val offset = (ReaderPosition.parse(jump) as? ReaderPosition.CharOffset)?.offset
        if (offset != null) {
            listState.scrollToItem(indexForOffset(offset))
        }
        onJumpConsumed()
    }

    LaunchedEffect(listState, blocks, plainText.length) {
        snapshotFlow {
            val i = listState.firstVisibleItemIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
            blocks.getOrNull(i)?.charOffset ?: 0
        }
            .distinctUntilChanged()
            .sample(350)
            .collect { offset ->
                onProgress(
                    ReaderPosition.CharOffset(offset).serialize(),
                    TextPaginator.progressForOffset(offset, plainText.length)
                )
            }
    }

    val autoActive = settings.autoPageTurnEnabled && !pauseAutoTurn
    LaunchedEffect(
        autoActive,
        settings.autoScrollLinesPerSec,
        settings.fontSizeSp,
        settings.lineSpacingMultiplier
    ) {
        if (!autoActive) return@LaunchedEffect
        val frameMs = 16L
        while (isActive) {
            if (touchPaused) {
                delay(100L)
                continue
            }
            if (!listState.canScrollForward) {
                onStopAutoTurn()
                break
            }
            val px = AutoPageTurn.scrollPxPerFrame(
                fontSizeSp = settings.fontSizeSp,
                lineSpacing = settings.lineSpacingMultiplier,
                density = density.density,
                linesPerSec = settings.autoScrollLinesPerSec,
                frameMs = frameMs
            )
            listState.scroll { scrollBy(px) }
            delay(frameMs)
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = rememberReaderSidePadding(settings.horizontalPaddingDp, settings.fontSizeSp),
            end = rememberReaderSidePadding(settings.horizontalPaddingDp, settings.fontSizeSp),
            top = settings.verticalPaddingDp.dp,
            bottom = bottomSafeInset + 24.dp
        ),
        modifier = modifier
            .fillMaxSize()
            .background(bg)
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
        itemsIndexed(blocks, key = { i, b -> "${b.charOffset}-$i-${b::class.simpleName}" }) { _, block ->
            EbookBlockItem(
                block = block,
                settings = settings,
                textColor = textColor,
                bodyFamily = bodyFamily,
                headingFamily = headingFamily,
                headingWeight = headingWeight
            )
        }
    }
}

private sealed class RichPage {
    abstract val offset: Int

    data class Text(val content: CharSequence, override val offset: Int) : RichPage()
    data class Image(val path: String, val alt: String, override val offset: Int) : RichPage()
}

private fun pageIndexForOffset(pages: List<RichPage>, offset: Int): Int {
    if (pages.isEmpty()) return 0
    return pages.indexOfLast { it.offset <= offset }.coerceAtLeast(0)
}

private fun Modifier.richEdgeGestureExclusion(edgePx: Float, bandHeightPx: Float): Modifier = this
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
private fun RichHorizontal(
    blocks: List<EbookBlock>,
    plainText: String,
    settings: ReadingSettings,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit,
    modifier: Modifier,
    bottomSafeInset: Dp,
    pauseAutoTurn: Boolean
) {
    val density = LocalDensity.current
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var pages by remember { mutableStateOf<List<RichPage>>(emptyList()) }
    var lastKnownOffset by remember(initialPosition) {
        mutableIntStateOf(
            (ReaderPosition.parse(initialPosition) as? ReaderPosition.CharOffset)?.offset ?: 0
        )
    }

    val hPad = with(density) { settings.horizontalPaddingDp.dp.roundToPx() }
    val vPad = with(density) { settings.verticalPaddingDp.dp.roundToPx() }
    val footer = with(density) { ReadingLayout.pageFooterHeight.roundToPx() }
    val bottomSafePx = with(density) { bottomSafeInset.roundToPx() }
    val fontPx = with(density) { settings.fontSizeSp.sp.toPx() }
    val bodyTypeface = rememberReaderTypeface(settings.fontFamilyId, sample = plainText)
    val trackingEm = ReaderFont.fromId(settings.fontFamilyId).trackingEm()
    val sidePadPx = remember(viewport.width, hPad, fontPx) {
        maxOf(hPad.toFloat(), (viewport.width - fontPx * ReaderMeasure.MAX_CHARS_PER_LINE) / 2f).toInt()
    }
    val sidePad = with(density) { sidePadPx.toDp() }
    val lineSpacing = settings.lineSpacingMultiplier.coerceIn(1.35f, 2.2f)
    val edgePx = with(density) { 24.dp.toPx() }
    val bandHeightPx = with(density) { 180.dp.toPx() }

    LaunchedEffect(
        blocks,
        viewport,
        settings.fontSizeSp,
        lineSpacing,
        sidePadPx,
        trackingEm,
        bodyTypeface,
        bottomSafeInset
    ) {
        if (viewport.width <= 0 || viewport.height <= 0) return@LaunchedEffect
        val w = (viewport.width - sidePadPx * 2).coerceAtLeast(1)
        val h = (viewport.height - vPad * 2 - footer - bottomSafePx).coerceAtLeast(1)
        pages = withContext(Dispatchers.Default) {
            val localPaint = TextPaginator.createPaint(
                fontPx,
                typeface = bodyTypeface,
                letterSpacingEm = trackingEm
            )
            buildRichPages(blocks, w, h, localPaint, lineSpacing)
        }
    }

    val textColor = Color(settings.textColor)
    val bg = Color(settings.backgroundColor)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .onSizeChanged { viewport = it }
            .richEdgeGestureExclusion(edgePx, bandHeightPx)
    ) {
        if (pages.isEmpty()) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            RichHorizontalPagerContent(
                pages = pages,
                plainTextLength = plainText.length,
                settings = settings,
                fontPx = fontPx,
                typeface = bodyTypeface,
                letterSpacingEm = trackingEm,
                sidePad = sidePad,
                lineSpacing = lineSpacing,
                textColor = textColor,
                bottomSafeInset = bottomSafeInset,
                pauseAutoTurn = pauseAutoTurn,
                lastKnownOffset = lastKnownOffset,
                onUpdateLastKnownOffset = { lastKnownOffset = it },
                jumpPosition = jumpPosition,
                onJumpConsumed = onJumpConsumed,
                onProgress = onProgress,
                onToggleChrome = onToggleChrome,
                onStopAutoTurn = onStopAutoTurn
            )
        }
    }
}

@Composable
private fun RichHorizontalPagerContent(
    pages: List<RichPage>,
    plainTextLength: Int,
    settings: ReadingSettings,
    fontPx: Float,
    typeface: Typeface,
    letterSpacingEm: Float,
    sidePad: Dp,
    lineSpacing: Float,
    textColor: Color,
    bottomSafeInset: Dp,
    pauseAutoTurn: Boolean,
    lastKnownOffset: Int,
    onUpdateLastKnownOffset: (Int) -> Unit,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val initialPage = remember { pageIndexForOffset(pages, lastKnownOffset) }
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
        pageCount = { pages.size }
    )
    var syncedPages by remember { mutableStateOf<List<RichPage>?>(pages) }
    var boundaryHint by remember { mutableStateOf<String?>(null) }
    var boundaryHintSeq by remember { mutableIntStateOf(0) }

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

    LaunchedEffect(pages) {
        val target = pageIndexForOffset(pages, lastKnownOffset)
            .coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
        syncedPages = pages
    }

    LaunchedEffect(jumpPosition, pages) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val off = (ReaderPosition.parse(jump) as? ReaderPosition.CharOffset)?.offset
        if (off != null && pages.isNotEmpty()) {
            onUpdateLastKnownOffset(off)
            val idx = pageIndexForOffset(pages, off)
            pagerState.scrollToPage(idx)
        }
        onJumpConsumed()
    }

    LaunchedEffect(pagerState, pages, syncedPages, plainTextLength) {
        if (syncedPages !== pages) return@LaunchedEffect
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                val p = pages.getOrNull(page) ?: return@collect
                onUpdateLastKnownOffset(p.offset)
                onProgress(
                    ReaderPosition.CharOffset(p.offset).serialize(),
                    TextPaginator.progressForOffset(p.offset, plainTextLength)
                )
            }
    }

    val allowSlide = ReadingGestures.allowsSlidePageTurn(settings.pageTurnMode)
    val autoActive = settings.autoPageTurnEnabled && !pauseAutoTurn && pages.isNotEmpty()

    fun goPrev() {
        if (pagerState.currentPage <= 0) {
            showTransientHint("已是第一页")
            return
        }
        scope.launch {
            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
        }
    }

    fun goNext(): Boolean {
        val last = (pages.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage >= last) {
            showTransientHint("已读完全书")
            return false
        }
        scope.launch {
            pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(last))
        }
        return true
    }

    LaunchedEffect(autoActive, settings.autoPageIntervalSec, pagerState.currentPage, pages.size) {
        if (!autoActive) return@LaunchedEffect
        while (isActive) {
            delay(AutoPageTurn.intervalMs(settings.autoPageIntervalSec))
            if (!goNext()) {
                onStopAutoTurn()
                break
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = allowSlide,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pages.size, settings.pageTurnMode) {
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
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = sidePad,
                        end = sidePad,
                        top = settings.verticalPaddingDp.dp,
                        bottom = settings.verticalPaddingDp.dp + bottomSafeInset
                    )
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (val p = pages[page]) {
                        is RichPage.Text -> {
                            RichPageTextView(
                                text = p.content,
                                fontSizePx = fontPx,
                                lineSpacingMultiplier = lineSpacing,
                                textColor = textColor,
                                typeface = typeface,
                                letterSpacingEm = letterSpacingEm,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        is RichPage.Image -> {
                            EbookImageView(
                                path = p.path,
                                alt = p.alt,
                                textColor = textColor,
                                paperColor = Color(settings.backgroundColor),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                maxHeightDp = 900
                            )
                        }
                    }
                }
                Text(
                    text = "${page + 1} / ${pages.size}",
                    color = ReaderPalette.secondary(textColor, Color(settings.backgroundColor)),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }

        AnimatedVisibility(
            visible = boundaryHint != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomSafeInset + 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.72f),
                contentColor = Color.White,
                shadowElevation = 2.dp
            ) {
                Text(
                    text = boundaryHint.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun RichPageTextView(
    text: CharSequence,
    fontSizePx: Float,
    lineSpacingMultiplier: Float,
    textColor: Color,
    typeface: Typeface = Typeface.SERIF,
    letterSpacingEm: Float = 0f,
    modifier: Modifier = Modifier
) {
    val paint = remember(fontSizePx, textColor, typeface, letterSpacingEm) {
        TextPaginator.createPaint(fontSizePx, textColor.toArgb(), typeface, letterSpacingEm)
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            RichPageRenderView(context).apply {
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
            }
        },
        update = { view ->
            view.bind(
                text = text,
                paint = paint,
                lineSpacingMultiplier = lineSpacingMultiplier
            )
        }
    )
}

private class RichPageRenderView(context: android.content.Context) : View(context) {
    private var text: CharSequence = ""
    private var paint: TextPaint = TextPaginator.createPaint(40f)
    private var lineSpacingMultiplier: Float = 1.6f
    private var layout: StaticLayout? = null

    fun bind(
        text: CharSequence,
        paint: TextPaint,
        lineSpacingMultiplier: Float
    ) {
        val changed = this.text !== text ||
            this.paint !== paint ||
            this.lineSpacingMultiplier != lineSpacingMultiplier ||
            layout == null
        this.text = text
        this.paint = paint
        this.lineSpacingMultiplier = lineSpacingMultiplier
        if (changed && width > 0) {
            rebuildLayout(width)
            invalidate()
        } else if (changed) {
            layout = null
            requestLayout()
            invalidate()
        }
    }

    private fun rebuildLayout(widthPx: Int) {
        if (text.isEmpty() || widthPx <= 0) {
            layout = null
            return
        }
        layout = TextPaginator.buildLayout(
            text = text,
            start = 0,
            end = text.length,
            widthPx = widthPx,
            paint = paint,
            lineSpacingMultiplier = lineSpacingMultiplier
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) rebuildLayout(w)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layout?.draw(canvas)
    }
}

@Composable
private fun EbookBlockItem(
    block: EbookBlock,
    settings: ReadingSettings,
    textColor: Color,
    bodyFamily: FontFamily,
    headingFamily: FontFamily,
    headingWeight: FontWeight
) {
    val tracking = (settings.fontSizeSp * ReaderFont.fromId(settings.fontFamilyId).trackingEm()).sp
    val blockGap = with(LocalDensity.current) {
        (settings.fontSizeSp * ReaderMeasure.PARAGRAPH_GAP_EM).sp.toDp()
    }
    when (block) {
        is EbookBlock.Heading -> {
            val size = when (block.level) {
                1 -> settings.fontSizeSp * 1.45f
                2 -> settings.fontSizeSp * 1.3f
                3 -> settings.fontSizeSp * 1.18f
                else -> settings.fontSizeSp * 1.08f
            }
            Text(
                text = block.text,
                color = textColor,
                fontSize = size.sp,
                fontWeight = headingWeight,
                fontFamily = headingFamily,
                lineHeight = (size * settings.lineSpacingMultiplier).sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 8.dp)
            )
        }
        is EbookBlock.Paragraph -> {
            Text(
                text = block.text,
                color = textColor,
                fontSize = settings.fontSizeSp.sp,
                fontFamily = bodyFamily,
                lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp,
                letterSpacing = tracking,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = blockGap)
            )
        }
        is EbookBlock.Bullet -> {
            val orderedMatch = orderedBulletRegex.matchEntire(block.text)
            val marker = orderedMatch?.groupValues?.get(1) ?: "•"
            val body = orderedMatch?.groupValues?.get(2) ?: block.text
            val lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp, horizontal = 4.dp)
            ) {
                Text(
                    text = marker,
                    color = ReaderPalette.secondary(textColor, Color(settings.backgroundColor)),
                    fontSize = settings.fontSizeSp.sp,
                    fontFamily = bodyFamily,
                    lineHeight = lineHeight,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .widthIn(min = if (orderedMatch != null) 26.dp else 16.dp)
                        .padding(end = 6.dp)
                )
                Text(
                    text = body,
                    color = textColor,
                    fontSize = settings.fontSizeSp.sp,
                    fontFamily = bodyFamily,
                    lineHeight = lineHeight,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        is EbookBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(textColor.copy(alpha = 0.05f))
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(textColor.copy(alpha = 0.35f))
                )
                Text(
                    text = block.text,
                    color = ReaderPalette.secondary(textColor, Color(settings.backgroundColor)),
                    fontSize = settings.fontSizeSp.sp,
                    fontFamily = bodyFamily,
                    lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
        is EbookBlock.Code -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(textColor.copy(alpha = 0.06f))
                    .border(
                        width = 1.dp,
                        color = textColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = block.text,
                    color = textColor,
                    fontSize = (settings.fontSizeSp * 0.9f).sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = (settings.fontSizeSp * 1.4f).sp,
                    softWrap = false
                )
            }
        }
        is EbookBlock.Image -> {
            EbookImageView(
                path = block.path,
                alt = block.alt,
                textColor = textColor,
                paperColor = Color(settings.backgroundColor)
            )
        }
        is EbookBlock.Divider -> {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(1.dp)
                    .background(ReaderPalette.tertiary(textColor, Color(settings.backgroundColor)))
            )
        }
    }
}

private fun buildRichPages(
    blocks: List<EbookBlock>,
    widthPx: Int,
    heightPx: Int,
    paint: TextPaint,
    lineSpacing: Float
): List<RichPage> {
    val result = mutableListOf<RichPage>()
    val textBuf = SpannableStringBuilder()
    var textStart = 0
    var hasTextStart = false

    fun markStart(offset: Int) {
        if (!hasTextStart) {
            textStart = offset
            hasTextStart = true
        }
    }

    fun flushText() {
        if (textBuf.isEmpty()) return
        val full = SpannableStringBuilder(textBuf)
        val start = if (hasTextStart) textStart else 0
        val breaks = TextPaginator.paginateChapter(
            text = full,
            chapterStart = 0,
            chapterEnd = full.length,
            widthPx = widthPx,
            heightPx = heightPx,
            paint = paint,
            lineSpacingMultiplier = lineSpacing
        )
        for (b in breaks) {
            result += RichPage.Text(
                content = full.subSequence(b.startOffset, b.endOffset),
                offset = start + b.startOffset
            )
        }
        textBuf.clear()
        hasTextStart = false
    }

    for (block in blocks) {
        when (block) {
            is EbookBlock.Image -> {
                flushText()
                result += RichPage.Image(block.path, block.alt, block.charOffset)
            }
            is EbookBlock.Heading -> {
                markStart(block.charOffset)
                if (textBuf.isNotEmpty()) textBuf.append("\n\n")
                val spanStart = textBuf.length
                textBuf.append(block.text)
                val spanEnd = textBuf.length
                val relSize = when (block.level) {
                    1 -> 1.45f
                    2 -> 1.3f
                    3 -> 1.18f
                    else -> 1.08f
                }
                textBuf.setSpan(RelativeSizeSpan(relSize), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                textBuf.setSpan(StyleSpan(Typeface.BOLD), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                textBuf.append('\n')
            }
            is EbookBlock.Paragraph -> {
                markStart(block.charOffset)
                if (textBuf.isNotEmpty()) textBuf.append("\n\n")
                textBuf.append(block.text)
            }
            is EbookBlock.Bullet -> {
                markStart(block.charOffset)
                if (textBuf.isNotEmpty()) textBuf.append('\n')
                if (orderedBulletRegex.matches(block.text)) {
                    textBuf.append(block.text)
                } else {
                    textBuf.append("• ").append(block.text)
                }
            }
            is EbookBlock.Quote -> {
                markStart(block.charOffset)
                if (textBuf.isNotEmpty()) textBuf.append("\n\n")
                val spanStart = textBuf.length
                textBuf.append(block.text)
                val spanEnd = textBuf.length
                textBuf.setSpan(StyleSpan(Typeface.ITALIC), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            is EbookBlock.Code -> {
                markStart(block.charOffset)
                if (textBuf.isNotEmpty()) textBuf.append("\n\n")
                val spanStart = textBuf.length
                textBuf.append(block.text)
                val spanEnd = textBuf.length
                textBuf.setSpan(TypefaceSpan("monospace"), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                textBuf.setSpan(RelativeSizeSpan(0.9f), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            is EbookBlock.Divider -> {
                markStart(block.charOffset)
                if (textBuf.isNotEmpty()) textBuf.append("\n\n")
                textBuf.append("────────")
            }
        }
    }
    flushText()
    if (result.isEmpty()) {
        result += RichPage.Text("", 0)
    }
    return result
}
