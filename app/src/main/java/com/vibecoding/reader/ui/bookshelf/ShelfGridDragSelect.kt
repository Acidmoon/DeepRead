package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vibecoding.reader.domain.bookshelf.ShelfDragSelect
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

internal class ShelfDragSessionState {
    var dragging by mutableStateOf(false)
    var pointer by mutableStateOf(Offset.Unspecified)
    var anchorIndex by mutableIntStateOf(-1)
    var currentIndex by mutableIntStateOf(-1)
    var baseSelected by mutableStateOf<Set<String>>(emptySet())
}

@Composable
internal fun rememberShelfDragSessionState(): ShelfDragSessionState = remember { ShelfDragSessionState() }

/**
 * 边缘自动滚动：指针靠近网格顶部或底部时滚动列表，
 * 并用滚动后仍落在同一视口坐标下的格子扩展/收缩拖选范围。
 */
@Composable
internal fun ShelfDragAutoScroll(
    session: ShelfDragSessionState,
    gridState: LazyGridState,
    columnCount: Int,
    cards: List<ShelfDragSelect.Card>,
    edge: Dp = 56.dp,
    bottomInset: Dp = 0.dp,
    onSelectionChange: (Set<String>) -> Unit
) {
    val density = LocalDensity.current
    val edgePx = with(density) { edge.toPx() }
    val bottomInsetPx = with(density) { bottomInset.toPx() }
    val latestCards = rememberUpdatedState(cards)
    val latestColumns = rememberUpdatedState(columnCount)
    val latestOnChange = rememberUpdatedState(onSelectionChange)
    LaunchedEffect(session.dragging, session.pointer, gridState, edgePx, bottomInsetPx) {
        if (!session.dragging || session.pointer == Offset.Unspecified) return@LaunchedEffect
        while (isActive && session.dragging) {
            val viewportHeight = (gridState.layoutInfo.viewportEndOffset -
                gridState.layoutInfo.viewportStartOffset).toFloat()
            if (viewportHeight <= 0f) break
            val y = session.pointer.y
            val bottomLimit = (viewportHeight - bottomInsetPx).coerceAtLeast(edgePx)
            val direction: Float = when {
                y < edgePx -> {
                    val t = ((edgePx - y) / edgePx).coerceIn(0f, 1f)
                    -(16f + 28f * t)
                }
                y > bottomLimit - edgePx -> {
                    val t = ((y - (bottomLimit - edgePx)) / edgePx).coerceIn(0f, 1f)
                    16f + 28f * t
                }
                else -> 0f
            }
            if (direction != 0f &&
                (direction < 0f && gridState.canScrollBackward ||
                    direction > 0f && gridState.canScrollForward)
            ) {
                gridState.scrollBy(direction)
                val hit = ShelfDragSelect.hitIndex(
                    visibleCellBounds(gridState),
                    session.pointer.x,
                    session.pointer.y
                )
                if (hit != null && hit != session.currentIndex && session.anchorIndex >= 0) {
                    session.currentIndex = hit
                    latestOnChange.value(
                        ShelfDragSelect.selectionAfterScroll(
                            session.baseSelected,
                            latestCards.value,
                            latestColumns.value,
                            session.anchorIndex,
                            hit
                        )
                    )
                }
            }
            delay(16)
        }
    }
}

internal fun visibleCellBounds(state: LazyGridState): List<ShelfDragSelect.CellBounds> {
    val viewportStart = state.layoutInfo.viewportStartOffset
    return state.layoutInfo.visibleItemsInfo.map { item ->
        val left = item.offset.x.toFloat()
        val top = (item.offset.y - viewportStart).toFloat()
        ShelfDragSelect.CellBounds(
            index = item.index,
            left = left,
            top = top,
            right = left + item.size.width,
            bottom = top + item.size.height
        )
    }
}

/**
 * 网格级手势：短按点选/打开；长按进入多选并在不抬手时继续拖选滑过的卡片。
 * 长按之前若已超过触控阈值，把事件留给列表滚动，不打断正常滑动。
 */
@Composable
internal fun Modifier.shelfGridSelectGestures(
    enabled: Boolean,
    gridState: LazyGridState,
    columnCount: Int,
    cards: List<ShelfDragSelect.Card>,
    selectedIds: Set<String>,
    selectionActive: Boolean,
    session: ShelfDragSessionState,
    onTap: (index: Int) -> Unit,
    onLongPressTap: (index: Int) -> Unit = {},
    onSelectionChange: (Set<String>) -> Unit,
    onDragActive: (Boolean) -> Unit
): Modifier {
    if (!enabled) return this
    val latestCards = rememberUpdatedState(cards)
    val latestSelected = rememberUpdatedState(selectedIds)
    val latestSelectionActive = rememberUpdatedState(selectionActive)
    val latestColumns = rememberUpdatedState(columnCount)
    val latestOnTap = rememberUpdatedState(onTap)
    val latestOnLongPressTap = rememberUpdatedState(onLongPressTap)
    val latestOnChange = rememberUpdatedState(onSelectionChange)
    val latestOnActive = rememberUpdatedState(onDragActive)
    return this.pointerInput(gridState, session) {
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis.toLong()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var reachedSlop = false
            var liftedBeforeTimeout = false
            val timedOut = withTimeoutOrNull(longPressTimeout) {
                val slop = awaitTouchSlopOrCancellation(down.id) { _, _ -> }
                if (slop != null) {
                    reachedSlop = true
                } else {
                    liftedBeforeTimeout = true
                }
            }
            if (timedOut != null) {
                if (liftedBeforeTimeout) {
                    hitAt(gridState, down.position)?.let { latestOnTap.value(it) }
                }
                // 已超过触控阈值：不消费，交给列表滚动
                return@awaitEachGesture
            }
            if (reachedSlop || liftedBeforeTimeout) return@awaitEachGesture
            val start = hitAt(gridState, down.position) ?: return@awaitEachGesture
            val currentCards = latestCards.value
            if (start !in currentCards.indices) return@awaitEachGesture
            val card = currentCards[start]
            val touchSlop = viewConfiguration.touchSlop
            if (!card.selectable && !latestSelectionActive.value) {
                var started = false
                fun startFromFolder() {
                    if (started) return
                    started = true
                    val base = latestSelected.value
                    session.anchorIndex = start
                    session.currentIndex = start
                    session.baseSelected = base
                    session.pointer = down.position
                    session.dragging = true
                    latestOnActive.value(true)
                    latestOnChange.value(base)
                }
                try {
                    drag(down.id) { change ->
                        if (!started) {
                            if ((change.position - down.position).getDistance() <= touchSlop) {
                                return@drag
                            }
                            startFromFolder()
                        }
                        change.consume()
                        session.pointer = change.position
                        val hit = hitAt(gridState, change.position) ?: return@drag
                        if (hit != session.currentIndex) {
                            session.currentIndex = hit
                            latestOnChange.value(
                                ShelfDragSelect.selectionAfterDrag(
                                    session.baseSelected,
                                    latestCards.value,
                                    latestColumns.value,
                                    session.anchorIndex,
                                    hit
                                )
                            )
                        }
                    }
                } finally {
                    if (started) {
                        session.dragging = false
                        session.pointer = Offset.Unspecified
                        latestOnActive.value(false)
                    } else {
                        latestOnLongPressTap.value(start)
                    }
                }
                return@awaitEachGesture
            }
            val base = if (card.selectable) latestSelected.value + card.id else latestSelected.value
            session.anchorIndex = start
            session.currentIndex = start
            session.baseSelected = base
            session.pointer = down.position
            session.dragging = true
            latestOnActive.value(true)
            latestOnChange.value(
                ShelfDragSelect.selectionAfterDrag(
                    base,
                    currentCards,
                    latestColumns.value,
                    start,
                    start
                )
            )
            try {
                drag(down.id) { change ->
                    change.consume()
                    session.pointer = change.position
                    val hit = hitAt(gridState, change.position) ?: return@drag
                    if (hit != session.currentIndex) {
                        session.currentIndex = hit
                        latestOnChange.value(
                            ShelfDragSelect.selectionAfterDrag(
                                session.baseSelected,
                                latestCards.value,
                                latestColumns.value,
                                session.anchorIndex,
                                hit
                            )
                        )
                    }
                }
            } finally {
                session.dragging = false
                session.pointer = Offset.Unspecified
                latestOnActive.value(false)
            }
        }
    }
}

private fun hitAt(gridState: LazyGridState, position: Offset): Int? =
    ShelfDragSelect.hitIndex(visibleCellBounds(gridState), position.x, position.y)
