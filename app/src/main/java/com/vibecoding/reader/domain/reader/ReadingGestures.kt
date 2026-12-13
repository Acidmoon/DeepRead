package com.vibecoding.reader.domain.reader

import com.vibecoding.reader.domain.model.PageTurnMode

object ReadingGestures {

    const val LEFT_ZONE_FRACTION: Float = 1f / 3f

    const val RIGHT_ZONE_START_FRACTION: Float = 2f / 3f

    const val SLIDE_THRESHOLD_DP: Float = 48f

    const val SLIDE_THRESHOLD_PX: Float = 80f

    enum class TapAction {
        PREV,
        NEXT,
        TOGGLE_CHROME,
        NONE
    }

    fun allowsTapPageTurn(mode: PageTurnMode): Boolean = when (mode) {
        PageTurnMode.TAP, PageTurnMode.BOTH -> true
        PageTurnMode.SLIDE, PageTurnMode.VERTICAL -> false
    }

    fun allowsSlidePageTurn(mode: PageTurnMode): Boolean = when (mode) {
        PageTurnMode.SLIDE, PageTurnMode.BOTH -> true
        PageTurnMode.TAP, PageTurnMode.VERTICAL -> false
    }

    fun resolveTap(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        mode: PageTurnMode,
        rightToLeft: Boolean = false
    ): TapAction {
        if (width <= 0f || height <= 0f) return TapAction.NONE
        val xRatio = (x / width).coerceIn(0f, 1f)
        val yRatio = (y / height).coerceIn(0f, 1f)

        if (!allowsTapPageTurn(mode)) {
            return if (xRatio in 0.25f..0.75f) TapAction.TOGGLE_CHROME else TapAction.NONE
        }

        val effectiveX = if (rightToLeft) 1f - xRatio else xRatio
        return when {
            effectiveX in 0.30f..0.70f && yRatio in 0.22f..0.78f -> TapAction.TOGGLE_CHROME
            effectiveX < 0.30f -> TapAction.PREV
            effectiveX > 0.70f -> TapAction.NEXT
            yRatio > 0.78f -> TapAction.NEXT
            else -> TapAction.PREV
        }
    }

    fun resolveTap(x: Float, width: Float): TapAction =
        resolveTap(x, 0.5f, width, 1f, PageTurnMode.SLIDE)

    fun resolveHorizontalDrag(dragAccum: Float, thresholdPx: Float = SLIDE_THRESHOLD_PX): SlideTurn? {
        return when {
            dragAccum > thresholdPx -> SlideTurn.PREV
            dragAccum < -thresholdPx -> SlideTurn.NEXT
            else -> null
        }
    }

    enum class SlideTurn { PREV, NEXT }
}
