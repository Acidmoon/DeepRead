package com.vibecoding.reader.ui.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.vibecoding.reader.data.parser.PdfOutlineParser
import com.vibecoding.reader.domain.model.PageTurnMode
import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.reader.AutoPageTurn
import com.vibecoding.reader.domain.reader.ReadingGestures
import com.vibecoding.reader.domain.reader.RenderSessionGate
import com.vibecoding.reader.ui.common.ReadingLayout
import com.vibecoding.reader.ui.common.contrastOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** PDF 引擎关闭可能等待正在进行的原生渲染，绝不能阻塞主线程。 */
private val pdfEngineCloseScope = kotlinx.coroutines.CoroutineScope(
    kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
)

@Composable
fun PdfReader(
    filePath: String,
    settings: ReadingSettings,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (position: String, progress: Float, pageIndex: Int, pageCount: Int) -> Unit,
    onToggleChrome: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onDoubleTap: () -> Unit = {},
    onPageCount: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false,
    storedPassword: String? = null,
    onPasswordVerified: (String) -> Unit = {},
    onStopAutoTurn: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var engine by remember { mutableStateOf<PdfEngine?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var needsPassword by remember { mutableStateOf(false) }
    var passwordProtected by remember { mutableStateOf(false) }
    var passwordRejected by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }

    DisposableEffect(filePath) {
        onDispose {
            val current = engine
            engine = null
            if (current != null) {
                pdfEngineCloseScope.launch { runCatching { current.close() } }
            }
        }
    }

    fun onEngineOpened(opened: PdfEngine) {
        engine = opened
        pageCount = opened.pageCount
        onPageCount(opened.pageCount)
        ready = true
        needsPassword = false
        passwordProtected = false
        isVerifying = false
    }

    LaunchedEffect(filePath) {
        val previous = engine
        engine = null
        ready = false
        error = null
        needsPassword = false
        passwordProtected = false
        passwordRejected = false
        isVerifying = false
        if (previous != null) {
            withContext(Dispatchers.IO) { previous.close() }
        }
        if (!isActive) return@LaunchedEffect
        var result = withContext(Dispatchers.IO) { openPdfEngine(context, filePath, null) }
        if (result == PdfOpenResult.NeedPassword && !storedPassword.isNullOrEmpty()) {
            result = withContext(Dispatchers.IO) {
                openPdfEngine(context, filePath, storedPassword)
            }
        }
        when (result) {
            is PdfOpenResult.Success -> onEngineOpened(result.engine)
            PdfOpenResult.NeedPassword -> {
                passwordProtected = true
                needsPassword = true
            }
            is PdfOpenResult.Failure -> {
                error = result.message
                ready = false
            }
        }
    }

    if (needsPassword && engine == null && error == null) {
        PdfPasswordDialog(
            showError = passwordRejected,
            isVerifying = isVerifying,
            onConfirm = { password ->
                if (isVerifying) return@PdfPasswordDialog
                scope.launch {
                    isVerifying = true
                    passwordRejected = false
                    val result = withContext(Dispatchers.IO) {
                        openPdfEngine(context, filePath, password)
                    }
                    isVerifying = false
                    when (result) {
                        is PdfOpenResult.Success -> {
                            onEngineOpened(result.engine)
                            onPasswordVerified(password)
                        }
                        PdfOpenResult.NeedPassword -> passwordRejected = true
                        is PdfOpenResult.Failure -> {
                            error = result.message
                            needsPassword = false
                        }
                    }
                }
            },
            onCancel = {
                if (isVerifying) return@PdfPasswordDialog
                needsPassword = false
                error = "该 PDF 受密码保护，未输入密码"
            }
        )
    }

    val bg = Color(settings.pdfBackgroundColor)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        val pdfEngine = engine
        when {
            error != null -> {
                val fg = contrastOn(bg)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { onToggleChrome() })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Icon(
                            imageVector = if (passwordProtected) Icons.Rounded.Lock else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = fg.copy(alpha = 0.85f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = error ?: "无法打开 PDF",
                            color = fg,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        if (passwordProtected) {
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = {
                                    error = null
                                    passwordRejected = false
                                    needsPassword = true
                                }
                            ) {
                                Text("输入密码")
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "轻点空白处呼出顶栏返回",
                            color = fg.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            !ready || pageCount <= 0 || pdfEngine == null -> {
                if (!needsPassword) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
            settings.pdfPageTurnMode == PageTurnMode.VERTICAL -> {
                val store = remember(filePath) { PdfBitmapStore() }
                DisposableEffect(store) { onDispose { store.close() } }
                PdfVerticalReader(
                    rendererHolder = pdfEngine,
                    bitmapStore = store,
                    pageCount = pageCount,
                    settings = settings,
                    background = bg,
                    initialPosition = initialPosition,
                    jumpPosition = jumpPosition,
                    onJumpConsumed = onJumpConsumed,
                    onProgress = onProgress,
                    onToggleChrome = onToggleChrome,
                    onStopAutoTurn = onStopAutoTurn,
                    modifier = Modifier.fillMaxSize(),
                    bottomSafeInset = bottomSafeInset,
                    pauseAutoTurn = pauseAutoTurn
                )
            }
            else -> {
                val store = remember(filePath) { PdfBitmapStore() }
                DisposableEffect(store) { onDispose { store.close() } }
                PdfHorizontalReader(
                    rendererHolder = pdfEngine,
                    bitmapStore = store,
                    pageCount = pageCount,
                    settings = settings,
                    background = bg,
                    initialPosition = initialPosition,
                    jumpPosition = jumpPosition,
                    onJumpConsumed = onJumpConsumed,
                    onProgress = onProgress,
                    onToggleChrome = onToggleChrome,
                    onStopAutoTurn = onStopAutoTurn,
                    modifier = Modifier.fillMaxSize(),
                    bottomSafeInset = bottomSafeInset,
                    pauseAutoTurn = pauseAutoTurn
                )
            }
        }
    }
}

@Composable
private fun PdfPasswordDialog(
    showError: Boolean,
    isVerifying: Boolean,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onCancel() },
        title = { Text("需要密码") },
        text = {
            Column {
                Text("该 PDF 已加密，请输入打开密码")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    enabled = !isVerifying,
                    isError = showError,
                    label = { Text("密码") },
                    supportingText = {
                        Text(
                            if (showError) "密码不正确，请重试"
                            else "解锁后将加密记住密码，下次打开自动解锁"
                        )
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            enabled = !isVerifying
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (password.isNotEmpty() && !isVerifying) {
                                onConfirm(password)
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty() && !isVerifying
            ) {
                if (isVerifying) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("正在打开")
                    }
                } else {
                    Text("打开")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                enabled = !isVerifying
            ) {
                Text("取消")
            }
        }
    )
}

private sealed interface PdfOpenResult {
    class Success(val engine: PdfEngine) : PdfOpenResult
    data object NeedPassword : PdfOpenResult
    class Failure(val message: String) : PdfOpenResult
}

private fun openPdfEngine(context: Context, filePath: String, password: String?): PdfOpenResult {
    val file = File(filePath)
    if (password == null) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return PdfOpenResult.Success(AndroidPdfEngine(pfd))
        }
    }
    PdfOutlineParser.ensureInitialized(context)
    return try {
        val memory = MemoryUsageSetting.setupTempFileOnly()
        val doc = if (password == null) {
            PDDocument.load(file, memory)
        } else {
            PDDocument.load(file, password, memory)
        }
        PdfOpenResult.Success(PdfBoxEngine(doc))
    } catch (e: InvalidPasswordException) {
        PdfOpenResult.NeedPassword
    } catch (e: Exception) {
        PdfOpenResult.Failure(e.message ?: "无法打开 PDF")
    }
}

private interface PdfEngine {
    val pageCount: Int
    val aspectEpoch: StateFlow<Int>
    fun aspectOf(index: Int): Float
    suspend fun ensureAspects(indices: Iterable<Int>)
    suspend fun renderPageFit(index: Int, targetW: Int, targetH: Int): Bitmap?
    suspend fun renderPageFillWidth(index: Int, targetW: Int): Bitmap?
    fun close()
}

private fun Modifier.edgeBackGestureExclusion(edgePx: Float, bandHeightPx: Float): Modifier = this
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PdfHorizontalReader(
    rendererHolder: PdfEngine,
    bitmapStore: PdfBitmapStore,
    pageCount: Int,
    settings: ReadingSettings,
    background: Color,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (String, Float, Int, Int) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit,
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val initialPage = (ReaderPosition.parse(initialPosition) as? ReaderPosition.PageIndex)
        ?.page?.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) ?: 0
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { pageCount }
    )

    val allowSlide = ReadingGestures.allowsSlidePageTurn(settings.pdfPageTurnMode)
    val zoomState = remember { PdfZoomState() }
    val autoActive =
        settings.autoPageTurnEnabled && !pauseAutoTurn && !zoomState.isZoomed && pageCount > 0
    val aspectEpoch by rendererHolder.aspectEpoch.collectAsState()
    val contentFg = contrastOn(background)

    val edgePx = with(density) { 24.dp.toPx() }
    val bandHeightPx = with(density) { 180.dp.toPx() }

    LaunchedEffect(pagerState.currentPage, pageCount, aspectEpoch) {
        val page = pagerState.currentPage
        val from = (page - 1).coerceAtLeast(0)
        val to = (page + 1).coerceAtMost((pageCount - 1).coerceAtLeast(0))
        rendererHolder.ensureAspects(from..to)
    }

    LaunchedEffect(pagerState.currentPage) {
        zoomState.reset()
    }

    LaunchedEffect(jumpPosition, pageCount) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val page = (ReaderPosition.parse(jump) as? ReaderPosition.PageIndex)?.page
        if (page != null && pageCount > 0) {
            pagerState.scrollToPage(page.coerceIn(0, pageCount - 1))
        }
        onJumpConsumed()
    }

    LaunchedEffect(pagerState, pageCount) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                val progress = (page + 1).toFloat() / pageCount.toFloat()
                onProgress(
                    ReaderPosition.PageIndex(page).serialize(),
                    progress,
                    page,
                    pageCount
                )
            }
    }

    fun goPrev() {
        if (pagerState.currentPage <= 0) return
        scope.launch {
            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
        }
    }

    fun goNext(): Boolean {
        if (pagerState.currentPage >= pageCount - 1) return false
        scope.launch {
            pagerState.animateScrollToPage(
                (pagerState.currentPage + 1).coerceAtMost(pageCount - 1)
            )
        }
        return true
    }

    LaunchedEffect(autoActive, settings.autoPageIntervalSec, pagerState.currentPage, pageCount) {
        if (!autoActive) return@LaunchedEffect
        while (isActive) {
            delay(AutoPageTurn.intervalMs(settings.autoPageIntervalSec))
            if (!goNext()) {
                onStopAutoTurn()
                break
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .edgeBackGestureExclusion(edgePx, bandHeightPx)
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = allowSlide,
            reverseLayout = settings.pdfRightToLeft,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pageCount, settings.pdfPageTurnMode, settings.pdfRightToLeft) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            val targetSize = if (zoomState.viewport.width > 0 && zoomState.viewport.height > 0) {
                                zoomState.viewport
                            } else {
                                IntSize(size.width, size.height)
                            }
                            zoomState.toggleDoubleTapZoom(offset, targetSize)
                        },
                        onTap = { offset ->
                            val action = ReadingGestures.resolveTap(
                                x = offset.x,
                                y = offset.y,
                                width = size.width.toFloat(),
                                height = size.height.toFloat(),
                                mode = settings.pdfPageTurnMode,
                                rightToLeft = settings.pdfRightToLeft
                            )
                            when (action) {
                                ReadingGestures.TapAction.TOGGLE_CHROME -> onToggleChrome()
                                ReadingGestures.TapAction.PREV -> if (!zoomState.isZoomed) goPrev()
                                ReadingGestures.TapAction.NEXT -> if (!zoomState.isZoomed) goNext()
                                ReadingGestures.TapAction.NONE -> Unit
                            }
                        }
                    )
                }
        ) { page ->
            val isCurrentPage = page == pagerState.currentPage
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(background)
                    .padding(bottom = bottomSafeInset)
                    .then(
                        if (isCurrentPage) {
                            Modifier.pdfZoomable(zoomState, PdfOuterScrollAxis.HORIZONTAL)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val targetW = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
                val targetH = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
                PdfPageImage(
                    rendererHolder = rendererHolder,
                    bitmapStore = bitmapStore,
                    pageIndex = page,
                    fitSize = IntSize(targetW, targetH),
                    fillWidth = false,
                    zoomScale = if (isCurrentPage) zoomState.scale else 1f,
                    contentColor = contentFg,
                    contentDescription = "PDF 第 ${page + 1} 页",
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        ZoomResetPill(
            zoomState = zoomState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomSafeInset + 16.dp)
        )
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun PdfVerticalReader(
    rendererHolder: PdfEngine,
    bitmapStore: PdfBitmapStore,
    pageCount: Int,
    settings: ReadingSettings,
    background: Color,
    initialPosition: String,
    jumpPosition: String?,
    onJumpConsumed: () -> Unit,
    onProgress: (String, Float, Int, Int) -> Unit,
    onToggleChrome: () -> Unit,
    onStopAutoTurn: () -> Unit,
    modifier: Modifier = Modifier,
    bottomSafeInset: Dp = ReadingLayout.statusOverlayContentHeight,
    pauseAutoTurn: Boolean = false
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex =
            (ReaderPosition.parse(initialPosition) as? ReaderPosition.PageIndex)
                ?.page?.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) ?: 0
    )
    val pages = remember(pageCount) { (0 until pageCount).toList() }
    val zoomState = remember { PdfZoomState() }
    val aspectEpoch by rendererHolder.aspectEpoch.collectAsState()
    val contentFg = contrastOn(background)

    var isFingerDown by remember { mutableStateOf(false) }
    var touchPaused by remember { mutableStateOf(false) }

    val edgePx = with(density) { 24.dp.toPx() }
    val bandHeightPx = with(density) { 180.dp.toPx() }

    LaunchedEffect(isFingerDown) {
        if (isFingerDown) {
            touchPaused = true
        } else if (touchPaused) {
            delay(1500L)
            touchPaused = false
        }
    }

    LaunchedEffect(listState, pageCount, aspectEpoch) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { first ->
                val from = (first - 2).coerceAtLeast(0)
                val to = (first + 8).coerceAtMost((pageCount - 1).coerceAtLeast(0))
                rendererHolder.ensureAspects(from..to)
            }
    }

    LaunchedEffect(jumpPosition, pageCount) {
        val jump = jumpPosition ?: return@LaunchedEffect
        val page = (ReaderPosition.parse(jump) as? ReaderPosition.PageIndex)?.page
        if (page != null && pageCount > 0) {
            listState.scrollToItem(page.coerceIn(0, pageCount - 1))
        }
        onJumpConsumed()
    }

    LaunchedEffect(listState, pageCount) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .sample(300)
            .collect { page ->
                val p = page.coerceIn(0, pageCount - 1)
                val progress = (p + 1).toFloat() / pageCount.toFloat()
                onProgress(
                    ReaderPosition.PageIndex(p).serialize(),
                    progress,
                    p,
                    pageCount
                )
            }
    }

    val autoActive = settings.autoPageTurnEnabled && !pauseAutoTurn && !zoomState.isZoomed
    val pxPerSec = AutoPageTurn.clampLinesPerSec(settings.autoScrollLinesPerSec) *
        with(density) { 30.dp.toPx() }

    LaunchedEffect(autoActive, pxPerSec) {
        if (!autoActive) return@LaunchedEffect
        val frameMs = 16L
        val pxPerFrame = pxPerSec * (frameMs / 1000f)
        while (isActive) {
            if (touchPaused) {
                delay(100L)
                continue
            }
            if (!listState.canScrollForward) {
                onStopAutoTurn()
                break
            }
            listState.scroll { scrollBy(pxPerFrame) }
            delay(frameMs)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .edgeBackGestureExclusion(edgePx, bandHeightPx)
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
            .pointerInput(settings.pdfPageTurnMode, settings.pdfRightToLeft) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        zoomState.toggleDoubleTapZoom(
                            offset,
                            IntSize(size.width, size.height)
                        )
                    },
                    onTap = { offset ->
                        val action = ReadingGestures.resolveTap(
                            x = offset.x,
                            y = offset.y,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            mode = settings.pdfPageTurnMode,
                            rightToLeft = settings.pdfRightToLeft
                        )
                        when (action) {
                            ReadingGestures.TapAction.TOGGLE_CHROME -> onToggleChrome()
                            ReadingGestures.TapAction.PREV -> {
                                if (!zoomState.isZoomed) {
                                    scope.launch {
                                        listState.animateScrollBy(-(size.height * 0.85f))
                                    }
                                }
                            }
                            ReadingGestures.TapAction.NEXT -> {
                                if (!zoomState.isZoomed) {
                                    scope.launch {
                                        listState.animateScrollBy(size.height * 0.85f)
                                    }
                                }
                            }
                            ReadingGestures.TapAction.NONE -> Unit
                        }
                    }
                )
            }
    ) {
        val viewportW = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottomSafeInset + 16.dp),
            userScrollEnabled = true,
            modifier = Modifier
                .fillMaxSize()
                .pdfZoomable(zoomState, PdfOuterScrollAxis.VERTICAL)
        ) {
            items(pages, key = { it }) { page ->
                val aspect = rendererHolder.aspectOf(page)
                val pageHeightDp = with(density) {
                    (viewportW / aspect).roundToInt().toDp()
                }
                PdfPageImage(
                    rendererHolder = rendererHolder,
                    bitmapStore = bitmapStore,
                    pageIndex = page,
                    fitSize = IntSize(
                        viewportW,
                        (viewportW / aspect).roundToInt().coerceAtLeast(1)
                    ),
                    fillWidth = true,
                    zoomScale = zoomState.scale,
                    contentColor = contentFg,
                    contentDescription = "PDF 第 ${page + 1} 页",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(pageHeightDp)
                )
            }
        }

        ZoomResetPill(
            zoomState = zoomState,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomSafeInset + 16.dp)
        )
    }
}

@Composable
private fun ZoomResetPill(
    zoomState: PdfZoomState,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = zoomState.isZoomed,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            onClick = { zoomState.reset() },
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.72f),
            contentColor = Color.White,
            shadowElevation = 4.dp
        ) {
            Text(
                text = "${String.format(Locale.US, "%.1f×", zoomState.scale)} · 复位",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontFeatureSettings = "tnum"
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

private sealed interface PdfPageRenderState {
    data object Loading : PdfPageRenderState
    data class Ready(val bitmap: Bitmap) : PdfPageRenderState
    data object Failed : PdfPageRenderState
}

@Composable
private fun PdfPageImage(
    rendererHolder: PdfEngine,
    bitmapStore: PdfBitmapStore,
    pageIndex: Int,
    fitSize: IntSize,
    fillWidth: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    zoomScale: Float = 1f,
    contentColor: Color = Color.White
) {
    var renderScale by remember(pageIndex) { mutableFloatStateOf(1f) }
    var retryTick by remember(pageIndex) { mutableIntStateOf(0) }

    LaunchedEffect(zoomScale) {
        val clamped = if (zoomScale <= PdfZoomState.ZOOMED_THRESHOLD) {
            1f
        } else {
            zoomScale.coerceIn(1f, MAX_RENDER_ZOOM)
        }
        val quantized = (clamped * 4f).roundToInt() / 4f
        if (quantized == renderScale) return@LaunchedEffect
        delay(180L)
        renderScale = quantized
    }

    val targetDims = remember(fitSize, renderScale) {
        computeRenderDims(fitSize.width, fitSize.height, renderScale)
    }
    val key = remember(pageIndex, targetDims, fillWidth) {
        if (fillWidth) {
            "$pageIndex:${targetDims.width}:fillWidth"
        } else {
            "$pageIndex:${targetDims.width}x${targetDims.height}:fit"
        }
    }

    var pageState by remember(pageIndex) {
        val initial = bitmapStore.get(key)
        mutableStateOf<PdfPageRenderState>(
            if (initial != null && !initial.isRecycled) PdfPageRenderState.Ready(initial)
            else PdfPageRenderState.Loading
        )
    }

    LaunchedEffect(key, retryTick) {
        if (targetDims.width <= 0 || targetDims.height <= 0) return@LaunchedEffect
        val cached = bitmapStore.get(key)
        if (cached != null && !cached.isRecycled) {
            bitmapStore.touch(key)
            pageState = PdfPageRenderState.Ready(cached)
            return@LaunchedEffect
        }
        val hadBitmap = (pageState as? PdfPageRenderState.Ready)?.bitmap?.takeIf { !it.isRecycled }
        if (hadBitmap == null) {
            pageState = PdfPageRenderState.Loading
        }
        val rendered = withContext(Dispatchers.IO) {
            if (fillWidth) {
                rendererHolder.renderPageFillWidth(pageIndex, targetDims.width)
            } else {
                rendererHolder.renderPageFit(pageIndex, targetDims.width, targetDims.height)
            }
        }
        if (rendered != null) {
            bitmapStore.put(key, rendered)
            pageState = PdfPageRenderState.Ready(rendered)
        } else if (hadBitmap == null) {
            pageState = PdfPageRenderState.Failed
        }
    }

    DisposableEffect(key) {
        onDispose { bitmapStore.unpin(key) }
    }

    when (val state = pageState) {
        is PdfPageRenderState.Ready -> {
            val bmp = state.bitmap
            if (!bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = if (fillWidth) ContentScale.FillWidth else ContentScale.Fit,
                    modifier = modifier
                )
            } else {
                Box(modifier = modifier, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        PdfPageRenderState.Loading -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        PdfPageRenderState.Failed -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "第 ${pageIndex + 1} 页加载失败",
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { retryTick++ }) {
                        Text("点击重试", color = contentColor)
                    }
                }
            }
        }
    }
}

private fun computeRenderDims(baseW: Int, baseH: Int, renderScale: Float): IntSize {
    if (baseW <= 0 || baseH <= 0) return IntSize.Zero
    var w = (baseW * renderScale).roundToInt().coerceIn(1, MAX_BITMAP_EDGE)
    var h = (baseH * renderScale).roundToInt().coerceIn(1, MAX_BITMAP_EDGE)
    val pixels = w.toLong() * h.toLong()
    if (pixels > MAX_BITMAP_PIXELS) {
        val factor = sqrt(MAX_BITMAP_PIXELS.toDouble() / pixels.toDouble())
        w = (w * factor).roundToInt().coerceAtLeast(1)
        h = (h * factor).roundToInt().coerceAtLeast(1)
    }
    return IntSize(w, h)
}

private const val MAX_BITMAP_EDGE = 4096
private const val MAX_BITMAP_PIXELS = 12_000_000L
private const val MAX_RENDER_ZOOM = 2.5f

private class AndroidPdfEngine(descriptor: ParcelFileDescriptor) : PdfEngine {
    private val closed = AtomicBoolean(false)
    private var pfd: ParcelFileDescriptor? = descriptor
    private var renderer: PdfRenderer? = null
    private var aspects: FloatArray = floatArrayOf()
    private val session = RenderSessionGate()
    private val _aspectEpoch = MutableStateFlow(0)
    override val aspectEpoch: StateFlow<Int> = _aspectEpoch.asStateFlow()

    init {
        val r = PdfRenderer(descriptor)
        renderer = r
        aspects = FloatArray(r.pageCount) { Float.NaN }
    }

    override val pageCount: Int get() = renderer?.pageCount ?: 0

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        session.close()
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
        renderer = null
        pfd = null
        aspects = floatArrayOf()
    }

    override fun aspectOf(index: Int): Float {
        val value = aspects.getOrNull(index)
        if (value != null && !value.isNaN()) return value
        return 210f / 297f
    }

    override suspend fun ensureAspects(indices: Iterable<Int>) {
        session.withOpen {
            val r = renderer ?: return@withOpen
            var changed = false
            for (i in indices) {
                if (i !in aspects.indices || !aspects[i].isNaN()) continue
                aspects[i] = r.openPage(i).use { page ->
                    if (page.height <= 0) 1f
                    else page.width.toFloat() / page.height.toFloat()
                }
                changed = true
            }
            if (changed) _aspectEpoch.value = _aspectEpoch.value + 1
        }
    }

    override suspend fun renderPageFit(index: Int, targetW: Int, targetH: Int): Bitmap? =
        session.withOpen {
            val r = renderer ?: return@withOpen null
            if (index !in 0 until r.pageCount) return@withOpen null
            r.openPage(index).use { page ->
                val scale = min(
                    targetW.toFloat() / page.width.toFloat(),
                    targetH.toFloat() / page.height.toFloat()
                ).coerceAtLeast(0.1f)
                val w = (page.width * scale).roundToInt().coerceIn(1, MAX_BITMAP_EDGE)
                val h = (page.height * scale).roundToInt().coerceIn(1, MAX_BITMAP_EDGE)
                createAndRender(page, w, h)
            }
        }

    override suspend fun renderPageFillWidth(index: Int, targetW: Int): Bitmap? =
        session.withOpen {
            val r = renderer ?: return@withOpen null
            if (index !in 0 until r.pageCount) return@withOpen null
            r.openPage(index).use { page ->
                val scale = (targetW.toFloat() / page.width.toFloat()).coerceAtLeast(0.1f)
                val w = (page.width * scale).roundToInt().coerceIn(1, MAX_BITMAP_EDGE)
                val h = (page.height * scale).roundToInt().coerceIn(1, MAX_BITMAP_EDGE)
                createAndRender(page, w, h)
            }
        }

    private fun createAndRender(page: PdfRenderer.Page, w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }
}

private class PdfBoxEngine(private val doc: PDDocument) : PdfEngine {
    private val closed = AtomicBoolean(false)
    private val renderer = PDFRenderer(doc)
    private val session = RenderSessionGate()
    private val aspects = FloatArray(doc.numberOfPages) { Float.NaN }
    private val _aspectEpoch = MutableStateFlow(0)
    override val aspectEpoch: StateFlow<Int> = _aspectEpoch.asStateFlow()

    override val pageCount: Int get() = doc.numberOfPages

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        session.close()
        runCatching { doc.close() }
    }

    override fun aspectOf(index: Int): Float {
        val value = aspects.getOrNull(index)
        if (value != null && !value.isNaN()) return value
        return 210f / 297f
    }

    override suspend fun ensureAspects(indices: Iterable<Int>) {
        session.withOpen {
            var changed = false
            for (i in indices) {
                if (i !in aspects.indices || !aspects[i].isNaN()) continue
                aspects[i] = runCatching {
                    val box = doc.getPage(i).cropBox
                    if (box == null || box.height <= 0) 1f
                    else box.width / box.height
                }.getOrDefault(1f)
                changed = true
            }
            if (changed) _aspectEpoch.value = _aspectEpoch.value + 1
        }
    }

    override suspend fun renderPageFit(index: Int, targetW: Int, targetH: Int): Bitmap? =
        session.withOpen {
            if (index !in 0 until doc.numberOfPages) return@withOpen null
            val box = doc.getPage(index).cropBox ?: return@withOpen null
            val scale = min(
                targetW.toFloat() / box.width,
                targetH.toFloat() / box.height
            ).coerceAtLeast(0.1f)
            renderClamped(index, scale, box)
        }

    override suspend fun renderPageFillWidth(index: Int, targetW: Int): Bitmap? =
        session.withOpen {
            if (index !in 0 until doc.numberOfPages) return@withOpen null
            val box = doc.getPage(index).cropBox ?: return@withOpen null
            val scale = (targetW.toFloat() / box.width).coerceAtLeast(0.1f)
            renderClamped(index, scale, box)
        }

    private fun renderClamped(index: Int, scale: Float, box: PDRectangle): Bitmap? {
        val clamped = min(
            scale,
            min(MAX_BITMAP_EDGE / box.width, MAX_BITMAP_EDGE / box.height)
        )
        return runCatching {
            renderer.renderImage(index, clamped, ImageType.RGB)
        }.getOrNull()
    }
}
