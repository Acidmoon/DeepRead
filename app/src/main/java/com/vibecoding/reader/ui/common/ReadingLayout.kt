package com.vibecoding.reader.ui.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object ReadingLayout {
    val statusOverlayContentHeight: Dp = 32.dp

    val pageFooterHeight: Dp = 22.dp

    fun scaledStatusOverlayHeight(fontScale: Float): Dp {
        val clamped = fontScale.coerceIn(1f, 2f)
        return 16.dp + (16f * clamped).dp
    }
}

@Composable
fun rememberReadingBottomSafeInset(includeStatusOverlay: Boolean = true): Dp {
    val navBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    return remember(navBottom, includeStatusOverlay, fontScale) {
        if (includeStatusOverlay) {
            navBottom + ReadingLayout.scaledStatusOverlayHeight(fontScale)
        } else {
            navBottom
        }
    }
}

@Composable
fun rememberReadingBottomSafeInsetPx(includeStatusOverlay: Boolean = true): Int {
    val inset = rememberReadingBottomSafeInset(includeStatusOverlay)
    val density = LocalDensity.current
    return with(density) { inset.roundToPx() }
}
