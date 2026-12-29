package com.vibecoding.reader.ui.reader.text

import android.graphics.Paint
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.LineHeightSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 阅读页排版度量，取值参照 Kami 的阅读正文规则：
 * 版心行宽 40 字（40ic）上下、段间距约半行、楷体正文 +0.3pt 字距。
 */
object ReaderMeasure {
    /** 每行最多字数（中文按 1em 计）。 */
    const val MAX_CHARS_PER_LINE = 42f

    /** 段间距（em）。 */
    const val PARAGRAPH_GAP_EM = 0.45f

    /** 正文区左右留白（dp）：把超过 42em 的宽度变成留白，受用户设定的最小边距约束。 */
    fun sidePaddingDp(
        availableWidthDp: Float,
        paddingDp: Float,
        fontSizeSp: Float,
        fontScale: Float = 1f
    ): Float {
        val maxWidth = fontSizeSp * fontScale * MAX_CHARS_PER_LINE
        if (maxWidth <= 0f || availableWidthDp <= 0f) return paddingDp
        val side = (availableWidthDp - maxWidth) / 2f
        return maxOf(paddingDp, side)
    }

    fun paragraphGapPx(fontPx: Float): Int = (fontPx * PARAGRAPH_GAP_EM).toInt().coerceAtLeast(0)
}

/** 中文字距（em），按所选字体给补偿（Kami：楷体 0.3pt≈0.03em，思源宋 0.1pt≈0.01em）。 */
fun ReaderFont.trackingEm(): Float = when (this) {
    ReaderFont.KAI -> 0.025f
    ReaderFont.SONG -> 0.01f
    ReaderFont.SYSTEM -> 0f
}

/**
 * 正文区左右留白：按当前屏幕宽与字号算出，超过 42 字的宽度折成留白。
 */
@Composable
fun rememberReaderSidePadding(paddingDp: Float, fontSizeSp: Float): Dp {
    val density = LocalDensity.current
    val widthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    return remember(paddingDp, fontSizeSp, widthDp, density.fontScale) {
        ReaderMeasure.sidePaddingDp(widthDp, paddingDp, fontSizeSp, density.fontScale).dp
    }
}

/** 段间距 Span：给带 span 的换行所在行增加一段额外行高（StaticLayout 无段距，靠它补）。 */
class ParagraphGapSpan(private val extraPx: Int) : LineHeightSpan {
    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        fm: Paint.FontMetricsInt
    ) {
        if (extraPx <= 0) return
        fm.bottom += extraPx
        fm.descent += extraPx
    }
}

/**
 * 给 [start], [end) 之间的换行符挂段距 span，返回可以直接交给 StaticLayout / Compose 的字符序列。
 * 字符数量不变，分页偏移仍按原文本计算。
 */
fun CharSequence.withParagraphGaps(start: Int, end: Int, extraPx: Int): CharSequence {
    if (extraPx <= 0) return this
    val s = start.coerceIn(0, length)
    val e = end.coerceIn(s, length)
    if (s >= e) return this
    val builder = SpannableStringBuilder(this)
    var found = false
    for (i in s until e) {
        if (this[i] == '\n') {
            builder.setSpan(ParagraphGapSpan(extraPx), i, i + 1, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
            found = true
        }
    }
    return if (found) builder else this
}

/** 阅读页的实色文字层级：次级与辅助文本按比例与纸色混合，不用透明度叠加。 */
object ReaderPalette {
    /** 次级文字：文字色向纸色混 32%。 */
    fun secondary(textColor: Color, paperColor: Color): Color = blend(textColor, paperColor, 0.68f)

    /** 辅助文字：文字色向纸色混 55%。 */
    fun tertiary(textColor: Color, paperColor: Color): Color = blend(textColor, paperColor, 0.45f)

    fun blend(textColor: Color, paperColor: Color, textWeight: Float): Color {
        val t = textWeight.coerceIn(0f, 1f)
        return Color(
            red = textColor.red * t + paperColor.red * (1f - t),
            green = textColor.green * t + paperColor.green * (1f - t),
            blue = textColor.blue * t + paperColor.blue * (1f - t),
            alpha = 1f
        )
    }
}