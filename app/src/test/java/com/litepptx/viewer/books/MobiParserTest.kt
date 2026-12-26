package com.litepptx.viewer.books

import com.litepptx.viewer.office.DocBlock
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class MobiParserTest {
    private val cp1252: Charset = Charset.forName("windows-1252")

    @Test
    fun isMobiIsCheapSafeAndChecksPdbShape() {
        assertFalse(MobiParser.isMobi(ByteArray(0)))
        assertFalse(MobiParser.isMobi(ByteArray(77)))
        val zip = ByteArray(256)
        putAscii(zip, 0, "PK\u0003\u0004")
        assertFalse(MobiParser.isMobi(zip))

        val html = "<p>Is this a book?</p>".toByteArray()
        val valid = buildBook(listOf(html))
        assertTrue(MobiParser.isMobi(valid))
        assertTrue(MobiParser.isMobi(buildBook(listOf(html), encryption = 2)))
        assertFalse(MobiParser.isMobi(valid.copyOf(80)))
        val wrongType = valid.copyOf()
        wrongType[64] = 'X'.code.toByte()
        assertFalse(MobiParser.isMobi(wrongType))
    }

    @Test
    fun storedTextBecomesSharedHtmlBlocksAndToc() {
        val html = "<html><head><title>Hidden</title></head><body>" +
            "<h1>Chapter One</h1><p>Hello <b>world</b>.</p></body></html>"
        val book = MobiParser.parse(buildBook(listOf(html.toByteArray()), compression = 1, encoding = 65001))

        assertEquals(2, book.document.blocks.size)
        val heading = book.document.blocks[0] as DocBlock.ParaBlock
        assertEquals(1, heading.para.heading)
        assertEquals("Chapter One", heading.para.runs.joinToString("") { it.text })
        val body = book.document.blocks[1] as DocBlock.ParaBlock
        assertEquals("Hello world.", body.para.runs.joinToString("") { it.text })
        assertTrue(body.para.runs.any { it.bold })
        assertEquals("Chapter One\nHello world.\n", book.document.textContent())
        assertEquals(1, book.document.toc.size)
        assertEquals("Chapter One", book.document.toc[0].title)
        assertEquals(0, book.document.toc[0].blockIndex)
        assertEquals(1, book.document.toc[0].level)
        assertNull(book.document.pkg)
        assertEquals("", book.document.meta?.title)
        assertEquals("", book.document.meta?.author)
        assertEquals("", book.title)
        assertEquals("", book.author)
        assertNull(book.coverBytes)
        assertNull(book.coverExtension)
    }

    @Test
    fun compressionTwoHandlesRunsBackreferencesAndSpacePairs() {
        val compressed = bytes(
            '<'.code, 'p'.code, '>'.code,
            3, 'a'.code, 'b'.code, 'c'.code, // literal run
            0x80, 0x18,                     // distance 3, length 3
            0xC1,                           // space + 'A'
            '<'.code, '/'.code, 'p'.code, '>'.code
        )
        val book = MobiParser.parse(
            buildBook(listOf(compressed), compression = 2, textLength = "<p>abcabc A</p>".length)
        )
        assertEquals("abcabc A\n", book.document.textContent())

        val overlapping = bytes(
            '<'.code, 'p'.code, '>'.code,
            'a'.code,
            0x80, 0x09,                     // distance 1, length 4, overlapping copy
            '<'.code, '/'.code, 'p'.code, '>'.code
        )
        // One stored 'a' followed by a length-4 overlapping copy yields five a's.
        val repeatedHtml = "<p>aaaaa</p>"
        val repeated = MobiParser.parse(
            buildBook(listOf(overlapping), compression = 2, textLength = repeatedHtml.length)
        )
        assertEquals("aaaaa\n", repeated.document.textContent())
    }

    @Test
    fun utf8AndCp1252TextAndMetadataDecodeCorrectly() {
        val utf8Html = "<p>سلام — café 😀</p>"
        val utf8 = MobiParser.parse(
            buildBook(
                listOf(utf8Html.toByteArray(StandardCharsets.UTF_8)),
                encoding = 65001,
                exth = listOf(
                    100 to "مالف author".toByteArray(StandardCharsets.UTF_8),
                    503 to "عنوان كتاب".toByteArray(StandardCharsets.UTF_8)
                )
            )
        )
        assertEquals("سلام — café 😀\n", utf8.document.textContent())
        assertEquals("مالف author", utf8.author)
        assertEquals("عنوان كتاب", utf8.title)

        val cpHtml = "<p>Café — “quote”</p>"
        val cp = MobiParser.parse(
            buildBook(
                listOf(cpHtml.toByteArray(cp1252)),
                encoding = 1252,
                exth = listOf(
                    100 to "Café Author".toByteArray(cp1252),
                    503 to "Café — Title".toByteArray(cp1252)
                ),
                fullName = "Café Fallback"
            )
        )
        assertEquals("Café — “quote”\n", cp.document.textContent())
        assertEquals("Café Author", cp.author)
        assertEquals("Café — Title", cp.title)
    }

    @Test
    fun exthTitleAndAuthorsWinWithFullNameFallback() {
        val text = listOf("<p>Metadata</p>".toByteArray())
        val book = MobiParser.parse(
            buildBook(
                text,
                exth = listOf(
                    100 to "Ada Lovelace".toByteArray(),
                    100 to "Grace Hopper".toByteArray(),
                    503 to "  Updated &amp; Best  ".toByteArray()
                ),
                fullName = "Old Full Name"
            )
        )
        assertEquals("Updated & Best", book.title)
        assertEquals("Ada Lovelace, Grace Hopper", book.author)
        assertEquals("Updated & Best", book.document.meta?.title)
        assertEquals("Ada Lovelace, Grace Hopper", book.document.meta?.author)

        val fallback = MobiParser.parse(buildBook(text, fullName = "  Full   Name  "))
        assertEquals("Full Name", fallback.title)
        assertEquals("", fallback.author)

        val blank503 = MobiParser.parse(
            buildBook(
                text,
                exth = listOf(503 to "   ".toByteArray(), 100 to "Only Author".toByteArray()),
                fullName = "Full Name"
            )
        )
        assertEquals("Full Name", blank503.title)
        assertEquals("Only Author", blank503.author)

        val noTitle = MobiParser.parse(
            buildBook(text, exth = listOf(100 to "Only Author".toByteArray()))
        )
        assertEquals("", noTitle.title)
        assertEquals("Only Author", noTitle.author)
    }

    @Test
    fun coverUsesExthOffsetRelativeToFirstImageRecord() {
        val body = listOf("<p>Covered</p>".toByteArray())
        val jpeg = bytes(0xFF, 0xD8, 0xFF, 0xE0, 1, 2, 3)
        val png = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 4, 5, 6)

        val covered = MobiParser.parse(
            buildBook(
                body,
                exth = listOf(201 to be32(1), 202 to be32(0)),
                images = listOf(jpeg, png) // first image record is 2; cover offset 1 reaches PNG in record 3
            )
        )
        assertArrayEquals(png, covered.coverBytes!!)
        assertEquals("png", covered.coverExtension)

        val thumbnail = MobiParser.parse(
            buildBook(body, exth = listOf(202 to be32(0)), images = listOf(jpeg))
        )
        assertArrayEquals(jpeg, thumbnail.coverBytes!!)
        assertEquals("jpg", thumbnail.coverExtension)

        val missing = MobiParser.parse(
            buildBook(body, exth = listOf(201 to be32(5)), images = listOf(png))
        )
        assertNull(missing.coverBytes)
        assertNull(missing.coverExtension)
    }

    @Test
    fun textLengthTruncatesExtraDecodedHtml() {
        val html = "<p>Hello world</p>"
        val book = MobiParser.parse(
            buildBook(listOf(html.toByteArray()), textLength = html.indexOf(" world"))
        )
        assertEquals("Hello\n", book.document.textContent())
    }

    @Test
    fun truncatedFilesMissingTextAndBadTextCountsAreRejected() {
        val html = "<p>Hello</p>"
        val complete = buildBook(listOf(html.toByteArray()))
        val shortFile = complete.copyOf(complete.size - 2)
        assertTrue(failure(shortFile).message.orEmpty().contains("Truncated MOBI text"))

        val declaredTooLong = buildBook(listOf(html.toByteArray()), textLength = html.length + 5)
        assertTrue(failure(declaredTooLong).message.orEmpty().contains("Truncated MOBI text"))

        val cutTable = complete.copyOf(80)
        assertTrue(failure(cutTable).message.orEmpty().contains("Truncated PDB record table"))

        val tooManyTextRecords = buildBook(listOf(html.toByteArray()), textRecordCount = 5)
        assertTrue(failure(tooManyTextRecords).message.orEmpty().contains("text record count"))
    }

    @Test
    fun invalidRecordOffsetsAreRejected() {
        val valid = buildBook(listOf("<p>Offsets</p>".toByteArray()))
        val secondOffset = get32(valid, 86)

        val overlapping = valid.copyOf()
        put32(overlapping, 78, secondOffset)
        assertTrue(failure(overlapping).message.orEmpty().contains("not strictly increasing"))

        val beyondEnd = valid.copyOf()
        put32(beyondEnd, 86, valid.size.toLong() + 10)
        assertTrue(failure(beyondEnd).message.orEmpty().contains("out of bounds"))

        val intoTable = valid.copyOf()
        put32(intoTable, 78, 80L)
        assertTrue(failure(intoTable).message.orEmpty().contains("out of bounds"))
    }

    @Test
    fun encryptedAndDrmMarkedBooksAreRejected() {
        val text = listOf("<p>Protected</p>".toByteArray())
        assertTrue(failure(buildBook(text, encryption = 1)).message.orEmpty().contains("Encrypted"))
        assertTrue(failure(buildBook(text, encryption = 2)).message.orEmpty().contains("DRM"))

        val drmMarked = buildBook(text)
        val record0 = get32(drmMarked, 78).toInt()
        put32(drmMarked, record0 + 0xB0, 16L) // non-zero DRM size even with zero crypto type
        assertTrue(failure(drmMarked).message.orEmpty().contains("DRM"))
    }

    @Test
    fun unsupportedCompressionIsRejected() {
        val text = listOf("<p>Compression</p>".toByteArray())
        assertTrue(failure(buildBook(text, compression = 17480)).message.orEmpty().contains("HUFF/CDIC"))
        assertTrue(
            failure(buildBook(text, compression = 3)).message.orEmpty()
                .contains("Unsupported PalmDOC compression")
        )
    }

    @Test
    fun kf8Azw3AndMobi8BoundaryAreRejected() {
        val text = listOf("<p>Not KF8</p>".toByteArray())
        assertTrue(failure(buildBook(text, fileVersion = 8)).message.orEmpty().contains("KF8/AZW3"))
        assertTrue(
            failure(buildBook(text, mobiType = 248, fileVersion = 6)).message.orEmpty()
                .contains("KF8/AZW3")
        )
        val boundary = buildBook(text, exth = listOf(121 to be32(20L)), fullName = "Dual")
        assertTrue(failure(boundary).message.orEmpty().contains("KF8/AZW3"))

        val sentinel = buildBook(
            text, exth = listOf(121 to be32(0xFFFFFFFFL)), fullName = "Plain MOBI"
        )
        assertEquals("Plain MOBI", MobiParser.parse(sentinel).title)
    }

    @Test
    fun unsupportedTextEncodingIsRejected() {
        val book = buildBook(listOf("<p>Encoding</p>".toByteArray()), encoding = 1200)
        assertTrue(failure(book).message.orEmpty().contains("encoding"))
    }

    @Test
    fun emptyOrNonReadableTextIsRejected() {
        val noText = buildBook(listOf("<p>Ignored</p>".toByteArray()), textLength = 0)
        assertTrue(failure(noText).message.orEmpty().contains("no text"))

        val whitespace = buildBook(listOf("   \n  ".toByteArray()))
        assertTrue(failure(whitespace).message.orEmpty().contains("no readable text"))

        val hiddenOnly = buildBook(
            listOf("<html><head><title>Only a title</title></head><body><script>x</script></body></html>".toByteArray())
        )
        assertTrue(failure(hiddenOnly).message.orEmpty().contains("no readable text"))
    }

    @Test
    fun trailingEntriesAreRemovedBeforeTextRecordsAreDecoded() {
        val first = "<p>First ".toByteArray()
        val second = "part.</p>".toByteArray()
        // A five-byte entry: four data bytes followed by backward-encoded size 5 (0x85).
        val firstWithTrailer = first + bytes(0x41, 0x42, 0x43, 0x44, 0x85)
        val secondWithTrailer = second + bytes(0x45, 0x82) // two-byte entry
        val book = MobiParser.parse(
            buildBook(
                listOf(firstWithTrailer, secondWithTrailer),
                textLength = first.size + second.size,
                extraFlags = 2
            )
        )
        assertEquals("First part.\n", book.document.textContent())
    }

    @Test
    fun headerlessPalmDocUsesPdbNameAndIgnoresCurrentPosition() {
        val html = "<p>Plain PalmDOC</p>"
        val raw = buildBook(
            listOf(html.toByteArray()), pdbName = "Palm Book",
            mobiHeader = false, encryption = 0x1234
        )
        assertTrue(MobiParser.isMobi(raw))
        val book = MobiParser.parse(raw)
        assertEquals("Palm Book", book.title)
        assertEquals("", book.author)
        assertEquals("Plain PalmDOC\n", book.document.textContent())
        assertNull(book.coverBytes)
    }

    @Test
    fun sizeCapsRejectOversizedInputAndRecordsBeforeLargeWork() {
        val tooMuchText = buildBook(
            listOf("<p>Hi</p>".toByteArray()), textLength = MobiParser.MAX_TEXT_BYTES + 1
        )
        assertTrue(failure(tooMuchText).message.orEmpty().contains("expanded-size"))

        val tooManyRecords = ByteArray(78)
        putAscii(tooManyRecords, 60, "BOOKMOBI")
        put16(tooManyRecords, 76, MobiParser.MAX_RECORDS + 1)
        assertTrue(failure(tooManyRecords).message.orEmpty().contains("too many records"))

        val tooLarge = ByteArray(MobiParser.MAX_INPUT_BYTES + 1)
        assertTrue(failure(tooLarge).message.orEmpty().contains("input exceeds"))
    }

    private fun failure(bytes: ByteArray): IllegalArgumentException =
        assertThrows(IllegalArgumentException::class.java) { MobiParser.parse(bytes) }

    // ------------------------------------------------------------ synthetic MOBI builder

    private fun buildBook(
        textRecords: List<ByteArray>,
        textLength: Int = textRecords.sumOf { it.size },
        compression: Int = 1,
        encoding: Int = 65001,
        encryption: Int = 0,
        exth: List<Pair<Int, ByteArray>> = emptyList(),
        fullName: String? = null,
        fileVersion: Int = 6,
        mobiType: Int = 2,
        extraFlags: Int = 0,
        images: List<ByteArray> = emptyList(),
        firstImageIndex: Long = if (images.isEmpty()) 0xFFFFFFFFL else (1 + textRecords.size).toLong(),
        textRecordCount: Int = textRecords.size,
        pdbName: String = "Test Book",
        mobiHeader: Boolean = true
    ): ByteArray {
        val headerCharset = if (encoding == 65001) StandardCharsets.UTF_8 else cp1252
        val exthBlock = if (mobiHeader && exth.isNotEmpty()) buildExth(exth) else ByteArray(0)
        val titleBytes = if (mobiHeader) fullName?.toByteArray(headerCharset) ?: ByteArray(0) else ByteArray(0)
        val record0Fixed = if (mobiHeader) 16 + MOBI_HEADER_LENGTH else 16
        val record0 = ByteArray(record0Fixed + exthBlock.size + titleBytes.size)
        put16(record0, 0, compression)
        put32(record0, 4, textLength.toLong())
        put16(record0, 8, textRecordCount)
        put16(record0, 10, 4096)
        put16(record0, 12, encryption)
        if (mobiHeader) {
            putAscii(record0, 16, "MOBI")
            put32(record0, 20, MOBI_HEADER_LENGTH.toLong())
            put32(record0, 24, mobiType.toLong())
            put32(record0, 28, encoding.toLong())
            put32(record0, 32, 0x12345678L)
            put32(record0, 36, fileVersion.toLong())
            put32(record0, 104, 5L) // minimum reader version
            if (titleBytes.isNotEmpty()) {
                put32(record0, 84, (record0Fixed + exthBlock.size).toLong())
                put32(record0, 88, titleBytes.size.toLong())
            }
            put32(record0, 108, firstImageIndex)
            put32(record0, 128, if (exth.isNotEmpty()) 0x40L else 0L)
            put32(record0, 168, 0xFFFFFFFFL) // DRM offset: none
            put32(record0, 172, 0xFFFFFFFFL) // DRM count: none
            put32(record0, 240, extraFlags.toLong())
            System.arraycopy(exthBlock, 0, record0, record0Fixed, exthBlock.size)
            System.arraycopy(titleBytes, 0, record0, record0Fixed + exthBlock.size, titleBytes.size)
        }

        val records = ArrayList<ByteArray>()
        records.add(record0)
        records.addAll(textRecords)
        records.addAll(images)
        val tableEnd = 78 + 8 * records.size
        val full = ByteArray(tableEnd + 2 + records.sumOf { it.size })
        val name = pdbName.toByteArray(cp1252)
        System.arraycopy(name, 0, full, 0, minOf(name.size, 31))
        putAscii(full, 60, if (mobiHeader) "BOOKMOBI" else "TEXtREAd")
        put16(full, 76, records.size)
        var cursor = tableEnd + 2
        for ((i, record) in records.withIndex()) {
            put32(full, 78 + i * 8, cursor.toLong())
            System.arraycopy(record, 0, full, cursor, record.size)
            cursor += record.size
        }
        return full
    }

    private fun buildExth(records: List<Pair<Int, ByteArray>>): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("EXTH".toByteArray(StandardCharsets.US_ASCII))
        write32(body, 12L + records.sumOf { 8 + it.second.size })
        write32(body, records.size.toLong())
        for ((type, data) in records) {
            write32(body, type.toLong())
            write32(body, 8L + data.size)
            body.write(data)
        }
        val raw = body.toByteArray()
        val padded = ByteArray((raw.size + 3) and -4)
        System.arraycopy(raw, 0, padded, 0, raw.size)
        return padded
    }

    private fun write32(out: ByteArrayOutputStream, value: Long) {
        out.write((value ushr 24).toInt() and 0xFF)
        out.write((value ushr 16).toInt() and 0xFF)
        out.write((value ushr 8).toInt() and 0xFF)
        out.write(value.toInt() and 0xFF)
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private fun be32(value: Long): ByteArray =
        bytes((value ushr 24).toInt(), (value ushr 16).toInt(), (value ushr 8).toInt(), value.toInt())

    private fun putAscii(dst: ByteArray, at: Int, text: String) {
        for (i in text.indices) dst[at + i] = text[i].code.toByte()
    }

    private fun put16(dst: ByteArray, at: Int, value: Int) {
        dst[at] = (value ushr 8).toByte()
        dst[at + 1] = value.toByte()
    }

    private fun put32(dst: ByteArray, at: Int, value: Long) {
        dst[at] = (value ushr 24).toByte()
        dst[at + 1] = (value ushr 16).toByte()
        dst[at + 2] = (value ushr 8).toByte()
        dst[at + 3] = value.toByte()
    }

    private fun get32(src: ByteArray, at: Int): Long =
        ((src[at].toLong() and 0xFF) shl 24) or
            ((src[at + 1].toLong() and 0xFF) shl 16) or
            ((src[at + 2].toLong() and 0xFF) shl 8) or
            (src[at + 3].toLong() and 0xFF)

    private companion object {
        const val MOBI_HEADER_LENGTH = 232
    }
}
