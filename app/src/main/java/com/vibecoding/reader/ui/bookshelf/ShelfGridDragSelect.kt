package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
    val haptic = LocalHapticFeedback.current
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
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            if (down.isConsumed || gridState.isScrollInProgress) return@awaitEachGesture
            // 分别记录三种结局：抬手前没滑动 = 轻点；超过阈值或事件被滚动接管 = 滑动；
            // 到长按超时仍按住 = 长按。
            var released = false
            var moved = false
            var cancelled = false
            val longPress = withTimeoutOrNull(longPressTimeout) {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    when {
                        change == null -> {
                            cancelled = true
                            return@withTimeoutOrNull
                        }
                        !change.pressed -> {
                            released = true
                            return@withTimeoutOrNull
                        }
                        change.isConsumed -> {
                            cancelled = true
                            return@withTimeoutOrNull
                        }
                        (change.position - down.position).getDistance() > touchSlop -> {
                            moved = true
                            return@withTimeoutOrNull
                        }
                    }
                }
            }
            if (longPress != null) {
                if (released && !cancelled && !moved && !gridState.isScrollInProgress) {
                    hitAt(gridState, down.position)?.let { latestOnTap.value(it) }
                }
                return@awaitEachGesture
            }
            val start = hitAt(gridState, down.position) ?: return@awaitEachGesture
            val currentCards = latestCards.value
            if (start !in currentCards.indices) return@awaitEachGesture
            val card = currentCards[start]

            if (!card.selectable && !latestSelectionActive.value) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                latestOnLongPressTap.value(start)
                return@awaitEachGesture
            }

            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
