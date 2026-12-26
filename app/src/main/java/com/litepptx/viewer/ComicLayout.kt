// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

/**
 * Pure paging and layout rules for the comic/manga reader. Keeping these free of
 * Android types makes the same rules testable on the JVM and shared by the view.
 */
object ComicLayout {
    const val MODE_PAGED = 0
    const val MODE_WEBTOON = 1
    const val MODE_COUNT = 2

    const val DIRECTION_LTR = 0
    const val DIRECTION_RTL = 1
    const val DIRECTION_COUNT = 2

    const val FIT_PAGE = 0
    const val FIT_WIDTH = 1
    const val FIT_HEIGHT = 2
    const val FIT_COUNT = 3

    const val TAP_CHROME = 0
    const val TAP_PREVIOUS = -1
    const val TAP_NEXT = 1

    fun sanitizeMode(value: Int): Int = if (value in 0 until MODE_COUNT) value else MODE_PAGED
    fun sanitizeDirection(value: Int): Int =
        if (value in 0 until DIRECTION_COUNT) value else DIRECTION_LTR
    fun sanitizeFit(value: Int): Int = if (value in 0 until FIT_COUNT) value else FIT_PAGE
    fun isRtl(direction: Int): Boolean = sanitizeDirection(direction) == DIRECTION_RTL

    /**
     * The one- or two-page group containing [page]. With spreads enabled the cover
     * stays alone, then pages pair as (1,2), (3,4), ... regardless of reading direction.
     */
    fun groupFor(page: Int, total: Int, doublePage: Boolean): IntArray {
        if (total <= 0) return IntArray(0)
        val p = page.coerceIn(0, total - 1)
        if (!doublePage || p == 0) return intArrayOf(p)
        val start = if (p % 2 == 1) p else p - 1
        return if (start + 1 < total) intArrayOf(start, start + 1) else intArrayOf(start)
    }

    /** Start page of the next group, or -1 when the current group is the last one. */
    fun nextPageStart(page: Int, total: Int, doublePage: Boolean): Int {
        val g = groupFor(page, total, doublePage)
        if (g.isEmpty() || g.last() >= total - 1) return -1
        return groupFor(g.last() + 1, total, doublePage).firstOrNull() ?: -1
    }

    /** Start page of the previous group, or -1 when at the first group. */
    fun previousPageStart(page: Int, total: Int, doublePage: Boolean): Int {
        val g = groupFor(page, total, doublePage)
        if (g.isEmpty() || g.first() <= 0) return -1
        return groupFor(g.first() - 1, total, doublePage).firstOrNull() ?: -1
    }

    /** Pages in visual left-to-right order for a group. RTL puts the later page on the left. */
    fun visualOrder(group: IntArray, rtl: Boolean): IntArray =
        if (group.size == 2 && rtl) intArrayOf(group[1], group[0]) else group.copyOf()

    /** Scale of one page inside its slot for the chosen fit mode. */
    fun fitScale(
        bitmapWidth: Int,
        bitmapHeight: Int,
        slotWidth: Float,
        slotHeight: Float,
        fitMode: Int
    ): Float {
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || slotWidth <= 0f || slotHeight <= 0f) return 1f
        val fitWidth = slotWidth / bitmapWidth
        val fitHeight = slotHeight / bitmapHeight
        return when (sanitizeFit(fitMode)) {
            FIT_WIDTH -> fitWidth
            FIT_HEIGHT -> fitHeight
            else -> minOf(fitWidth, fitHeight)
        }
    }

    /**
     * Tap zones: the outer 30% on each side turns pages, the middle toggles chrome.
     * In RTL books the left edge moves forward, mirroring where the next page appears.
     */
    fun tapAction(xFraction: Float, rtl: Boolean): Int {
        if (xFraction !in 0f..1f) return TAP_CHROME
        if (xFraction < 0.30f) return if (rtl) TAP_NEXT else TAP_PREVIOUS
        if (xFraction > 0.70f) return if (rtl) TAP_PREVIOUS else TAP_NEXT
        return TAP_CHROME
    }
}
