// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.books

import com.litepptx.viewer.office.BookMeta
import com.litepptx.viewer.office.DocDocument
import com.litepptx.viewer.office.HtmlText
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * A DRM-free PalmDOC/MOBI 6 (KF7) book. [document] has already been converted to
 * the shared block model by [HtmlText]. [coverExtension] is a lowercase extension
 * without a dot ("jpg", "png", ...), or null when no recognised cover was found.
 */
data class MobiBook(
    val title: String,
    val author: String,
    val document: DocDocument,
    val coverBytes: ByteArray? = null,
    val coverExtension: String? = null
)

/**
 * Small, Android-free MOBI/PalmDOC reader.
 *
 * Supports MOBI 6 HTML text (not KF8/AZW3), PDB records, PalmDOC compression 1
 * (stored) and 2 (LZ77), UTF-8/CP1252, EXTH metadata and optional EXTH covers.
 * The input is read from memory and bounded by the public size limits below, so a
 * malformed length cannot cause a large allocation. Unsupported or malformed books
 * fail with [IllegalArgumentException].
 */
object MobiParser {
    /** Largest input accepted by [parse]. */
    const val MAX_INPUT_BYTES = 24 * 1024 * 1024
    /** Largest uncompressed HTML text accepted by [parse]. */
    const val MAX_TEXT_BYTES = 8 * 1024 * 1024
    /** Largest number of records in the PDB table. */
    const val MAX_RECORDS = 4096
    /** Largest cover image returned in [MobiBook.coverBytes]. */
    const val MAX_COVER_BYTES = 4 * 1024 * 1024

    private const val MAX_METADATA_BYTES = 16 * 1024
    private const val MAX_EXTH_RECORDS = 512
    private const val MAX_AUTHORS = 8
    private const val NO_INDEX = 0xFFFFFFFFL
    private const val MIN_MOBI_HEADER = 0x5CL

    private val CP1252: Charset = Charset.forName("windows-1252")
    private val WHITESPACE = Regex("\\s+")

    private class ExthInfo {
        var title = ""
        val authors = ArrayList<String>()
        var coverOffset: Long? = null
        var thumbOffset: Long? = null
    }

    /**
     * Cheap, non-throwing format sniff for BOOKMOBI and PalmDOC PDB files. It only
     * checks the signature and the first two record offsets, never allocates, and
     * deliberately ignores encryption/compression so callers can use it to
     * recognise a book before deciding whether to read it.
     */
    fun isMobi(bytes: ByteArray): Boolean {
        if (bytes.size < 78) return false
        val bookMobi = ascii(bytes, 60, "BOOKMOBI")
        val palmDoc = ascii(bytes, 60, "TEXtREAd")
        if (!bookMobi && !palmDoc) return false
        val records = u16(bytes, 76)
        if (records < 2) return false
        val tableEnd = 78L + 8L * records
        if (tableEnd > bytes.size.toLong()) return false
        val first = u32(bytes, 78)
        val second = u32(bytes, 86)
        if (first < tableEnd || second <= first || second > bytes.size.toLong()) return false
        val from = first.toInt()
        val to = second.toInt()
        if (to - from < 16) return false
        if (palmDoc && !bookMobi) return true
        return to - from >= 20 && ascii(bytes, from + 16, "MOBI")
    }

    /**
     * Parses a DRM-free MOBI 6 / PalmDOC book. The returned title is empty when
     * neither EXTH 503 nor the MOBI full name is available; callers can then fall
     * back to their own label (the PDB name is used only for headerless PalmDOC).
     */
    fun parse(bytes: ByteArray): MobiBook {
        if (bytes.size > MAX_INPUT_BYTES) {
            fail("MOBI input exceeds the ${MAX_INPUT_BYTES / (1024 * 1024)} MiB limit")
        }
        if (bytes.size < 78) fail("Not a MOBI/PalmDOC book: missing PDB header")
        val bookMobi = ascii(bytes, 60, "BOOKMOBI")
        val palmDoc = ascii(bytes, 60, "TEXtREAd")
        if (!bookMobi && !palmDoc) fail("Not a MOBI/PalmDOC book: unsupported PDB type")

        val recordCount = u16(bytes, 76)
        if (recordCount < 2) fail("Truncated PDB record table: expected at least two records")
        if (recordCount > MAX_RECORDS) {
            fail("PDB has too many records: $recordCount (limit $MAX_RECORDS)")
        }
        val tableEnd = 78L + 8L * recordCount
        if (tableEnd > bytes.size.toLong()) {
            fail("Truncated PDB record table: $recordCount records do not fit")
        }
        val offsets = IntArray(recordCount)
        var previous = -1L
        for (i in 0 until recordCount) {
            val offset = u32(bytes, 78 + i * 8)
            if (offset < tableEnd || offset >= bytes.size.toLong()) {
                fail("PDB record offset out of bounds at record $i: $offset")
            }
            if (offset <= previous) fail("PDB record offsets are not strictly increasing at record $i")
            offsets[i] = offset.toInt()
            previous = offset
        }

        val record0 = offsets[0]
        val record0End = offsets[1]
        val record0Length = record0End - record0
        if (record0Length < 16) fail("Truncated PalmDOC header")
        val compression = u16(bytes, record0)
        val textLength = u32(bytes, record0 + 4)
        val textRecordCount = u16(bytes, record0 + 8)
        val hasMobiHeader = record0Length >= 20 && ascii(bytes, record0 + 16, "MOBI")
        if (bookMobi && !hasMobiHeader) fail("MOBI record is missing its MOBI header")
        if (hasMobiHeader && u16(bytes, record0 + 12) != 0) {
            fail("Encrypted or DRM-protected MOBI is not supported")
        }
        when (compression) {
            1, 2 -> Unit
            17480 -> fail("HUFF/CDIC compression is not supported")
            else -> fail("Unsupported PalmDOC compression: $compression")
        }
        if (textLength <= 0L) fail("MOBI contains no text")
        if (textLength > MAX_TEXT_BYTES.toLong()) {
            fail("MOBI text exceeds expanded-size limit ($MAX_TEXT_BYTES bytes)")
        }
        if (textRecordCount <= 0) fail("PalmDOC header has no text records")
        if (textRecordCount > recordCount - 1) {
            fail("PalmDOC text record count exceeds PDB record table")
        }

        val exth = ExthInfo()
        var title = ""
        var charset: Charset = CP1252
        var firstImage = NO_INDEX
        var extraFlags = 0
        if (!hasMobiHeader) {
            title = normalize(String(bytes, 0, 32, CP1252).substringBefore('\u0000'))
        } else {
            val headerLength = u32(bytes, record0 + 20)
            if (headerLength < MIN_MOBI_HEADER) fail("Unsupported MOBI header length: $headerLength")
            val headerEndLong = 16L + headerLength
            if (headerEndLong > record0Length.toLong()) {
                fail("Truncated MOBI header: declared length $headerLength exceeds record 0")
            }
            val headerEnd = record0 + headerEndLong.toInt()

            val mobiType = u32(bytes, record0 + 24)
            if (mobiType == 248L) fail("KF8/AZW3 books are not supported")
            val version = u32(bytes, record0 + 36)
            val minVersion = if (headerLength >= 0x6CL) u32(bytes, record0 + 0x68) else 0L
            if (version >= 8L || minVersion >= 8L) {
                fail("KF8/AZW3 or newer MOBI versions are not supported (file $version, minimum reader $minVersion)")
            }
            charset = when (val encoding = u32(bytes, record0 + 28)) {
                1252L -> CP1252
                65001L -> StandardCharsets.UTF_8
                else -> fail("Unsupported MOBI text encoding: $encoding")
            }

            if (headerLength >= 0xB8L) {
                val drmOffset = u32(bytes, record0 + 0xA8)
                val drmCount = u32(bytes, record0 + 0xAC)
                val drmSize = u32(bytes, record0 + 0xB0)
                val drmFlags = u32(bytes, record0 + 0xB4)
                val hasDrm = (drmOffset != 0L && drmOffset != NO_INDEX) ||
                    (drmCount != 0L && drmCount != NO_INDEX) ||
                    (drmSize != 0L && drmSize != NO_INDEX) ||
                    (drmFlags != 0L && drmFlags != NO_INDEX)
                if (hasDrm) fail("Encrypted or DRM-protected MOBI is not supported")
            }
            if (headerLength >= 0x70L) firstImage = u32(bytes, record0 + 0x6C)

            val nameOffset = u32(bytes, record0 + 0x54)
            val nameLength = u32(bytes, record0 + 0x58)
            if (nameLength > 0L && nameLength <= MAX_METADATA_BYTES.toLong() &&
                nameOffset + nameLength <= record0Length.toLong()
            ) {
                title = normalize(String(bytes, record0 + nameOffset.toInt(), nameLength.toInt(), charset))
            }
            if (headerLength >= 0x84L) {
                val exthFlags = u32(bytes, record0 + 0x80)
                if ((exthFlags and 0x40L) != 0L) {
                    readExth(bytes, headerEnd, record0End, charset, exth)
                    if (exth.title.isNotEmpty()) title = exth.title
                }
            }
            if (headerLength >= 0xE4L && (version >= 5L || minVersion >= 5L)) {
                // Extra Record Data Flags is a 4-byte field at record offset 0xF0.
                extraFlags = u32(bytes, record0 + 0xF0).toInt()
            }
        }
        val author = exth.authors.joinToString(", ")

        val text = ByteArray(textLength.toInt())
        var produced = 0
        for (i in 1..textRecordCount) {
            if (produced >= text.size) break
            var from = offsets[i]
            var to = if (i + 1 < recordCount) offsets[i + 1] else bytes.size
            if (extraFlags != 0) {
                val trimmed = trimTrailing(bytes, from, to, extraFlags)
                from = trimmed.first
                to = trimmed.second
            }
            produced = if (compression == 1) {
                copyRecord(bytes, from, to, text, produced)
            } else {
                decodePalmDoc(bytes, from, to, text, produced)
            }
        }
        if (produced < text.size) {
            fail("Truncated MOBI text: expected ${text.size} uncompressed bytes, got $produced")
        }

        val html = String(text, charset).trimStart('\uFEFF').trimEnd('\u0000')
        val parsed = HtmlText.parse(html)
        if (parsed.blocks.isEmpty()) fail("MOBI contains no readable text")
        val document = DocDocument(
            parsed.blocks, parsed.pkg, parsed.truncated, parsed.toc, BookMeta(title, author)
        )
        val cover = extractCover(bytes, offsets, firstImage, exth)
        return MobiBook(title, author, document, cover?.first, cover?.second)
    }

    private fun readExth(
        bytes: ByteArray, start: Int, recordEnd: Int, charset: Charset, info: ExthInfo
    ) {
        if (recordEnd - start < 12 || !ascii(bytes, start, "EXTH")) {
            fail("Malformed EXTH header: missing signature or truncated")
        }
        val length = u32(bytes, start + 4)
        if (length < 12L || length > (recordEnd - start).toLong()) {
            fail("Malformed EXTH header length: $length")
        }
        val end = start + length.toInt()
        val count = u32(bytes, start + 8)
        if (count > MAX_EXTH_RECORDS.toLong() || count > (length - 12L) / 8L) {
            fail("Malformed EXTH record count: $count")
        }
        var p = start + 12
        repeat(count.toInt()) {
            if (p + 8 > end) fail("Truncated EXTH record header")
            val type = u32(bytes, p)
            val recordLength = u32(bytes, p + 4)
            if (recordLength < 8L || recordLength > (end - p).toLong()) {
                fail("Malformed EXTH record length: $recordLength")
            }
            val dataStart = p + 8
            val dataLength = recordLength.toInt() - 8
            when (type) {
                100L -> {
                    val value = metaString(bytes, dataStart, dataLength, charset)
                    if (value.isNotEmpty() && value !in info.authors && info.authors.size < MAX_AUTHORS) {
                        info.authors.add(value)
                    }
                }
                503L -> if (info.title.isEmpty()) {
                    info.title = metaString(bytes, dataStart, dataLength, charset)
                }
                201L -> if (dataLength >= 4) {
                    val offset = u32(bytes, dataStart)
                    if (offset != NO_INDEX) info.coverOffset = offset
                }
                202L -> if (dataLength >= 4) {
                    val offset = u32(bytes, dataStart)
                    if (offset != NO_INDEX) info.thumbOffset = offset
                }
                121L -> if (dataLength < 4 || u32(bytes, dataStart) != NO_INDEX) {
                    fail("KF8/AZW3 books are not supported")
                }
            }
            p += recordLength.toInt()
        }
    }

    private fun metaString(bytes: ByteArray, start: Int, length: Int, charset: Charset): String {
        if (length <= 0 || length > MAX_METADATA_BYTES) return ""
        return normalize(String(bytes, start, length, charset))
    }

    private fun normalize(value: String): String =
        HtmlText.decodeEntities(value.replace('\u0000', ' ')).replace(WHITESPACE, " ").trim()

    /**
     * Removes MOBI trailing entries before decompression. Bits 1..15 are size-
     * suffixed entries; bit 0 is the multibyte overlap entry and is stripped last.
     */
    private fun trimTrailing(bytes: ByteArray, recordStart: Int, recordEnd: Int, flags: Int): Pair<Int, Int> {
        var start = recordStart
        var end = recordEnd
        var remaining = flags ushr 1
        while (remaining != 0) {
            if ((remaining and 1) != 0) {
                var size = 0
                for (i in maxOf(start, end - 4) until end) {
                    val value = bytes[i].toInt() and 0xFF
                    if ((value and 0x80) != 0) size = 0
                    size = (size shl 7) or (value and 0x7F)
                }
                if (size <= 0 || size > end - start) fail("Malformed trailing entry in MOBI text record")
                end -= size
            }
            remaining = remaining ushr 1
        }
        if ((flags and 1) != 0) {
            if (end <= start) fail("Malformed multibyte trailing entry in MOBI text record")
            val count = (bytes[end - 1].toInt() and 0x03) + 1
            if (count > end - start) fail("Malformed multibyte trailing entry in MOBI text record")
            end -= count
        }
        return Pair(start, end)
    }

    private fun copyRecord(src: ByteArray, from: Int, to: Int, dst: ByteArray, outStart: Int): Int {
        val count = minOf(to - from, dst.size - outStart)
        System.arraycopy(src, from, dst, outStart, count)
        return outStart + count
    }

    /** PalmDOC LZ77; references are restricted to the current record as the format requires. */
    private fun decodePalmDoc(
        src: ByteArray, from: Int, to: Int, dst: ByteArray, outStart: Int
    ): Int {
        val limit = dst.size
        var pos = from
        var out = outStart
        while (pos < to && out < limit) {
            val b = src[pos++].toInt() and 0xFF
            when {
                b == 0 -> dst[out++] = 0
                b <= 8 -> {
                    if (pos + b > to) fail("Truncated PalmDOC literal run in MOBI text record")
                    val count = minOf(b, limit - out)
                    System.arraycopy(src, pos, dst, out, count)
                    pos += b
                    out += count
                }
                b <= 0x7F -> dst[out++] = b.toByte()
                b <= 0xBF -> {
                    if (pos >= to) fail("Truncated PalmDOC backreference in MOBI text record")
                    val pair = (b shl 8) or (src[pos++].toInt() and 0xFF)
                    val distance = (pair ushr 3) and 0x07FF
                    val length = (pair and 0x07) + 3
                    if (distance == 0 || distance > out - outStart) {
                        fail("Invalid PalmDOC backreference in MOBI text record")
                    }
                    val count = minOf(length, limit - out)
                    repeat(count) {
                        dst[out] = dst[out - distance]
                        out++
                    }
                }
                else -> {
                    dst[out++] = 0x20
                    if (out < limit) dst[out++] = (b and 0x7F).toByte()
                }
            }
        }
        return out
    }

    private fun extractCover(
        bytes: ByteArray, offsets: IntArray, firstImage: Long, info: ExthInfo
    ): Pair<ByteArray, String>? {
        if (firstImage <= 0L || firstImage == NO_INDEX) return null
        val candidates = listOfNotNull(info.coverOffset, info.thumbOffset)
        for (offset in candidates) {
            val index = firstImage + offset
            if (index <= 0L || index >= offsets.size.toLong()) continue
            val record = index.toInt()
            val from = offsets[record]
            val to = if (record + 1 < offsets.size) offsets[record + 1] else bytes.size
            val extension = imageExtension(bytes, from, to) ?: continue
            if (to - from > MAX_COVER_BYTES) continue
            return Pair(bytes.copyOfRange(from, to), extension)
        }
        return null
    }

    private fun imageExtension(bytes: ByteArray, from: Int, to: Int): String? {
        val length = to - from
        return when {
            length >= 3 && (bytes[from].toInt() and 0xFF) == 0xFF &&
                (bytes[from + 1].toInt() and 0xFF) == 0xD8 &&
                (bytes[from + 2].toInt() and 0xFF) == 0xFF -> "jpg"
            length >= 8 && (bytes[from].toInt() and 0xFF) == 0x89 &&
                ascii(bytes, from + 1, "PNG\r\n\u001A\n") -> "png"
            length >= 6 && (ascii(bytes, from, "GIF87a") || ascii(bytes, from, "GIF89a")) -> "gif"
            length >= 12 && ascii(bytes, from, "RIFF") && ascii(bytes, from + 8, "WEBP") -> "webp"
            length >= 2 && ascii(bytes, from, "BM") -> "bmp"
            else -> null
        }
    }

    private fun ascii(bytes: ByteArray, at: Int, text: String): Boolean {
        if (at < 0 || text.length > bytes.size - at) return false
        for (i in text.indices) {
            if ((bytes[at + i].toInt() and 0xFF) != text[i].code) return false
        }
        return true
    }

    private fun u16(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and 0xFF) shl 8) or (bytes[at + 1].toInt() and 0xFF)

    private fun u32(bytes: ByteArray, at: Int): Long =
        ((bytes[at].toLong() and 0xFF) shl 24) or
            ((bytes[at + 1].toLong() and 0xFF) shl 16) or
            ((bytes[at + 2].toLong() and 0xFF) shl 8) or
            (bytes[at + 3].toLong() and 0xFF)

    private fun fail(message: String): Nothing = throw IllegalArgumentException(message)
}
