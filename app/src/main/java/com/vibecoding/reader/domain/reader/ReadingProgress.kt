package com.vibecoding.reader.domain.reader

import com.vibecoding.reader.domain.model.ReaderPosition
import kotlin.math.roundToInt

object ReadingProgress {

    fun charOffsetFromProgress(progress: Float, textLength: Int): Int {
        if (textLength <= 0) return 0
        val p = progress.coerceIn(0f, 1f)
        return (p * textLength).toInt().coerceIn(0, (textLength - 1).coerceAtLeast(0))
    }

    fun progressFromCharOffset(offset: Int, textLength: Int): Float {
        if (textLength <= 0) return 0f
        return (offset.toFloat() / textLength.toFloat()).coerceIn(0f, 1f)
    }

    fun positionFromProgress(progress: Float, textLength: Int): String =
        ReaderPosition.CharOffset(charOffsetFromProgress(progress, textLength)).serialize()

    fun pageFromProgress(progress: Float, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        val p = progress.coerceIn(0f, 1f)
        return ((p * pageCount).toInt().coerceAtMost(pageCount - 1)).coerceAtLeast(0)
    }

    fun progressFromPage(page: Int, pageCount: Int): Float {
        if (pageCount <= 0) return 0f
        return ((page + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
    }

    fun pagePositionFromProgress(progress: Float, pageCount: Int): String =
        ReaderPosition.PageIndex(pageFromProgress(progress, pageCount)).serialize()

    fun progressFromPdfPage(pageIndex: Int, pageCount: Int): Float =
        sliderValueFromPdfPage(pageIndex, pageCount)

    fun sliderValueFromPdfPage(pageIndex: Int, pageCount: Int): Float {
        if (pageCount <= 0) return 0f
        if (pageCount == 1) return 1f
        return (pageIndex.coerceIn(0, pageCount - 1).toFloat() / (pageCount - 1).toFloat())
            .coerceIn(0f, 1f)
    }

    fun pdfPageFromSliderValue(sliderValue: Float, pageCount: Int): Int {
        if (pageCount <= 1) return 0
        return (sliderValue.coerceIn(0f, 1f) * (pageCount - 1))
            .roundToInt()
            .coerceIn(0, pageCount - 1)
    }
}
