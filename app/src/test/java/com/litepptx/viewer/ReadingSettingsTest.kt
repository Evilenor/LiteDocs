package com.litepptx.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingSettingsTest {
    @Test
    fun textPercentIsClampedToSupportedRange() {
        assertEquals(80, ReadingSettings.sanitizeTextPercent(20))
        assertEquals(200, ReadingSettings.sanitizeTextPercent(500))
        assertEquals(125, ReadingSettings.sanitizeTextPercent(125))
    }

    @Test
    fun invalidFontAndMarginIndexesFallBackSafely() {
        assertEquals(ReadingSettings.FONT_SYSTEM, ReadingSettings.sanitizeFont(-1))
        assertEquals(ReadingSettings.FONT_SYSTEM, ReadingSettings.sanitizeFont(99))
        assertEquals(ReadingSettings.FONT_SERIF, ReadingSettings.sanitizeFont(ReadingSettings.FONT_SERIF))
        assertEquals(ReadingSettings.MARGIN_BALANCED, ReadingSettings.sanitizeMargin(99))
        assertEquals(ReadingSettings.MARGIN_WIDE, ReadingSettings.sanitizeMargin(ReadingSettings.MARGIN_WIDE))
    }

    @Test
    fun fontFamiliesArePlatformFamilies() {
        assertEquals("sans-serif", ReadingSettings.fontFamily(ReadingSettings.FONT_SYSTEM))
        assertEquals("serif", ReadingSettings.fontFamily(ReadingSettings.FONT_SERIF))
        assertEquals("monospace", ReadingSettings.fontFamily(ReadingSettings.FONT_MONO))
        assertEquals("sans-serif", ReadingSettings.fontFamily(42))
    }

    @Test
    fun lineSpacingAndMarginsProduceExpectedValues() {
        assertEquals(0.85f, ReadingSettings.lineSpacingFactor(10))
        assertEquals(1.50f, ReadingSettings.lineSpacingFactor(999))
        assertEquals(1.00f, ReadingSettings.lineSpacingFactor(100))
        assertEquals(0, ReadingSettings.extraMarginDp(ReadingSettings.MARGIN_COMPACT))
        assertEquals(8, ReadingSettings.extraMarginDp(ReadingSettings.MARGIN_BALANCED))
        assertEquals(16, ReadingSettings.extraMarginDp(ReadingSettings.MARGIN_WIDE))
        assertEquals(8, ReadingSettings.extraMarginDp(-7))
    }
}
