package com.litepptx.viewer.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextDecodingTest {
    @Test
    fun decodesUtf8WithAndWithoutBom() {
        val text = "سلام دنیا"
        assertEquals(text, TextDecoding.decode(text.toByteArray(Charsets.UTF_8)))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)
        assertEquals(text, TextDecoding.decode(bom))
    }

    @Test
    fun decodesUtf16Boms() {
        val text = "LiteDocs — کتاب"
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
        assertEquals(text, TextDecoding.decode(le))
        assertEquals(text, TextDecoding.decode(be))
    }

    @Test
    fun honoursHtmlMetaCharsetAndFallsBackForUnknownNames() {
        val prefix = "<html><head><meta charset=\"windows-1252\"></head><body>caf".toByteArray(Charsets.US_ASCII)
        val bytes = prefix + byteArrayOf(0xE9.toByte()) + "</body></html>".toByteArray(Charsets.US_ASCII)
        assertTrue(TextDecoding.decode(bytes).contains("café"))

        val unknown = "<meta charset=\"definitely-not-a-charset\"><p>سلام</p>".toByteArray(Charsets.UTF_8)
        assertEquals("<meta charset=\"definitely-not-a-charset\"><p>سلام</p>", TextDecoding.decode(unknown))
    }

    @Test
    fun emptyInputStaysEmpty() {
        assertEquals("", TextDecoding.decode(ByteArray(0)))
    }
}
