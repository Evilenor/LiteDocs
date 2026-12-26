package com.litepptx.viewer.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFormatsTest {
    @Test
    fun firstStrongDirectionRecognizesPersianEnglishAndNumbers() {
        assertTrue(TextFormats.firstStrongIsRtl("سلام دنیا"))
        assertFalse(TextFormats.firstStrongIsRtl("Hello world"))
        assertTrue(TextFormats.firstStrongIsRtl("123 - سلام"))
        assertFalse(TextFormats.firstStrongIsRtl("123 - Hello"))
        assertFalse(TextFormats.firstStrongIsRtl("123 !?"))
    }

    @Test
    fun csvParserHonoursQuotesCommasNewlinesAndDoubledQuotes() {
        val rows = TextFormats.parseCsvRows("name,note\n\"A, B\",\"line1\nline2\"\n\"say \"\"hi\"\"\",plain")
        assertEquals(3, rows.size)
        assertEquals(listOf("name", "note"), rows[0])
        assertEquals(listOf("A, B", "line1\nline2"), rows[1])
        assertEquals(listOf("say \"hi\"", "plain"), rows[2])
    }

    @Test
    fun csvParserDropsEmptyTailButKeepsSingleColumnRows() {
        val rows = TextFormats.parseCsvRows("a,b\n1,2\n\n")
        assertEquals(2, rows.size)
        assertEquals(listOf("1", "2"), rows[1])
    }

    @Test
    fun officeKindRecognizesSupportedNamesCaseInsensitively() {
        assertEquals(OfficeKind.PPTX, OfficeKind.fromName("Deck.PPTX"))
        assertEquals(OfficeKind.PDF, OfficeKind.fromName("book.Pdf"))
        assertEquals(OfficeKind.COMIC, OfficeKind.fromName("chapter.cbz"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("notes.epub"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("sheet.CSV"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("page.HTML"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("book.xhtml"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("flat.fodt"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("template.ott"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("macro.docm"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("macro.xlsm"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("book.fb2.zip"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("book.mobi"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("old.PRC"))
        assertEquals(OfficeKind.OFFICE, OfficeKind.fromName("kindle.azw"))
        assertEquals(OfficeKind.UNSUPPORTED, OfficeKind.fromName("modern.azw3"))
        assertEquals(OfficeKind.PPTX, OfficeKind.fromName("slides.pptm"))
        assertEquals(OfficeKind.UNSUPPORTED, OfficeKind.fromName("archive.tar"))
        assertEquals(OfficeKind.UNSUPPORTED, OfficeKind.fromName(null))
    }
}
