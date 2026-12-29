package com.vibecoding.reader.ui.reader.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderFontCatalogTest {

    @Test
    fun bundledFontsHaveBothTiersAndWeights() {
        for (font in ReaderFont.all.filter { it.downloadable }) {
            for (tier in listOf(ReaderFontTier.COMMON, ReaderFontTier.STANDARD)) {
                val assets = ReaderFontCatalog.assetsFor(font, tier)
                assertEquals(
                    "${font.id} tier $tier weights",
                    setOf(ReaderFontWeight.REGULAR, ReaderFontWeight.MEDIUM),
                    assets.map { it.weight }.toSet()
                )
                assets.forEach { asset ->
                    assertTrue("${asset.fileName} bytes", asset.bytes > 0)
                    assertEquals("${asset.fileName} sha256", 64, asset.sha256.length)
                    assertTrue("${asset.fileName} url", asset.url.endsWith("/${asset.fileName}"))
                }
            }
        }
    }

    @Test
    fun unknownFontIdFallsBackToSystem() {
        assertEquals(ReaderFont.SYSTEM, ReaderFont.fromId("nope"))
        assertEquals(ReaderFont.SYSTEM, ReaderFont.fromId(null))
        assertEquals(ReaderFont.SYSTEM, ReaderFont.fromId(ReaderFont.SYSTEM.id))
    }

    @Test
    fun systemFontHasNoDownloads() {
        assertTrue(ReaderFontCatalog.assetsFor(ReaderFont.SYSTEM, ReaderFontTier.COMMON).isEmpty())
        assertTrue(ReaderFontCatalog.assetsFor(ReaderFont.SYSTEM, ReaderFontTier.STANDARD).isEmpty())
        assertEquals(0L, ReaderFontCatalog.downloadBytes(ReaderFont.SYSTEM, ReaderFontTier.COMMON))
    }

    @Test
    fun tierTwoCoversMoreThanTierOne() {
        for (font in ReaderFont.all.filter { it.downloadable }) {
            val tier1 = ReaderFontCatalog.downloadBytes(font, ReaderFontTier.COMMON)
            val tier2 = ReaderFontCatalog.downloadBytes(font, ReaderFontTier.STANDARD)
            assertTrue("${font.id} tier2 should be larger", tier2 > tier1)
        }
    }
}