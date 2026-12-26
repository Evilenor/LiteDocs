// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

/**
 * Pure value rules for the reader's typography preferences. Kept free of Android
 * types so the same rules can be covered by fast JVM tests on CI.
 */
object ReadingSettings {
    const val FONT_SYSTEM = 0
    const val FONT_SERIF = 1
    const val FONT_MONO = 2
    const val FONT_COUNT = 3

    const val MARGIN_COMPACT = 0
    const val MARGIN_BALANCED = 1
    const val MARGIN_WIDE = 2
    const val MARGIN_COUNT = 3

    const val MIN_TEXT_PERCENT = 80
    const val MAX_TEXT_PERCENT = 200
    const val MIN_LINE_PERCENT = 85
    const val MAX_LINE_PERCENT = 150

    /** Keep stale or corrupt preferences inside the range the panel can represent. */
    fun sanitizeTextPercent(value: Int): Int =
        value.coerceIn(MIN_TEXT_PERCENT, MAX_TEXT_PERCENT)

    fun sanitizeFont(value: Int): Int =
        if (value in 0 until FONT_COUNT) value else FONT_SYSTEM

    fun sanitizeMargin(value: Int): Int =
        if (value in 0 until MARGIN_COUNT) value else MARGIN_BALANCED

    fun sanitizeLinePercent(value: Int): Int =
        value.coerceIn(MIN_LINE_PERCENT, MAX_LINE_PERCENT)

    /** A family name accepted by Typeface.create on every supported Android version. */
    fun fontFamily(value: Int): String = when (sanitizeFont(value)) {
        FONT_SERIF -> "serif"
        FONT_MONO -> "monospace"
        else -> "sans-serif"
    }

    /** Extra horizontal breathing room per paragraph, beyond the list's base padding. */
    fun extraMarginDp(value: Int): Int = when (sanitizeMargin(value)) {
        MARGIN_COMPACT -> 0
        MARGIN_WIDE -> 16
        else -> 8
    }

    fun lineSpacingFactor(value: Int): Float = sanitizeLinePercent(value) / 100f
}
