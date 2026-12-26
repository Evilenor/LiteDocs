package com.litepptx.viewer.books

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookOrderTest {
    @Test
    fun naturalOrderSortsPageNumbersNumerically() {
        val sorted = listOf("page10.jpg", "page2.jpg", "page1.jpg", "page02.jpg", "cover.jpg")
            .sortedWith { a, b -> BookXml.naturalCompare(a, b) }
        assertEquals(
            listOf("cover.jpg", "page1.jpg", "page2.jpg", "page02.jpg", "page10.jpg"),
            sorted
        )
    }

    @Test
    fun naturalOrderAgreesWithPlainOrderWhenThereAreNoDigitRuns() {
        assertTrue(BookXml.naturalCompare("alpha", "beta") < 0)
        assertTrue(BookXml.naturalCompare("beta", "alpha") > 0)
        assertEquals(0, BookXml.naturalCompare("same", "same"))
    }

    @Test
    fun squashCollapsesWhitespace() {
        assertEquals("a b c", BookXml.squash("  a\n\t b   c  "))
    }
}
