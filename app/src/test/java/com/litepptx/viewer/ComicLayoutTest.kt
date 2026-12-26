package com.litepptx.viewer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicLayoutTest {
    @Test
    fun singlePageModeAlwaysReturnsOnePage() {
        assertArrayEquals(intArrayOf(4), ComicLayout.groupFor(4, 10, false))
        assertArrayEquals(intArrayOf(0), ComicLayout.groupFor(-5, 10, false))
        assertArrayEquals(intArrayOf(9), ComicLayout.groupFor(100, 10, false))
        assertEquals(0, ComicLayout.groupFor(0, 0, false).size)
    }

    @Test
    fun spreadsKeepCoverAloneThenPairPages() {
        assertArrayEquals(intArrayOf(0), ComicLayout.groupFor(0, 6, true))
        assertArrayEquals(intArrayOf(1, 2), ComicLayout.groupFor(1, 6, true))
        assertArrayEquals(intArrayOf(1, 2), ComicLayout.groupFor(2, 6, true))
        assertArrayEquals(intArrayOf(3, 4), ComicLayout.groupFor(3, 6, true))
        assertArrayEquals(intArrayOf(5), ComicLayout.groupFor(5, 6, true))
        assertArrayEquals(intArrayOf(0), ComicLayout.groupFor(0, 2, true))
        assertArrayEquals(intArrayOf(1), ComicLayout.groupFor(1, 2, true))
        assertEquals(1, ComicLayout.nextPageStart(0, 2, true))
        assertEquals(-1, ComicLayout.nextPageStart(1, 2, true))
    }

    @Test
    fun nextAndPreviousStayOnGroupBoundaries() {
        assertEquals(1, ComicLayout.nextPageStart(0, 6, true))
        assertEquals(3, ComicLayout.nextPageStart(1, 6, true))
        assertEquals(3, ComicLayout.nextPageStart(2, 6, true))
        assertEquals(5, ComicLayout.nextPageStart(3, 6, true))
        assertEquals(-1, ComicLayout.nextPageStart(5, 6, true))

        assertEquals(-1, ComicLayout.previousPageStart(0, 6, true))
        assertEquals(0, ComicLayout.previousPageStart(1, 6, true))
        assertEquals(1, ComicLayout.previousPageStart(3, 6, true))
        assertEquals(1, ComicLayout.previousPageStart(4, 6, true))
        assertEquals(3, ComicLayout.previousPageStart(5, 6, true))
    }

    @Test
    fun lastOddPageRemainsReachableAndHasNoEmptyTrailingSpread() {
        // With five pages and spreads on, page 5 is part of the (4,5) spread.
        assertArrayEquals(intArrayOf(3, 4), ComicLayout.groupFor(4, 5, true))
        assertEquals(-1, ComicLayout.nextPageStart(3, 5, true))
        assertEquals(-1, ComicLayout.nextPageStart(4, 5, true))
        // With six pages the final page is a lone page, never an empty trailing spread.
        assertArrayEquals(intArrayOf(5), ComicLayout.groupFor(5, 6, true))
        assertEquals(5, ComicLayout.nextPageStart(3, 6, true))
        assertEquals(-1, ComicLayout.nextPageStart(5, 6, true))
    }

    @Test
    fun visualOrderMirrorsOnlyTwoPageRtlSpreads() {
        assertArrayEquals(intArrayOf(1, 2), ComicLayout.visualOrder(intArrayOf(1, 2), false))
        assertArrayEquals(intArrayOf(2, 1), ComicLayout.visualOrder(intArrayOf(1, 2), true))
        assertArrayEquals(intArrayOf(0), ComicLayout.visualOrder(intArrayOf(0), true))
    }

    @Test
    fun fitScaleHandlesPortraitWideAndDegenerateInputs() {
        assertEquals(0.25f, ComicLayout.fitScale(1000, 2000, 500f, 500f, ComicLayout.FIT_PAGE), 0.0001f)
        assertEquals(0.5f, ComicLayout.fitScale(1000, 2000, 500f, 500f, ComicLayout.FIT_WIDTH), 0.0001f)
        assertEquals(0.25f, ComicLayout.fitScale(1000, 2000, 500f, 500f, ComicLayout.FIT_HEIGHT), 0.0001f)
        assertEquals(0.25f, ComicLayout.fitScale(2000, 1000, 500f, 500f, ComicLayout.FIT_PAGE), 0.0001f)
        assertEquals(0.25f, ComicLayout.fitScale(2000, 1000, 500f, 500f, ComicLayout.FIT_WIDTH), 0.0001f)
        assertEquals(0.5f, ComicLayout.fitScale(2000, 1000, 500f, 500f, ComicLayout.FIT_HEIGHT), 0.0001f)
        assertEquals(1f, ComicLayout.fitScale(0, 100, 500f, 500f, ComicLayout.FIT_PAGE), 0f)
    }

    @Test
    fun tapZonesMirrorDirectionAndKeepMiddleForChrome() {
        assertEquals(ComicLayout.TAP_PREVIOUS, ComicLayout.tapAction(0.1f, false))
        assertEquals(ComicLayout.TAP_NEXT, ComicLayout.tapAction(0.9f, false))
        assertEquals(ComicLayout.TAP_NEXT, ComicLayout.tapAction(0.1f, true))
        assertEquals(ComicLayout.TAP_PREVIOUS, ComicLayout.tapAction(0.9f, true))
        assertEquals(ComicLayout.TAP_CHROME, ComicLayout.tapAction(0.5f, false))
        assertEquals(ComicLayout.TAP_CHROME, ComicLayout.tapAction(1.5f, true))
    }

    @Test
    fun sanitizersRejectUnknownValues() {
        assertEquals(ComicLayout.MODE_PAGED, ComicLayout.sanitizeMode(99))
        assertEquals(ComicLayout.DIRECTION_LTR, ComicLayout.sanitizeDirection(-4))
        assertEquals(ComicLayout.FIT_PAGE, ComicLayout.sanitizeFit(99))
        assertTrue(ComicLayout.isRtl(ComicLayout.DIRECTION_RTL))
        assertFalse(ComicLayout.isRtl(77))
    }
}
