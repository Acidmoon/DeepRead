package com.vibecoding.reader.domain.reader

import com.vibecoding.reader.domain.model.PageTurnMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingGesturesTest {

    @Test
    fun resolveTap_legacyTwoArgDelegatesToSlideMode() {
        val w = 1000f
        assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(100f, w))
        assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(250f, w))
        assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(500f, w))
        assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(750f, w))
        assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(850f, w))
        assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(100f, 0f))
    }

    @Test
    fun modeFlags_tapAndSlide() {
        assertTrue(ReadingGestures.allowsTapPageTurn(PageTurnMode.TAP))
        assertTrue(ReadingGestures.allowsTapPageTurn(PageTurnMode.BOTH))
        assertFalse(ReadingGestures.allowsTapPageTurn(PageTurnMode.SLIDE))
        assertFalse(ReadingGestures.allowsTapPageTurn(PageTurnMode.VERTICAL))

        assertTrue(ReadingGestures.allowsSlidePageTurn(PageTurnMode.SLIDE))
        assertTrue(ReadingGestures.allowsSlidePageTurn(PageTurnMode.BOTH))
        assertFalse(ReadingGestures.allowsSlidePageTurn(PageTurnMode.VERTICAL))
        assertFalse(ReadingGestures.allowsSlidePageTurn(PageTurnMode.TAP))
    }

    @Test
    fun resolveTap_slideAndVerticalOnlyToggleCenterBand() {
        val w = 1000f
        val h = 2000f
        for (mode in listOf(PageTurnMode.SLIDE, PageTurnMode.VERTICAL)) {
            assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(200f, 1000f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(250f, 100f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(500f, 1900f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(750f, 1000f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(800f, 1000f, w, h, mode))
        }
    }

    @Test
    fun resolveTap_tapAndBothErgonomicZones() {
        val w = 1000f
        val h = 1000f
        for (mode in listOf(PageTurnMode.TAP, PageTurnMode.BOTH)) {
            assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(500f, 500f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(300f, 220f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(700f, 780f, w, h, mode))

            assertEquals(ReadingGestures.TapAction.PREV, ReadingGestures.resolveTap(200f, 500f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.PREV, ReadingGestures.resolveTap(200f, 900f, w, h, mode))

            assertEquals(ReadingGestures.TapAction.NEXT, ReadingGestures.resolveTap(800f, 500f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.NEXT, ReadingGestures.resolveTap(800f, 100f, w, h, mode))

            assertEquals(ReadingGestures.TapAction.NEXT, ReadingGestures.resolveTap(500f, 850f, w, h, mode))
            assertEquals(ReadingGestures.TapAction.PREV, ReadingGestures.resolveTap(500f, 150f, w, h, mode))
        }
    }

    @Test
    fun resolveTap_rightToLeftMirrorsHorizontalZones() {
        val w = 1000f
        val h = 1000f
        val mode = PageTurnMode.BOTH

        assertEquals(ReadingGestures.TapAction.TOGGLE_CHROME, ReadingGestures.resolveTap(500f, 500f, w, h, mode, rightToLeft = true))
        assertEquals(ReadingGestures.TapAction.NEXT, ReadingGestures.resolveTap(150f, 500f, w, h, mode, rightToLeft = true))
        assertEquals(ReadingGestures.TapAction.PREV, ReadingGestures.resolveTap(850f, 500f, w, h, mode, rightToLeft = true))
        assertEquals(ReadingGestures.TapAction.NEXT, ReadingGestures.resolveTap(500f, 850f, w, h, mode, rightToLeft = true))
        assertEquals(ReadingGestures.TapAction.PREV, ReadingGestures.resolveTap(500f, 150f, w, h, mode, rightToLeft = true))
    }

    @Test
    fun resolveTap_invalidDimensionsReturnNone() {
        assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(100f, 100f, 0f, 1000f, PageTurnMode.TAP))
        assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(100f, 100f, 1000f, 0f, PageTurnMode.TAP))
        assertEquals(ReadingGestures.TapAction.NONE, ReadingGestures.resolveTap(100f, 100f, -10f, 1000f, PageTurnMode.BOTH))
    }

    @Test
    fun resolveHorizontalDrag() {
        assertEquals(
            ReadingGestures.SlideTurn.PREV,
            ReadingGestures.resolveHorizontalDrag(100f)
        )
        assertEquals(
            ReadingGestures.SlideTurn.NEXT,
            ReadingGestures.resolveHorizontalDrag(-100f)
        )
        assertNull(ReadingGestures.resolveHorizontalDrag(10f))
        assertEquals(48f, ReadingGestures.SLIDE_THRESHOLD_DP, 0.001f)
    }
}
