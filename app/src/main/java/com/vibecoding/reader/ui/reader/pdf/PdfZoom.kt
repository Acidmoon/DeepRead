package com.vibecoding.reader.ui.reader.pdf

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class PdfOuterScrollAxis {
    HORIZONTAL,
    VERTICAL
}

internal data class ZoomAnimRequest(
    val id: Long,
    val startScale: Float,
    val targetScale: Float,
    val startOffset: Offset,
    val targetOffset: Offset
)

class PdfZoomState {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var viewport by mutableStateOf(IntSize.Zero)

    internal var animRequest by mutableStateOf<ZoomAnimRequest?>(null)
        private set
    private var nextAnimId: Long = 0L
    private var attachedCount: Int = 0

    val isZoomed: Boolean get() = scale > ZOOMED_THRESHOLD

    internal fun attach() {
        attachedCount++
    }

    internal fun detach() {
        attachedCount = (attachedCount - 1).coerceAtLeast(0)
    }

    internal fun applyAnimated(newScale: Float, newOffset: Offset) {
        scale = newScale
        offset = newOffset
    }

    fun onGesture(centroid: Offset, pan: Offset, zoom: Float) {
        animRequest = null
        val old = scale
        val newScale = (old * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val anchor = centroid - Offset(viewport.width / 2f, viewport.height / 2f)
        val rawOffset = offset * (newScale / old) + anchor * (1f - newScale / old) + pan
        scale = newScale
        offset = clampOffsetFor(rawOffset, newScale)
        if (scale <= MIN_SCALE) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun onGestureEnd() {
        if (scale < SNAP_RESET_THRESHOLD && (scale != 1f || offset != Offset.Zero)) {
            animateOrSet(1f, Offset.Zero)
        }
    }

    fun toggleDoubleTapZoom(tapOffset: Offset, containerSize: IntSize) {
        if (containerSize.width > 0 && containerSize.height > 0) {
            viewport = containerSize
        }
        if (isZoomed) {
            animateOrSet(1f, Offset.Zero)
        } else {
            val target = DOUBLE_TAP_SCALE
            val anchor = tapOffset - Offset(viewport.width / 2f, viewport.height / 2f)
            val targetOffset = clampOffsetFor(anchor * (1f - target), target)
            animateOrSet(target, targetOffset)
        }
    }

    fun reset() {
        animRequest = null
        scale = 1f
        offset = Offset.Zero
    }

    internal fun isAtLeftEdge(): Boolean {
        val maxX = maxOffsetX()
        return maxX <= EDGE_EPSILON || offset.x >= maxX - EDGE_EPSILON
    }

    internal fun isAtRightEdge(): Boolean {
        val maxX = maxOffsetX()
        return maxX <= EDGE_EPSILON || offset.x <= -maxX + EDGE_EPSILON
    }

    internal fun isAtTopEdge(): Boolean {
        val maxY = maxOffsetY()
        return maxY <= EDGE_EPSILON || offset.y >= maxY - EDGE_EPSILON
    }

    internal fun isAtBottomEdge(): Boolean {
        val maxY = maxOffsetY()
        return maxY <= EDGE_EPSILON || offset.y <= -maxY + EDGE_EPSILON
    }

    private fun maxOffsetX(forScale: Float = scale): Float =
        ((forScale - 1f) * viewport.width / 2f).coerceAtLeast(0f)

    private fun maxOffsetY(forScale: Float = scale): Float =
        ((forScale - 1f) * viewport.height / 2f).coerceAtLeast(0f)

    private fun clampOffsetFor(raw: Offset, forScale: Float): Offset {
        val maxX = maxOffsetX(forScale)
        val maxY = maxOffsetY(forScale)
        return Offset(
            raw.x.coerceIn(-maxX, maxX),
            raw.y.coerceIn(-maxY, maxY)
        )
    }

    private fun animateOrSet(targetScale: Float, targetOffset: Offset) {
        if (attachedCount <= 0) {
            scale = targetScale
            offset = targetOffset
            return
        }
        nextAnimId++
        animRequest = ZoomAnimRequest(
            id = nextAnimId,
            startScale = scale,
            targetScale = targetScale,
            startOffset = offset,
            targetOffset = targetOffset
        )
    }

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 5f
        const val ZOOMED_THRESHOLD = 1.05f
        const val SNAP_RESET_THRESHOLD = 1.08f
        const val DOUBLE_TAP_SCALE = 2.2f
        private const val EDGE_EPSILON = 2f
    }
}

fun Modifier.pdfZoomable(
    state: PdfZoomState,
    outerScrollAxis: PdfOuterScrollAxis = PdfOuterScrollAxis.HORIZONTAL
): Modifier = this
    .onSizeChanged { state.viewport = it }
    .pointerInput(state, outerScrollAxis) {
        coroutineScope {
            state.attach()
            var runningAnim: Job? = null
            val watcher = launch {
                snapshotFlow { state.animRequest }
                    .collectLatest { req ->
                        runningAnim?.cancel()
                        if (req == null) return@collectLatest
                        runningAnim = launch {
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = 210,
                                    easing = FastOutSlowInEasing
                                )
                            ) { fraction, _ ->
                                val s = req.startScale + (req.targetScale - req.startScale) * fraction
                                val o = lerp(req.startOffset, req.targetOffset, fraction)
                                state.applyAnimated(s, o)
                            }
                            state.applyAnimated(req.targetScale, req.targetOffset)
                        }
                    }
            }
            try {
                detectPdfZoomGestures(state, outerScrollAxis) {
                    runningAnim?.cancel()
                }
            } finally {
                runningAnim?.cancel()
                watcher.cancel()
                state.detach()
            }
        }
    }
    .graphicsLayer {
        scaleX = state.scale
        scaleY = state.scale
        translationX = state.offset.x
        translationY = state.offset.y
    }

private suspend fun PointerInputScope.detectPdfZoomGestures(
    state: PdfZoomState,
    outerScrollAxis: PdfOuterScrollAxis,
    onInterruptAnimation: () -> Unit
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var handoffToOuter = false
        var interacted = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2) {
                handoffToOuter = false
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoom != 1f || pan != Offset.Zero) {
                    onInterruptAnimation()
                    state.onGesture(event.calculateCentroid(), pan, zoom)
                    interacted = true
                }
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } else if (pressedCount == 1 && state.isZoomed && !handoffToOuter) {
                val pan = event.calculatePan()
                if (shouldHandoffToOuter(state, outerScrollAxis, pan)) {
                    handoffToOuter = true
                } else {
                    if (pan != Offset.Zero) {
                        onInterruptAnimation()
                        state.onGesture(event.calculateCentroid(), pan, 1f)
                        interacted = true
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
        if (interacted) {
            state.onGestureEnd()
        }
    }
}

private fun shouldHandoffToOuter(
    state: PdfZoomState,
    axis: PdfOuterScrollAxis,
    pan: Offset
): Boolean {
    if (pan == Offset.Zero) return false
    return when (axis) {
        PdfOuterScrollAxis.HORIZONTAL -> {
            val horizontalDominant = abs(pan.x) > 0.5f && abs(pan.x) >= abs(pan.y)
            horizontalDominant && (
                (state.isAtLeftEdge() && pan.x > 0f) ||
                    (state.isAtRightEdge() && pan.x < 0f)
                )
        }
        PdfOuterScrollAxis.VERTICAL -> {
            val verticalDominant = abs(pan.y) > 0.5f && abs(pan.y) >= abs(pan.x)
            verticalDominant && (
                (state.isAtTopEdge() && pan.y > 0f) ||
                    (state.isAtBottomEdge() && pan.y < 0f)
                )
        }
    }
}
