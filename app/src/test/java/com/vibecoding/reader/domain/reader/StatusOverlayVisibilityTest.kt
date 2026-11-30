package com.vibecoding.reader.domain.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusOverlayVisibilityTest {

    @Test
    fun reader_showsOnlyDuringImmersiveReading() {
        assertTrue(
            StatusOverlayVisibility.visibleInReader(
                settingEnabled = true,
                chromeVisible = false,
                overlaySheetVisible = false
            )
        )
    }

    @Test
    fun reader_hidesWhenSettingDisabled() {
        assertFalse(
            StatusOverlayVisibility.visibleInReader(
                settingEnabled = false,
                chromeVisible = false,
                overlaySheetVisible = false
            )
        )
    }

    @Test
    fun reader_hidesWhenCenterTapChromeIsShown() {
        assertFalse(
            StatusOverlayVisibility.visibleInReader(
                settingEnabled = true,
                chromeVisible = true,
                overlaySheetVisible = false
            )
        )
    }

    @Test
    fun reader_hidesWhenTocBookmarksSettingsOrOtherSheetsOpen() {
        assertFalse(
            StatusOverlayVisibility.visibleInReader(
                settingEnabled = true,
                chromeVisible = false,
                overlaySheetVisible = true
            )
        )
        assertFalse(
            StatusOverlayVisibility.visibleInReader(
                settingEnabled = true,
                chromeVisible = true,
                overlaySheetVisible = true
            )
        )
    }

    @Test
    fun shelfHome_showsUnlessImportOverlayIsUp() {
        assertTrue(StatusOverlayVisibility.visibleOnShelfHome(importing = false))
        assertFalse(StatusOverlayVisibility.visibleOnShelfHome(importing = true))
    }

    @Test
    fun shelfHome_hidesDuringMultiSelectSoActionBarDoesNotOverlap() {
        assertTrue(
            StatusOverlayVisibility.visibleOnShelfHome(
                importing = false,
                multiSelecting = false
            )
        )
        assertFalse(
            StatusOverlayVisibility.visibleOnShelfHome(
                importing = false,
                multiSelecting = true
            )
        )
        assertFalse(
            StatusOverlayVisibility.visibleOnShelfHome(
                importing = true,
                multiSelecting = true
            )
        )
    }

    @Test
    fun shelfHome_hidesWhilePickingMoveTarget() {
        assertFalse(
            StatusOverlayVisibility.visibleOnShelfHome(
                importing = false,
                multiSelecting = false,
                pickingMoveTarget = true
            )
        )
    }
}
